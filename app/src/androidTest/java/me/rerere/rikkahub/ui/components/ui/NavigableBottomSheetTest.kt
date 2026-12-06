package me.rerere.rikkahub.ui.components.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import me.rerere.rikkahub.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigableBottomSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private enum class Page { ROOT, SEARCH, PROVIDERS }

    @Test
    fun childBackPreservesParentStateAndRootCloseDismisses() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MaterialExpressiveTheme {
                var visible by rememberSaveable { mutableStateOf(true) }
                if (visible) {
                    val navigation = rememberSheetNavigation(Page.ROOT)
                    NavigableBottomSheet(
                        navigation = navigation,
                        onDismissRequest = { visible = false },
                        title = { it.name },
                        subtitle = { if (it == Page.ROOT) "Sheet subtitle" else null },
                        actions = { page ->
                            if (page == Page.ROOT) {
                                TextButton(onClick = { navigation.push(Page.SEARCH) }) { Text("Start search") }
                            }
                        },
                    ) { page ->
                        Column(Modifier.padding(16.dp)) {
                            when (page) {
                                Page.ROOT -> Text("Root content")
                                Page.SEARCH -> {
                                    var edits by rememberSaveable { mutableIntStateOf(0) }
                                    Button(onClick = { edits++ }) { Text("Edits: $edits") }
                                    Button(onClick = { navigation.push(Page.PROVIDERS) }) { Text("Open providers") }
                                }

                                Page.PROVIDERS -> Text("Provider content")
                            }
                        }
                    }
                } else {
                    Text("Sheet is closed")
                }
            }
        }

        compose.onNodeWithText("Sheet subtitle").assertIsDisplayed()
        compose.onNodeWithText("Start search").performClick()
        compose.onNodeWithText("Edits: 0").performClick()
        compose.onNodeWithText("Open providers").performClick()
        compose.onNodeWithText("Provider content").assertIsDisplayed()

        pressBack()
        compose.onNodeWithText("Edits: 1").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        compose.onNodeWithText("Root content").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.bottom_sheet_close)).performClick()
        compose.onNodeWithText("Sheet is closed").assertIsDisplayed()
    }
}
