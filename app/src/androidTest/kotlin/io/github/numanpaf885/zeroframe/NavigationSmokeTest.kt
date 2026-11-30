package io.github.numanpaf885.zeroframe

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationSmokeTest {
    @get:Rule
    val timeout: Timeout = Timeout.seconds(300)

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun everyTopLevelDestinationOpens() {
        val labels = listOf(
            R.string.nav_gallery, R.string.nav_scanner, R.string.nav_vault,
            R.string.nav_wipe, R.string.nav_settings,
        ).map { compose.activity.getString(it) }
        labels.forEach { label ->
            compose.onAllNodes(hasText(label) and hasClickAction()).onFirst().performClick()
            compose.waitForIdle()
            compose.onAllNodes(hasText(label) and isSelected()).assertCountEquals(1)
        }
    }
}
