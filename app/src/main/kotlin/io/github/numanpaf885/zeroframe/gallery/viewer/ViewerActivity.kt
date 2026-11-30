package io.github.numanpaf885.zeroframe.gallery.viewer

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.ui.VideoPlayer
import io.github.numanpaf885.zeroframe.core.ui.ZeroFrameTheme
import io.github.numanpaf885.zeroframe.core.ui.ZoomableBox

/** Handles ACTION_VIEW for images and videos so ZeroFrame can be the default gallery. */
class ViewerActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(io.github.numanpaf885.zeroframe.settings.AppSettings.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uri: Uri? = intent?.data
        val type = intent?.type ?: uri?.let { runCatching { contentResolver.getType(it) }.getOrNull() }
        setContent {
            ZeroFrameTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                    when {
                        uri == null -> Text(stringResource(R.string.viewer_open_failed), color = Color.White)
                        type?.startsWith("video/") == true -> VideoPlayer(uri, Modifier.fillMaxSize())
                        else -> ZoomableBox(Modifier.fillMaxSize()) {
                            AsyncImage(uri, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}
