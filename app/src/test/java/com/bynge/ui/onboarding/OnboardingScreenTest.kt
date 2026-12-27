package com.bynge.ui.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.bynge.ui.theme.EuthopiarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class OnboardingScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testOnboardingPagingButtonVisibility() {
        var completed = false
        composeTestRule.setContent {
            EuthopiarTheme {
                OnboardingScreen(onComplete = { completed = true })
            }
        }

        // Page 0: Get Started should be displayed
        composeTestRule.onNodeWithText("Get Started").assertIsDisplayed()

        // Click Get Started to go to Page 1
        composeTestRule.onNodeWithText("Get Started").performClick()
        composeTestRule.waitForIdle()

        // Page 1: Check Back and Continue
        val backNode = composeTestRule.onNodeWithContentDescription("Back")
        backNode.assertIsDisplayed()

        // Enter profile name to satisfy validation
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Alex")
        composeTestRule.waitForIdle()

        val continueNode = composeTestRule.onNodeWithText("Continue")
        continueNode.assertIsDisplayed()

        // Click Continue to go to Page 2
        continueNode.performClick()
        composeTestRule.waitForIdle()

        // Page 2: Check Enter EIGHT
        val enterNode = composeTestRule.onNodeWithText("Enter EIGHT")
        enterNode.assertIsDisplayed()
    }
}
