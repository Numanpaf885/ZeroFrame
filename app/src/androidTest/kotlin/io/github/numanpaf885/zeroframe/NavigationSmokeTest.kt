package io.github.numanpaf885.zeroframe

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationSmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun everyTopLevelDestinationOpens() {
        val labels = listOf(
            R.string.nav_gallery, R.string.nav_scanner, R.string.nav_vault,
            R.string.nav_wipe, R.string.nav_settings,
        ).map { compose.activity.getString(it) }
        labels.forEach { label ->
            compose.onAllNodesWithText(label).onFirst().performClick()
            // Label appears twice once selected: in the nav item and as the screen title.
            compose.onAllNodesWithText(label).assertCountAtLeast(2)
        }
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountAtLeast(n: Int) {
    val count = fetchSemanticsNodes().size
    check(count >= n) { "expected at least $n nodes, found $count" }
}
