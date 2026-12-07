package dev.boomgar.lifetap

import android.graphics.Typeface
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import kotlin.math.roundToInt

data class Tint(val label: String, val light: Int, val dark: Int, val ink: Int)

private fun tint(label: String, light: String, dark: String, ink: String) =
    Tint(label, light.toColorInt(), dark.toColorInt(), ink.toColorInt())

/**
 * Shared styling for the table canvas and Material dialogs. [TableMetrics] holds the matching
 * dimensions needed by pure Kotlin placement, dragging, accessibility and hit testing. Vector paths
 * stay in the painter in local icon coordinates.
 */
internal object LifeTapTheme {
    val palette =
        listOf(
            tint("Jade", "#11665E", "#093333", "#A1F8DA"),
            tint("Coral", "#984336", "#492128", "#FFC5A5"),
            tint("Violet", "#634A90", "#2C244D", "#E1CAFF"),
            tint("Blue", "#235D90", "#122E50", "#ACDFFF"),
            tint("Gold", "#815D1B", "#3F3018", "#FFE294"),
            tint("Rose", "#8C395E", "#462036", "#FFBFD9"),
        )

    private val colors =
        darkColorScheme(
            primary = Color(palette.first().ink),
            onPrimary = Color(0xFF073C33),
            primaryContainer = Color(0xFF155448),
            onPrimaryContainer = Color(palette.first().ink),
            secondary = Color(0xFFB9CCC7),
            secondaryContainer = Color(0xFF34383E),
            onSecondaryContainer = Color(0xFFF6F5F1),
            surface = Color(0xFF191C20),
            onSurface = Color(0xFFF7F5EE),
            onSurfaceVariant = Color(0xFFC2C6CE),
            surfaceContainerHigh = Color(0xFF22262B),
            outline = Color(0xFF81898E),
        )
    private val typography = Typography()
    private val shapes = Shapes()

    @Composable
    operator fun invoke(content: @Composable () -> Unit) {
        MaterialTheme(
            colorScheme = colors,
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }

    object Dialog {
        val maxWidth = 440.dp
        const val widthFraction = .90f
        val padding = 20.dp
        val rowGap = 10.dp
        val columnGap = 8.dp
        val stepperPadding = 4.dp

        @Composable
        fun seatButtonColors(tint: Tint) =
            ButtonDefaults.buttonColors(Color(tint.light), Color(tint.ink))
    }

    object Text {
        val face: Typeface by lazy { Typeface.create(Typeface.DEFAULT, 600, false) }
        const val delta = 23f
        const val partner = 14f
        const val counterKey = 15f
        const val start = 16f
        const val first = 18f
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
        const val inactiveOpacity = 102
        const val separatorOpacity = 50
        const val separatorWidth = 1f
        const val separatorInset = 8f
        const val centerRadiusFraction = .83f
        const val centerFillOpacity = 19
        const val iconStroke = 2.2f
        const val iconRevealStart = .38f
        const val dotRadius = 2.35f
        const val dotSpacing = 9f
        val ring = 0xff22262b.toInt()
        val confirmFill = 0xff135d43.toInt()
        val confirmInk = 0xffc1ffdc.toInt()
        val cancelFill = 0xff772d37.toInt()
        val cancelInk = 0xffffd8d6.toInt()
        val resultFill = 0xffa1f8da.toInt()
        const val ringDesignWidth = TableMetrics.outerMenuRadius - TableMetrics.menuRadius
        const val resultHalfWidth = 28f
        const val resultHalfHeight = 19f
        const val actionStroke = 3.2f
        const val removalScale = 1.25f
        const val slashGap = 5.5f
    }

    object Counter {
        val flagFill = Board.dark
        const val valueSize = 1.12f
        const val valueWidth = 1.46f
        const val borderFraction = .10f
        const val iconDisk = 21f
        const val pickerIconScale = 1.22f
        const val letterSize = 21f
        const val signRadius = 13f
        const val shade = 88
        const val activeWash = 38
    }

    object Damage {
        const val bridgeWidth = 4f
        const val sectionInset = 4f + bridgeWidth / 2f
        const val fadeToolsBy = .35f
        const val switchInkAt = .4f
        const val outline = 2f
        const val selectedGap = 2f
        const val selectedStroke = 2f

        /** A crown and every total it deals share one treatment, even on another seat's color. */
        data class Mark(val fill: Int, val ink: Int, val border: Int?)

        fun mark(source: Int, number: Int): Mark =
            if (number % 2 == 0) Mark(Board.dark, source, source)
            else Mark(source, Board.dark, null)
    }

    object Roll {
        const val frames = 9
        const val firstFrameMs = 55L
        const val slowdownMs = 12L
        const val winnerWash = 0x26ffffff
        const val winnerStroke = 9f
        const val otherShade = 0x55000000
        const val badgeHalfWidth = 47f
        const val badgeHalfHeight = 15f
        const val dieStroke = 1.65f
    }

    object Board {
        val dark = 0xff15181d.toInt()
        val ivory = 0xfff7f5ee.toInt()
        const val gradientReach = 1.24f
        const val dividerStroke = 2.5f
        const val dividerBorder = 1f
        const val gripOffset = 48f
        const val gripHalfLength = 13f
        const val gripRadius = 4f
        const val dividerOutline = 0x55ffffff
        const val dividerSeparator = 0x40ffffff
        val gripDots = 0xcaffffff.toInt()
        const val menuOutline = 0x65ffffff
        const val menuOutlineWidth = 1.3f
        const val startOutlineWidth = 5f
        const val signOpacity = 188
        const val rotationOpacity = 205
        const val disabledCrownOpacity = 130
        const val iconStroke = 1.9f
        const val lifeSignRadius = 10f
        const val lifeSignStroke = 2.6f
        const val commanderSignRadius = 6.4f
        const val dividerSignRadius = 7.5f
    }

    /** A single translucent surface connects each set of related controls. */
    object Pill {
        /** 0 leaves the seat unchanged. 1 makes the controls' background opaque black. */
        const val darkness = .20f
        val fill = (darkness.coerceIn(0f, 1f) * 255f).roundToInt() shl 24
        const val inset = TableMetrics.pillInset
        const val radius = TableMetrics.controlRadius - inset
        const val scorePadding = 10f
        const val roundness = TableMetrics.pillRoundness
    }
}
