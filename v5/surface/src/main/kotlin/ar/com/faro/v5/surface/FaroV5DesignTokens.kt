package ar.com.faro.v5.surface

import androidx.compose.ui.unit.dp

object FaroV5Spacing {
    val compact = 4.dp
    val small = 8.dp
    val medium = 12.dp
    val large = 16.dp
    val screen = 20.dp
    val spacious = 24.dp
    val hero = 32.dp
}

object FaroV5Corner {
    val compact = 8.dp
    val control = 12.dp
    val card = FaroV5ProductGeometry.cardRadiusDp.dp
    val bubble = 20.dp
    val sheet = FaroV5ProductGeometry.buttonRadiusDp.dp
}

object FaroV5Minimums {
    val interactiveTarget = FaroV5ProductGeometry.targetDp.dp
}

// Product visual values shared by native and Compose. Variants preserve the
// accepted DEV baseline; this is presentation, not authority or owner state.
data class FaroV5ProductTone(val dark: Int, val light: Int) {
    fun resolve(darkTheme: Boolean): Int = if (darkTheme) dark else light
}

object FaroV5ProductPalette {
    // D25 premium surface variants. Compose background intentionally differs
    // by one dark channel to preserve its already approved baseline.
    val page = FaroV5ProductTone(0xFF141217.toInt(), 0xFFFAF8FC.toInt())
    val pageEnd = FaroV5ProductTone(0xFF21192C.toInt(), 0xFFF2EDF8.toInt())
    val ink = FaroV5ProductTone(0xFFF1EDF4.toInt(), 0xFF221E27.toInt())
    val muted = FaroV5ProductTone(0xFFD1CBD7.toInt(), 0xFF544C5B.toInt())
    val card = FaroV5ProductTone(0xFF241F2C.toInt(), 0xFFFFFFFF.toInt())
    val cardEnd = FaroV5ProductTone(0xFF211B2A.toInt(), 0xFFF8F4FD.toInt())
    val elevatedEnd = FaroV5ProductTone(0xFF30253C.toInt(), 0xFFF1E8FD.toInt())
    val low = FaroV5ProductTone(0xFF1B191E.toInt(), 0xFFF6F2F8.toInt())
    val primary = FaroV5ProductTone(0xFFD0B9FF.toInt(), 0xFF60438F.toInt())
    val primaryContainer = FaroV5ProductTone(0xFF382A50.toInt(), 0xFFEDE2FC.toInt())
    val onPrimaryContainer = FaroV5ProductTone(0xFFF5ECFF.toInt(), 0xFF2C1950.toInt())
    val outline = FaroV5ProductTone(0xFF42394E.toInt(), 0xFFDED4E8.toInt())
    val featuredOutline = FaroV5ProductTone(0xFF66537E.toInt(), 0xFFCBB8E5.toInt())
    val selectedChip = FaroV5ProductTone(0xFFC4A0FA.toInt(), 0xFFE9D9FC.toInt())
    val selectedInk = FaroV5ProductTone(0xFF20132D.toInt(), 0xFF2C1950.toInt())
    val critical = FaroV5ProductTone(0xFFFFB4AB.toInt(), 0xFFB3261E.toInt())
    val attention = FaroV5ProductTone(0xFFF5C66A.toInt(), 0xFF805500.toInt())
    val unavailable = FaroV5ProductTone(0xFFA6A0AD.toInt(), 0xFF736B79.toInt())
    val composeBackground = FaroV5ProductTone(0xFF141317.toInt(), page.light)
}

object FaroV5ProductGeometry {
    const val shapeRadiusDp = 13
    const val cardRadiusDp = 16
    const val chipRadiusDp = 18
    const val buttonRadiusDp = 24
    const val targetDp = 48
    const val iconDp = 18
    const val chipInsetDp = 6
    const val iconGapDp = 5
    const val badgeExtraDp = 4
    const val delicateStrokeDp = .65f
    const val standardStrokeDp = 1f
    const val buttonTextSp = 13f
}

/** Visual role only: callers map their existing, authorized business states. */
enum class FaroV5ProductIndicatorTone {
    NEUTRAL, PREVENTIVE, UNAVAILABLE;
    fun color(darkTheme: Boolean): Int = when (this) {
        NEUTRAL -> FaroV5ProductPalette.primary
        PREVENTIVE -> FaroV5ProductPalette.attention
        UNAVAILABLE -> FaroV5ProductPalette.unavailable
    }.resolve(darkTheme)
}
