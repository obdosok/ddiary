package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.Density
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
        assertNoClippingAndNoNeedlessShrink()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp")
    fun everyTileTextHasOneLineInRussian() {
        showTiles(total = "24,5", tirTitle = RU_TIR_TITLE)
        assertEveryTileTextHasOneLine(expectedTexts = 13)
        assertNoClippingAndNoNeedlessShrink()
    }

    @Test
    fun everyFullTileTextHasOneLineInEnglish() {
        showTiles(total = "24.5", lines = FullLines("IOB 2.1", "below 2%"))
        assertEveryTileTextHasOneLine(expectedTexts = 15)
        assertNoTextBelowScaleOneSize()
        assertNoClippingAndNoNeedlessShrink()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp")
    fun everyFullTileTextHasOneLineInRussian() {
        showTiles(total = "24,5", lines = FullLines("IOB 2,1", "ниже 2%"), tirTitle = RU_TIR_TITLE)
        assertEveryTileTextHasOneLine(expectedTexts = 15)
        assertNoTextBelowScaleOneSize()
        assertNoClippingAndNoNeedlessShrink()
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
        assertEquals(with(density) { 8.dp.toPx() }, label.left - tile.left, 0.5f)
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

    /** The composition's own density, with the nonlinear font scale that `composeRule.density` lacks. */
    private var compositionDensity: Density? = null
    protected val density: Density get() = checkNotNull(compositionDensity) { "showTiles first" }

    protected fun tileTexts(): List<TileText> {
        val texts = mutableListOf<TileText>()
        collectTexts(composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode(), texts)
        return texts
    }

    /** Width of the laid-out text if it were drawn at [size] (the auto size does not change `layoutInput.style`). */
    protected fun widthDp(layout: TextLayoutResult, size: TextUnit): Float {
        val measurer = TextMeasurer(
            createFontFamilyResolver(RuntimeEnvironment.getApplication()),
            density,
            LayoutDirection.Ltr,
        )
        val measured = measurer.measure(
            text = layout.layoutInput.text,
            style = layout.layoutInput.style.copy(fontSize = size),
            softWrap = false,
            maxLines = 1,
        )
        return with(density) { measured.multiParagraph.maxIntrinsicWidth.toDp().value }
    }

    /** A text is never clipped, and one that fits at its theme size is drawn at it (UI spec 0013 section 7). */
    protected fun assertNoClippingAndNoNeedlessShrink() {
        val texts = tileTexts()
        val clipped = texts.filter { it.visualOverflow }
        assertTrue(clipped.isEmpty(), "tile texts clipped: $clipped")
        val needless = texts.filter {
            it.widthAtThemeSizeDp <= it.availableDp && kotlin.math.abs(it.neededDp - it.widthAtThemeSizeDp) > 0.5f
        }
        assertTrue(needless.isEmpty(), "tile texts shrunk while they fit: $needless")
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
            out += TileText(
                text = text,
                lines = layout.lineCount,
                neededDp = with(density) { layout.multiParagraph.maxIntrinsicWidth.toDp().value },
                availableDp = with(density) { layout.layoutInput.constraints.maxWidth.toDp().value },
                visualOverflow = layout.hasVisualOverflow,
                maxHeightPx = layout.layoutInput.constraints.maxHeight,
                heightPx = layout.size.height,
                widthAtThemeSizeDp = widthDp(layout, layout.layoutInput.style.fontSize),
                widthAtScaleOneSizeDp = widthDp(
                    layout,
                    (layout.layoutInput.style.fontSize.value / density.fontScale.coerceAtLeast(1f)).sp,
                ),
            )
        }
        node.children.forEach { collectTexts(it, out) }
    }

    protected class FullLines(val iob: String, val below: String)

    protected fun showTiles(total: String, lines: FullLines? = null, tirTitle: String = "TIR 24 h") {
        composeRule.setContent {
            compositionDensity = LocalDensity.current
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
                            HomeTileSlots(insulinLine = lines?.let { HomeTileLine(it.iob, it.iob) }),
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
        val visualOverflow: Boolean,
        val maxHeightPx: Int,
        val heightPx: Int,
    )
}

/** The `full_tir_title` value in ui-full values-ru; `:ui-core` tests cannot read `:ui-full` resources. */
private const val RU_TIR_TITLE = "TIR 24 ч"
