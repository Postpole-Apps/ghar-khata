package com.postpole.gharkhata.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.util.Locale

/** Renders [content] in the given language tag ("en" or "hi") at the given font scale. */
@Composable
internal fun WithLocaleAndFontScale(languageTag: String, fontScale: Float, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val locale = Locale.forLanguageTag(languageTag)
    Locale.setDefault(locale)
    val config = Configuration(LocalConfiguration.current).apply {
        setLocale(locale)
        this.fontScale = fontScale
    }
    val context = base.createConfigurationContext(config)
    CompositionLocalProvider(
        LocalContext provides context,
        LocalConfiguration provides config,
        LocalDensity provides Density(context.resources.displayMetrics.density, fontScale),
    ) { content() }
}

/**
 * No Text on screen is ellipsized or cut off by a line limit. (TextLayoutResult.hasVisualOverflow is not
 * used: it also reports true for text that fits.)
 */
internal fun ComposeContentTestRule.assertNoClippedText() {
    val nodes = onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true,
    ).fetchSemanticsNodes()
    nodes.forEach { node ->
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        results.forEach { layout ->
            val text = layout.layoutInput.text.text
            val last = layout.lineCount - 1
            val ellipsized = (0..last).any { layout.isLineEllipsized(it) }
            // Text cut off by a maxLines limit has fewer visible characters than the string.
            val truncated = layout.getLineEnd(last, visibleEnd = true) < text.trimEnd().length
            assertFalse("ellipsized text: $text", ellipsized)
            assertFalse("truncated text: $text", truncated)
        }
    }
}

/** The node's touch target is at least 48 dp in both directions. */
internal fun ComposeContentTestRule.assertMinTouchTarget(name: String, node: SemanticsNodeInteraction) {
    val bounds = node.fetchSemanticsNode().touchBoundsInRoot
    val min = with(density) { 48.dp.toPx() }
    assertTrue("$name width ${bounds.width}", bounds.width >= min)
    assertTrue("$name height ${bounds.height}", bounds.height >= min)
}
