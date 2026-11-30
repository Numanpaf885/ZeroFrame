package io.github.numanpaf885.zeroframe

import android.content.Context
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.AndroidEntryPoint
import io.github.numanpaf885.zeroframe.core.navigation.ZeroFrameRoot
import io.github.numanpaf885.zeroframe.core.ui.ZeroFrameTheme
import io.github.numanpaf885.zeroframe.settings.AppSettings
import io.github.numanpaf885.zeroframe.settings.ThemeMode

@AndroidEntryPoint
/** FragmentActivity because the vault's BiometricPrompt needs one. */
class MainActivity : FragmentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettings.wrap(newBase))
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode by AppSettings.theme.collectAsState()
            val dark = when (mode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            ZeroFrameTheme(darkTheme = dark) {
                ZeroFrameRoot(widthSizeClass = calculateWindowSizeClass(this).widthSizeClass)
            }
        }
    }
}
