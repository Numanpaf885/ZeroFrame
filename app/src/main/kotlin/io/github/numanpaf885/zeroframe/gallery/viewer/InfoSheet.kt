package io.github.numanpaf885.zeroframe.gallery.viewer

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheet(item: GalleryItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date((if (item.dateModifiedSec > 0) item.dateModifiedSec else item.dateAddedSec) * 1000))
    val location = item.path ?: listOfNotNull(item.relativePath, item.displayName).joinToString("")
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            InfoRow(stringResource(R.string.info_name), item.displayName)
            InfoRow(stringResource(R.string.info_date), date)
            InfoRow(stringResource(R.string.info_size), Formatter.formatFileSize(context, item.size))
            if (item.width > 0 && item.height > 0) InfoRow(stringResource(R.string.info_resolution), "${item.width} × ${item.height}")
            if (item.isVideo) InfoRow(stringResource(R.string.info_duration), DateUtils.formatElapsedTime(item.durationMs / 1000))
            item.mimeType?.let { InfoRow(stringResource(R.string.info_type), it) }
            item.bucketName?.let { InfoRow(stringResource(R.string.info_album), it) }
            InfoRow(stringResource(R.string.info_location), location)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
