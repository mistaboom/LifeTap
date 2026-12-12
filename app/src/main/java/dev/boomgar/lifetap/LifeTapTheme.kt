package dev.boomgar.lifetap

import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils

/**
 * Shared styling for the table canvas and Material dialogs. [TableMetrics] holds the matching
 * dimensions needed by pure Kotlin placement, dragging, accessibility and hit testing. Vector paths
 * stay in the painter in local icon coordinates.
 */
internal object LifeTapTheme {
    val themes = tableThemes
    val default = themes.first()

    fun byId(id: String?): TableTheme {
        // Keep existing installs in the closest color family when a palette is retired.
        val current =
            when (id) {
                "arcade",
                "tide" -> "ice"
                "ember" -> "fire"
                "sorbet",
                "fresco",
                "paper" -> "grove"
                else -> id
            }
        return themes.firstOrNull { it.id == current } ?: default
    }

    @Composable
    operator fun invoke(theme: TableTheme = default, content: @Composable () -> Unit) =
        ThemeMaterial(theme, content)

    object Dialog {
        val maxWidth = 440.dp
        const val widthFraction = .90f
        val padding = 20.dp
        val rowGap = 10.dp
        val columnGap = 8.dp
        val stepperPadding = 4.dp

        fun frame(theme: TableTheme) = BorderStroke(Board.dividerStroke.dp, Color(theme.divider))

        @Composable
        fun seatButtonColors(tint: Tint) =
            ButtonDefaults.buttonColors(Color(tint.light), Color(tint.ink))

        @Composable
        fun seatEditColors(tint: Tint) =
            ButtonDefaults.textButtonColors(contentColor = Color(tint.ink))
    }

    /** Radius is relative to the fitted glyph size. A null glow leaves the ink flat. */
    data class Glow(val radius: Float, val opacity: Int)

    object Text {
        val face: Typeface by lazy { Typeface.create(Typeface.DEFAULT, 600, false) }
        const val delta = 23f
        const val partner = 14f
        const val seatLetter = 18f
        const val counterKey = 15f
        const val start = 16f
        const val first = 18f
        const val preference = 14f
        const val die = 21f
        const val dieResult = 26f
        // Fractions of the fitted text size keep the mark proportional even in narrow seats.
        const val underlineGap = .064f
        const val underlineWeight = .038f
        const val minimumUnderline = 1f
        const val scoreWidth = (TableMetrics.scoreHalfWidth - Pill.scorePadding) * 2f
    }

    object Dial {
        const val durationMs = 240L
        const val boardShade = 76
        const val symbolRadius = 13f
        const val menuIconScale = 1.22f
        const val inactiveOpacity = 102
        const val separatorInset = 8f
        const val dotRadius = 2.35f
        const val dotSpacing = 9f
        const val resultHalfWidth = 28f
        const val resultHalfHeight = 19f
        const val actionStroke = 3f
        const val slashGap = 5.5f
        const val preferenceIconY = -8f
        const val preferenceLabelY = 15f
        const val preferenceLabelWidth = 92f

        // Blend against the disk once so overlapping strokes stay equally dim.
        fun iconInk(theme: TableTheme, action: Action, dim: Float): Int {
            val opacity = 1f - dim * (1f - inactiveOpacity / 255f)
            return ColorUtils.blendARGB(theme.base, theme.actionInk(action), opacity)
        }
    }

    object Samples {
        const val width = 84f
        const val height = 20f
        const val dot = 3.25f
        const val nameSize = 14f
        const val corner = 5f
        const val previewSize = 24f
    }

    object Counter {
        const val valueSize = 1.12f
        const val valueWidth = 1.46f
        const val borderFraction = .10f
        const val iconDisk = 21f
        const val letterSize = 21f
        const val nameLineHeight = 18f
        const val activeWash = 38
    }

    object Damage {
        const val fadeToolsBy = .35f
        const val switchInkAt = .4f
        const val outline = 2f
        const val selectedGap = 2f
        const val selectedStroke = 2f

        /** A crown and every total it deals share one treatment, even on another seat's color. */
        data class Mark(val fill: Int, val ink: Int, val border: Int?)

        fun mark(base: Int, source: Int, number: Int): Mark =
            if (number % 2 == 0) Mark(base, source, source) else Mark(source, base, null)
    }

    object Roll {
        const val frames = 9
        const val firstFrameMs = 55L
        const val slowdownMs = 12L
        const val otherShade = 0x55000000
        const val badgeHalfWidth = 47f
        const val badgeHalfHeight = 15f
        const val dieStroke = 1.65f
    }

    object Board {
        const val gradientReach = 1.24f
        // In board dp, independent of seat fitting and dial scale. Interior rules inherit it.
        const val dividerStroke = 2.5f
        const val highlightWidth = 4f
        const val highlightInset = 4f + highlightWidth / 2f
        const val separatorWidth = dividerStroke * .55f
        const val separatorOpacity = 140
        const val gripOffset = 48f
        const val gripHalfLength = 13f
        const val gripRadius = 4f
        const val signOpacity = 188
        const val disabledCrownOpacity = 130
        const val iconStroke = 1.9f
        const val lifeSignRadius = 10f
        const val lifeSignStroke = 2.6f
        const val commanderSignRadius = 6.4f
        const val dividerSignRadius = 7.5f
    }

    /** A single translucent surface connects each set of related controls. */
    object Pill {
        const val inset = TableMetrics.pillInset
        const val radius = TableMetrics.controlRadius - inset
        const val scorePadding = 10f
        const val roundness = TableMetrics.pillRoundness
    }
}
