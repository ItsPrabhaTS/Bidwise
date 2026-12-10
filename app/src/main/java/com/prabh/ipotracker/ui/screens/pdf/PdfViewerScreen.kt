package com.prabh.ipotracker.ui.screens.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.ui.components.ErrorState
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.Spacing
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.jvm.javaio.copyTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File

/** In-app PDF viewing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    url: String,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    httpClient: HttpClient = koinInject(),
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    var state by remember(url) { mutableStateOf<PdfState>(PdfState.Loading) }

    LaunchedEffect(url) {
        state = PdfState.Loading
        state = withContext(Dispatchers.IO) {
            runCatching {
                // Cached by URL hash so returning to a filing does not re-download it.
                val target = File(context.cacheDir, "pdf_${url.hashCode()}.pdf")
                if (!target.exists() || target.length() == 0L) {
                    val channel = httpClient.get(url).bodyAsChannel()
                    target.outputStream().use { output -> channel.copyTo(output) }
                }
                PdfState.Ready(target)
            }.getOrElse { PdfState.Failed(AppError.Unknown(it.message)) }
        }
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            actions = {
                IconButton(onClick = { uriHandler.openUri(url) }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open in browser",
                    )
                }
            },
        )

        when (val current = state) {
            is PdfState.Loading -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text(
                        text = "Downloading document…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            is PdfState.Failed -> ErrorState(
                error = current.error,
                onRetry = { uriHandler.openUri(url) },
            )

            is PdfState.Ready -> PdfPages(file = current.file)
        }
    }
}

@Composable
private fun PdfPages(file: File) {
    val context = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current

    // Render at screen width; anything larger is wasted pixels on a phone.
    val renderWidth = with(density) { configuration.screenWidthDp.dp.roundToPx() }

    val pageCount = remember(file) {
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { it.pageCount }
            }
        }.getOrDefault(0)
    }

    if (pageCount == 0) {
        ErrorState(error = AppError.Parse("This file could not be opened as a PDF."))
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        items(items = (0 until pageCount).toList(), key = { it }) { index ->
            var bitmap by remember(index) { mutableStateOf<Bitmap?>(null) }

            LaunchedEffect(index, renderWidth) {
                bitmap = withContext(Dispatchers.IO) {
                    renderPage(file, index, renderWidth)
                }
            }

            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                val current = bitmap
                if (current != null) {
                    Image(
                        bitmap = current.asImageBitmap(),
                        contentDescription = "Page ${index + 1} of $pageCount",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth,
                    )
                } else {
                    // Reserve a plausible page height so the scrollbar does not jump as pages
                    // decode.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatioA4(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

/** Renders one page. */
private fun renderPage(file: File, index: Int, width: Int): Bitmap? = runCatching {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            renderer.openPage(index).use { page ->
                val height = (width.toFloat() / page.width * page.height).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                // PdfRenderer composites onto a transparent bitmap; without a white fill,
                // dark-theme users get unreadable black-on-black text.
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }
}.getOrNull()

private fun Modifier.aspectRatioA4(): Modifier = this.then(
    Modifier.aspectRatio(1f / 1.414f),
)

private sealed interface PdfState {
    data object Loading : PdfState
    data class Ready(val file: File) : PdfState
    data class Failed(val error: AppError) : PdfState
}
