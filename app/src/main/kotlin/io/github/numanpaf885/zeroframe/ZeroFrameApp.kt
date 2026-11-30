package io.github.numanpaf885.zeroframe

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.video.VideoFrameDecoder
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ZeroFrameApp : Application(), SingletonImageLoader.Factory {
    /** Video thumbnails via coil-video; no disk cache, so no thumbnail copies are ever written. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .diskCache(null)
            .build()
}
