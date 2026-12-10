package com.prabh.ipotracker.ui.screens.allotment

import android.annotation.SuppressLint
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import org.json.JSONObject

/** The registrar's own page, full screen, filled in for one saved PAN at a time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrarPageDialog(
    session: PageSession,
    onEvent: (pan: String, type: String, payload: String) -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .imePadding(),
            ) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = session.registrar.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${session.current.displayName} · ${session.index + 1} of ${session.queue.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = { TextButton(onClick = onNext) { Text("Skip") } },
                )

                StatusStrip(session)

                val pan = session.current.pan
                // A fresh page per PAN, so nothing from the previous one carries over.
                key(pan) {
                    val script = remember(pan) {
                        RegistrarPageScripts.forRegistrar(session.registrar, session.companyName, pan)
                    }
                    RegistrarWebView(
                        url = session.page.url,
                        script = script,
                        onEvent = { type, payload -> onEvent(pan, type, payload) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** The registrar's page for a background run: loaded out of sight, one PAN at a time. */
@Composable
fun BackgroundRegistrarPage(
    session: PageSession,
    onEvent: (pan: String, type: String, payload: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pan = session.current.pan
    Box(modifier) {
        key(pan) {
            val script = remember(pan) {
                RegistrarPageScripts.forRegistrar(session.registrar, session.companyName, pan)
            }
            RegistrarWebView(
                url = session.page.url,
                script = script,
                onEvent = { type, payload -> onEvent(pan, type, payload) },
                hidden = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun StatusStrip(session: PageSession) {
    val scheme = MaterialTheme.colorScheme
    val semantic = AppTheme.semantic
    val name = session.registrar.displayName
    val phase = session.phase
    val (text, color) = when (phase) {
        PagePhase.Loading -> "Opening $name…" to scheme.onSurfaceVariant
        PagePhase.WaitingForCaptcha -> "Type the CAPTCHA below and tap Submit." to scheme.primary
        PagePhase.Checking -> "Checking ${session.current.masked}…" to scheme.onSurfaceVariant
        is PagePhase.Recorded -> resultLine(phase.result) to resultColor(phase.result)
        PagePhase.Unreadable -> "Couldn't read the result. It's shown on the page below." to semantic.warning
    }

    Surface(color = scheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (phase == PagePhase.Loading || phase == PagePhase.Checking) {
                    CircularProgressIndicator(Modifier.size(Sizes.iconSm), strokeWidth = 2.dp)
                }
                Text(text = text, style = MaterialTheme.typography.bodyMedium, color = color)
            }
            if (phase is PagePhase.Recorded && session.hasNext) {
                Text("Next PAN…", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            session.listedAs?.let {
                Text(
                    text = "Listed as $it",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            session.notice?.let {
                Text(text = "$name says: $it", style = MaterialTheme.typography.labelSmall, color = semantic.warning)
            }
        }
    }
}

private fun resultLine(result: AllotmentResult): String = when (result) {
    AllotmentResult.NoApplication -> "No application under this PAN."
    is AllotmentResult.Applied -> when {
        result.isAllotted -> "Allotted ${Formatters.shares(result.sharesAllotted)} shares."
        result.isUnclear -> "Applied; the allotment couldn't be read."
        else -> "Not allotted."
    }
}

@Composable
private fun resultColor(result: AllotmentResult): Color {
    val semantic = AppTheme.semantic
    return when {
        result is AllotmentResult.Applied && result.isAllotted -> semantic.gain
        result is AllotmentResult.Applied && !result.isUnclear -> semantic.loss
        else -> MaterialTheme.colorScheme.onSurface
    }
}

/** Receives reports from the page script. Called on a background thread. */
private class PageBridge(private val post: (String, String) -> Unit) {
    @JavascriptInterface
    fun report(type: String, payload: String) = post(type, payload)
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun RegistrarWebView(
    url: String,
    script: String?,
    onEvent: (type: String, payload: String) -> Unit,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            val main = Handler(Looper.getMainLooper())
            val deliver: (String, String) -> Unit = { type, payload -> main.post { currentOnEvent(type, payload) } }
            WebView(context).apply {
                // PANs typed into the registrar's form must not end up in an autofill service.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                }
                if (hidden) {
                    // Out of sight: no touches, keyboard, focus or screen reader.
                    alpha = 0f
                    isFocusable = false
                    isFocusableInTouchMode = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    setOnTouchListener { _, _ -> true }
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                addJavascriptInterface(PageBridge(deliver), "IpoTracker")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        script?.let { view.evaluateJavascript(it, null) }
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    // Some registrars answer "no record" with an alert; read it instead of showing it.
                    override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult): Boolean {
                        deliver("message", JSONObject().put("text", message.orEmpty()).toString())
                        result.confirm()
                        return true
                    }
                }
                loadUrl(url)
            }
        },
        onRelease = { web ->
            web.stopLoading()
            web.clearFormData()
            web.destroy()
        },
    )
}
