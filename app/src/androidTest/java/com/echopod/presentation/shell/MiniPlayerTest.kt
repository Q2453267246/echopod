package com.echopod.presentation.shell

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.echopod.R
import com.echopod.core.designsystem.theme.EchoPodTheme
import com.echopod.domain.playback.model.NowPlaying
import com.echopod.testing.SampleNowPlaying
import com.echopod.testing.str
import junit.framework.TestCase.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MiniPlayerTest {
    @get:Rule
    val rule = createComposeRule()

    private fun setMiniPlayer(
        style: MiniPlayerStyle,
        nowPlaying: NowPlaying = SampleNowPlaying,
        onToggle: () -> Unit = {},
        onBack: () -> Unit = {},
        onForward: () -> Unit = {},
    ) = rule.setContent {
        EchoPodTheme {
            MiniPlayer(nowPlaying, style, onClick = {}, onToggle, onBack, onForward)
        }
    }


    @Test
    fun compact_showsPauseOnly() {
        setMiniPlayer(MiniPlayerStyle.Compact)
        rule.onNodeWithText(SampleNowPlaying.episodeTitle).assertIsDisplayed()
        rule.onNodeWithText("夜航电台 · 1.2x").assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_seek_back)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.action_seek_forward)).assertDoesNotExist()
    }


    @Test
    fun medium_showsSkipButtonsAndRemaining() {
        setMiniPlayer(MiniPlayerStyle.Medium)

        val remaining = str(R.string.mini_player_remaining, 23)
        rule.onNodeWithText("夜航电台 · 1.2x · $remaining").assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_seek_back)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_seek_forward)).assertIsDisplayed()
    }

    @Test
    fun medium_showSkipButtonAndRemaining() {
        setMiniPlayer(MiniPlayerStyle.Medium)
        val remaining = str(R.string.mini_player_remaining, 23)
        rule.onNodeWithText("夜航电台 · 1.2x · $remaining").assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_seek_back)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.action_seek_forward)).assertIsDisplayed()
    }

    @Test
    fun paused_showsPlayIcon() {
        setMiniPlayer(MiniPlayerStyle.Compact, nowPlaying = SampleNowPlaying.copy(isPlaying = false))

        rule.onNodeWithContentDescription(str(R.string.action_play)).assertIsDisplayed()
    }

    @Test
    fun buttons_forwardClicks() {
        var toggles = 0
        var backs = 0
        var forwards = 0
        setMiniPlayer(
            MiniPlayerStyle.Medium,
            onToggle = { toggles++ },
            onBack = { backs++ },
            onForward = { forwards++ },
        )

        rule.onNodeWithContentDescription(str(R.string.action_pause)).performClick()
        rule.onNodeWithContentDescription(str(R.string.action_seek_back)).performClick()
        rule.onNodeWithContentDescription(str(R.string.action_seek_forward)).performClick()

        assertEquals(1, toggles)
        assertEquals(1, backs)
        assertEquals(1, forwards)
    }

    @Test
    fun buttons_meetMinimumTouchTarget() {
        setMiniPlayer(MiniPlayerStyle.Medium)

        listOf(R.string.action_pause, R.string.action_seek_back, R.string.action_seek_forward).forEach { id ->
            rule.onNodeWithContentDescription(str(id))
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
        }
    }



}
