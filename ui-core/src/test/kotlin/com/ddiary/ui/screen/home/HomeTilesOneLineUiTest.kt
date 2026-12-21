package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.extension.HomeTileLine
import com.ddiary.ui.extension.HomeTileSlots
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every Home tile text stays on one line at 360 dp and font scale 1.3 (UI spec 0013 sections 2, 6, 7; D319). */
@Config(fontScale = 1.3f)
class HomeTilesOneLineUiTest : HomeTilesFitSupport() {

    @Test
    fun everyTileTextHasOneLineInEnglish() {
        showTiles(total = "24.5")
        assertEveryTileTextHasOneLine(expectedTexts = 13)
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp")
    fun everyTileTextHasOneLineInRussian() {
        showTiles(total = "24,5", tirTitle = RU_TIR_TITLE)
        assertEveryTileTextHasOneLine(expectedTexts = 13)
    }

    @Test
    fun everyFullTileTextHasOneLineInEnglish() {
        showTiles(total = "24.5", lines = FullLines("IOB 2.1", "COB 24", "below 2%"))
        assertEveryTileTextHasOneLine(expectedTexts = 16)
        assertNoTextBelowScaleOneSize()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp")
    fun everyFullTileTextHasOneLineInRussian() {
        showTiles(total = "24,5", lines = FullLines("IOB 2,1", "COB 24", "ниже 2%"), tirTitle = RU_TIR_TITLE)
        assertEveryTileTextHasOneLine(expectedTexts = 16)
        assertNoTextBelowScaleOneSize()
    }

    @Test
    fun noTileTextShrinksBelowItsSizeAtFontScaleOne() {
        showTiles(total = "24.5")
        assertNoTextBelowScaleOneSize()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp")
    fun noTileTextShrinksBelowItsSizeAtFontScaleOneInRussian() {
        showTiles(total = "24,5", tirTitle = RU_TIR_TITLE)
        assertNoTextBelowScaleOneSize()
    }

    @Test
    fun tileTextsStartEightDpInsideTheTile() {
        showTiles(total = "24.5")
        val tile = composeRule.onNodeWithContentDescription("Insulin, 22 units, 1 hour 59 minutes ago")
            .fetchSemanticsNode().boundsInRoot
        val label = composeRule.onNodeWithText("Insulin", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals(with(composeRule.density) { 8.dp.toPx() }, label.left - tile.left, 0.5f)
    }
}

/** At font scale 1.0 no Home tile text shrinks (UI spec 0013 section 7). */
class HomeTilesScaleOneUiTest : HomeTilesFitSupport() {
    @Test
    fun nothingShrinksAtFontScaleOne() {
        showTiles(total = "24.5")
        val texts = tileTexts()
        val shrunk = texts.filter { kotlin.math.abs(it.neededDp - it.widthAtThemeSizeDp) > 1.5f }
        assertTrue(shrunk.isEmpty(), "tile texts that shrink at scale 1.0: $shrunk")
        assertTrue(texts.all { it.lines == 1 }, "tile texts: $texts")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class HomeTilesFitSupport {
    @get:Rule
    val composeRule = createComposeRule()

    protected fun tileTexts(): List<TileText> {
        val texts = mutableListOf<TileText>()
        collectTexts(composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode(), texts)
        return texts
    }

    /** Width of the laid-out text if it were drawn at [size] (the auto size does not change `layoutInput.style`). */
    protected fun widthDp(layout: TextLayoutResult, size: TextUnit): Float {
        val measurer = TextMeasurer(
            createFontFamilyResolver(RuntimeEnvironment.getApplication()),
            composeRule.density,
            LayoutDirection.Ltr,
        )
        val measured = measurer.measure(
            text = layout.layoutInput.text,
            style = layout.layoutInput.style.copy(fontSize = size),
            softWrap = false,
            maxLines = 1,
        )
        return with(composeRule.density) { measured.multiParagraph.maxIntrinsicWidth.toDp().value }
    }

    protected fun assertNoTextBelowScaleOneSize() {
        val tooSmall = tileTexts().filter { it.neededDp < it.widthAtScaleOneSizeDp - 1.5f }
        assertTrue(tooSmall.isEmpty(), "tile texts below their size at font scale 1.0: $tooSmall")
    }

    protected fun assertEveryTileTextHasOneLine(expectedTexts: Int) {
        val texts = tileTexts()
        assertEquals(expectedTexts, texts.size, "tile texts: $texts")
        val wrapped = texts.filter { it.lines != 1 }
        assertTrue(wrapped.isEmpty(), "tile texts that wrap: $wrapped")
    }

    protected fun collectTexts(node: SemanticsNode, out: MutableList<TileText>) {
        val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        if (text != null && layouts.isNotEmpty()) {
            val layout = layouts.first()
            val density = composeRule.density
            out += TileText(
                text = text,
                lines = layout.lineCount,
                neededDp = with(density) { layout.multiParagraph.maxIntrinsicWidth.toDp().value },
                availableDp = with(density) { layout.layoutInput.constraints.maxWidth.toDp().value },
                widthAtThemeSizeDp = widthDp(layout, layout.layoutInput.style.fontSize),
                widthAtScaleOneSizeDp = widthDp(
                    layout,
                    (layout.layoutInput.style.fontSize.value / density.fontScale).sp,
                ),
            )
        }
        node.children.forEach { collectTexts(it, out) }
    }

    protected class FullLines(val iob: String, val cob: String, val below: String)

    protected fun showTiles(total: String, lines: FullLines? = null, tirTitle: String = "TIR 24 h") {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    statTileGrid(
                        tiles = HomeTilesUi(
                            insulinDoseText = "22",
                            insulinAge = HomeAge.HoursMinutes(1, 59),
                            insulinLast24hText = total,
                            insulinDosePluralCount = 22,
                            insulinLast24hPluralCount = 24,
                            carbsLast24hText = "150",
                            meal = HomeMealTileUi("meal", "150", HomeAge.HoursMinutes(1, 59)),
                        ),
                        slots = ChartSlots().withTiles(
                            HomeTileSlots(
                                insulinLine = lines?.let { HomeTileLine(it.iob, it.iob) },
                                foodLine = lines?.let { HomeTileLine(it.cob, it.cob) },
                            ),
                        ),
                        extraTile = {
                            statTile(
                                content = StatTileContent(tirTitle, "72%", "70–180", extraText = lines?.below),
                                contentDescription = null,
                            )
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    protected data class TileText(
        val text: String,
        val lines: Int,
        val neededDp: Float,
        val availableDp: Float,
        val widthAtThemeSizeDp: Float,
        val widthAtScaleOneSizeDp: Float,
    )
}

/** The `full_tir_title` value in ui-full values-ru; `:ui-core` tests cannot read `:ui-full` resources. */
private const val RU_TIR_TITLE = "TIR 24 ч"
