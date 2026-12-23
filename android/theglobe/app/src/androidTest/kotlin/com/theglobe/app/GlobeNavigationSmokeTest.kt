package com.theglobe.app

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlobeNavigationSmokeTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun navigatesMoviesTvMusicServerTabs() {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_START_ROUTE, "movies")
        }
        ActivityScenario.launch<MainActivity>(intent).use {
            composeRule.waitUntil(timeoutMillis = 10_000) {
                runCatching {
                    composeRule.onNodeWithText("Movies").assertIsDisplayed()
                    true
                }.getOrDefault(false)
            }
            composeRule.onNodeWithText("TV Shows").performClick()
            composeRule.onNodeWithText("Music").performClick()
            composeRule.onNodeWithText("Server").performClick()
            composeRule.onNodeWithText("Overview").assertIsDisplayed()
        }
    }
}
