package com.prabh.ipotracker.data.remote.news

import android.util.Xml
import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.result.Outcome
import com.prabh.ipotracker.data.remote.provider.NewsProvider
import com.prabh.ipotracker.domain.model.NewsArticle
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.StringReader
import java.net.UnknownHostException
import java.time.Instant
import java.time.format.DateTimeFormatter

/** Company news from Google News' public RSS search. */
class GoogleNewsRssProvider(private val client: HttpClient) : NewsProvider {

    override val name: String = "Google News"

    override suspend fun fetch(symbol: String, companyName: String): Outcome<List<NewsArticle>> =
        withContext(Dispatchers.IO) {
            try {
                val response = client.get(AppConfig.News.RSS_ENDPOINT) {
                    // Quoting the company name keeps results on-topic; without it a short name
                    // matches unrelated business coverage.
                    parameter("q", "\"${companyName.trim()}\" IPO")
                    parameter("hl", "en-IN")
                    parameter("gl", "IN")
                    parameter("ceid", "IN:en")
                    header("Accept", "application/rss+xml, application/xml, text/xml")
                }

                when (val code = response.status.value) {
                    in 200..299 -> Outcome.success(parseRss(response.bodyAsText(), symbol))
                    429 -> Outcome.failure(AppError.RateLimited())
                    else -> Outcome.failure(AppError.Http(code))
                }
            } catch (e: UnknownHostException) {
                Outcome.failure(AppError.Offline)
            } catch (e: IOException) {
                Outcome.failure(AppError.Timeout(e.message))
            } catch (e: Exception) {
                Outcome.failure(AppError.Unknown(e.message))
            }
        }

    /** Minimal RSS 2.0 reader. */
    private fun parseRss(xml: String, symbol: String): List<NewsArticle> {
        val articles = mutableListOf<NewsArticle>()

        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var inItem = false
            var title: String? = null
            var link: String? = null
            var pubDate: String? = null
            var source: String? = null
            var guid: String? = null

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                        "item" -> {
                            inItem = true
                            title = null; link = null; pubDate = null; source = null; guid = null
                        }
                        "title" -> if (inItem) title = parser.nextText()
                        "link" -> if (inItem) link = parser.nextText()
                        "pubdate" -> if (inItem) pubDate = parser.nextText()
                        "guid" -> if (inItem) guid = parser.nextText()
                        "source" -> if (inItem) source = parser.nextText()
                    }

                    XmlPullParser.END_TAG -> if (parser.name.equals("item", true)) {
                        inItem = false
                        val headline = title?.trim()
                        val url = link?.trim()
                        if (!headline.isNullOrEmpty() && !url.isNullOrEmpty()) {
                            // Google formats titles as "Headline - Publisher"; split the publisher
                            // off so it can be shown as attribution.
                            val separator = headline.lastIndexOf(" - ")
                            val cleanTitle =
                                if (separator > 0) headline.substring(0, separator) else headline
                            val derivedSource = source
                                ?: headline.takeIf { separator > 0 }
                                    ?.substring(separator + 3)

                            articles += NewsArticle(
                                id = guid?.takeIf { it.isNotBlank() } ?: url,
                                symbol = symbol,
                                title = cleanTitle.trim(),
                                sourceName = derivedSource?.trim(),
                                url = url,
                                publishedAt = parsePubDate(pubDate),
                                snippet = null,
                            )
                        }
                    }
                }
                event = parser.next()
            }
        }

        return articles
            .distinctBy { it.url }
            .sortedByDescending { it.publishedAt ?: Instant.EPOCH }
            .take(AppConfig.News.MAX_ARTICLES)
    }

    /** RSS uses RFC 1123 dates, e.g. `Mon, 27 Jul 2026 06:28:04 GMT`. */
    private fun parsePubDate(raw: String?): Instant? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(value))
        }.getOrNull()
    }
}
