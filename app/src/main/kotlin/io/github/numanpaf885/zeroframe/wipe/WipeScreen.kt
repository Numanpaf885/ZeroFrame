package io.github.numanpaf885.zeroframe.wipe

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.ui.PlaceholderScreen

@Composable
fun WipeScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(stringResource(R.string.nav_wipe), modifier)
}
