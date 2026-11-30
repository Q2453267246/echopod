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
        rule.onNodeWithText(str(R.string.mini_player_subtitle, "夜航电台", "1.2")).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_pause)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertDoesNotExist()
        rule.onNodeWithContentDescription(str(R.string.player_seek_forward, 30)).assertDoesNotExist()
    }


    @Test
    fun medium_showsSkipButtonsAndRemaining() {
        setMiniPlayer(MiniPlayerStyle.Medium)

        rule.onNodeWithText(str(R.string.mini_player_subtitle_remaining, "夜航电台", "1.2", 23)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.player_seek_forward, 30)).assertIsDisplayed()
    }


    @Test
    fun paused_showsPlayIcon() {
        setMiniPlayer(MiniPlayerStyle.Compact, nowPlaying = SampleNowPlaying.copy(isPlaying = false))

        rule.onNodeWithContentDescription(str(R.string.player_play)).assertIsDisplayed()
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

        rule.onNodeWithContentDescription(str(R.string.player_pause)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_seek_back, 15)).performClick()
        rule.onNodeWithContentDescription(str(R.string.player_seek_forward, 30)).performClick()

        assertEquals(1, toggles)
        assertEquals(1, backs)
        assertEquals(1, forwards)
    }

    @Test
    fun buttons_meetMinimumTouchTarget() {
        setMiniPlayer(MiniPlayerStyle.Medium)

        listOf(
            str(R.string.player_pause),
            str(R.string.player_seek_back, 15),
            str(R.string.player_seek_forward, 30),
        ).forEach { description ->
            rule.onNodeWithContentDescription(description)
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
        }
    }



}
