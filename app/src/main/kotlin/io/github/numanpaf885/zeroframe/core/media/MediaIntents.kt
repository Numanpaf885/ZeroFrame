package io.github.numanpaf885.zeroframe.core.media

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.numanpaf885.zeroframe.R

/** Opens the system share sheet for content URIs (read permission is granted to the receiver). */
fun shareMedia(context: Context, uris: List<Uri>, mimeTypes: List<String?>) {
    if (uris.isEmpty()) return
    val type = mimeTypes.filterNotNull().distinct().let { types ->
        when {
            types.size == 1 -> types[0]
            types.isNotEmpty() && types.all { it.startsWith("image/") } -> "image/*"
            types.isNotEmpty() && types.all { it.startsWith("video/") } -> "video/*"
            else -> "*/*"
        }
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }.apply {
        setType(type)
        clipData = ClipData.newRawUri(null, uris[0]).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share)))
}

/** Opens a URL in the user's browser. ZeroFrame itself never touches the network. */
fun openUrl(context: Context, url: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
