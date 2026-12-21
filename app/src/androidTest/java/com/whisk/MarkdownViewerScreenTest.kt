package com.whisk

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.whisk.ui.screens.viewer.MarkdownViewerScreen
import com.whisk.ui.screens.viewer.MarkdownViewerUiState
import com.whisk.ui.theme.WhiskTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownViewerScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testMarkdownViewerScreenDisplaysContent() {
        val state = MarkdownViewerUiState(
            title = "Test Markdown Document",
            content = "# Heading 1\nThis is a sample markdown paragraph.",
            wordCount = 7,
            charCount = 48,
            lineCount = 2,
            isEditing = false,
        )

        composeTestRule.setContent {
            WhiskTheme {
                MarkdownViewerScreen(
                    state = state,
                    onTitleChange = {},
                    onContentChange = {},
                    onToggleEditMode = {},
                    onSaveChanges = {},
                    onImportToVault = {},
                    onExportAsMarkdown = {},
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Test Markdown Document").assertIsDisplayed()
        composeTestRule.onNodeWithText("Edit Document").assertIsDisplayed()
    }

    @Test
    fun testTogglingEditModeTriggersCallback() {
        var editToggled = false
        val state = MarkdownViewerUiState(
            title = "Editable Doc",
            content = "Editable content",
            isEditing = false,
        )

        composeTestRule.setContent {
            WhiskTheme {
                MarkdownViewerScreen(
                    state = state,
                    onTitleChange = {},
                    onContentChange = {},
                    onToggleEditMode = { editToggled = true },
                    onSaveChanges = {},
                    onImportToVault = {},
                    onExportAsMarkdown = {},
                    onBackClick = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Edit Document").performClick()
        assertTrue(editToggled)
    }
}
