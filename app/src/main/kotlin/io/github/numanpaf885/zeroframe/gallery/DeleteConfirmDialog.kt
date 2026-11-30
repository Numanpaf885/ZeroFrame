package io.github.numanpaf885.zeroframe.gallery

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.ui.ConfirmDialog

/**
 * Normal delete confirmation. On API 30+ items go to the system trash, which *can* be undone,
 * so the dialog says so; below API 30 the delete is final.
 */
@Composable
fun DeleteConfirmDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val trash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    ConfirmDialog(
        title = pluralStringResource(if (trash) R.plurals.delete_trash_title else R.plurals.delete_permanent_title, count, count),
        text = stringResource(if (trash) R.string.delete_trash_text else R.string.delete_permanent_text),
        confirmLabel = stringResource(if (trash) R.string.action_move_to_trash else R.string.action_delete),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
