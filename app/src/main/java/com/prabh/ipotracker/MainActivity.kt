package com.prabh.ipotracker

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import com.prabh.ipotracker.domain.repository.SettingsRepository
import com.prabh.ipotracker.domain.repository.ThemeMode
import com.prabh.ipotracker.ui.IpoTrackerRoot
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.android.ext.android.inject
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {

    private val settingsRepository: SettingsRepository by inject()

    /** Deep-link target (`ipotracker://ipo/SYMBOL`), consumed once by the nav host. */
    private val pendingDeepLink = MutableStateFlow<String?>(null)

    /** Flipped once preferences resolve, so the splash can hand over without a theme flash. */
    private val settingsLoaded = AtomicBoolean(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be installed before super.onCreate so the splash window belongs to us.
        installSplashScreen().setKeepOnScreenCondition { !settingsLoaded.get() }

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        pendingDeepLink.value = extractSymbol(intent)

        setContent {
            val settings by settingsRepository.settings.collectAsState(initial = null)
            val systemDark = isSystemInDarkTheme()

            val resolved = settings
            if (resolved == null) {
                // Preferences are one disk read away; the splash covers this frame.
                return@setContent
            }

            SideEffect { settingsLoaded.set(true) }

            val darkTheme = when (resolved.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }

            // System-bar icon colour has to follow the app theme, not the OS setting - a user
            // forcing light mode on a dark-mode phone would otherwise get invisible status-bar
            // icons.
            SideEffect {
                val style = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            IpoTrackerRoot(
                settings = resolved,
                darkTheme = darkTheme,
                windowSizeClass = calculateWindowSizeClass(this),
                deepLinkSymbol = pendingDeepLink,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTask: a notification tap re-enters this instance rather than stacking a new one, so
        // the destination arrives here instead of through onCreate.
        setIntent(intent)
        extractSymbol(intent)?.let { pendingDeepLink.value = it }
    }

    private fun extractSymbol(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (data.scheme != AppLinkScheme || data.host != AppLinkHost) return null
        return data.lastPathSegment?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val AppLinkScheme = "ipotracker"
        const val AppLinkHost = "ipo"
    }
}
