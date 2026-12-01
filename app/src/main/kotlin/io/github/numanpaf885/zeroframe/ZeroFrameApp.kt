package io.github.numanpaf885.zeroframe

import android.app.Application
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import dagger.hilt.android.HiltAndroidApp
import io.github.numanpaf885.zeroframe.settings.AppSettings
import io.github.numanpaf885.zeroframe.vault.Vault
import io.github.numanpaf885.zeroframe.wipe.WipeEngine
import io.github.numanpaf885.zeroframe.wipe.WipeState
import io.github.numanpaf885.zeroframe.wipe.WipeStatus
import javax.inject.Inject

@HiltAndroidApp
class ZeroFrameApp : Application(), SingletonImageLoader.Factory {
    @Inject
    lateinit var vault: Vault

    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        // Fill files left by a wipe that crashed or was killed are removed on the next start.
        if (WipeState.status.value !is WipeStatus.Running) Thread { runCatching { WipeEngine(this).cleanupAll() } }.start()
        // Auto-lock the vault whenever the app goes to the background.
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) vault.lock() },
        )
    }

    /** Video thumbnails via coil-video; no disk cache, so no thumbnail copies are ever written. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .diskCache(null)
            .build()
}
