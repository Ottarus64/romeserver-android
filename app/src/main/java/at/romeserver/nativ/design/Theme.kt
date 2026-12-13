package at.romeserver.nativ.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Das Romeserver-Design – 1:1 aus dem Web-Theme übertragen (romeserver-extras, Grundfarben „Standard“).
 * Ruhig, dunkel, Akzent Terrakotta; Rundungen 12 dp; Bewegungen kurz und weich.
 */
@Immutable
data class RsColors(
    val bg: Color = Color(0xFF18191C),
    val surface: Color = Color(0xFF222327),
    val surface2: Color = Color(0xFF2A2B31),
    val button: Color = Color(0xFF2B2C32),
    val border: Color = Color(0xFF2A2B30),
    val bar: Color = Color(0xFF222328),
    val text: Color = Color(0xFFEEEEF1),
    val textDim: Color = Color(0xFFA7A9B2),
    val accent: Color = Color(0xFFD97757),
    val accentText: Color = Color(0xFFEBA085),
    val danger: Color = Color(0xFFE5484D),
)

@Immutable
data class RsType(
    val pageTitle: TextStyle = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    val sectionTitle: TextStyle = TextStyle(fontSize = 18.5.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp),
    val cardTitle: TextStyle = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
    val cardSub: TextStyle = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp),
    val body: TextStyle = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    val label: TextStyle = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    val button: TextStyle = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
)

object RsShapes {
    val card = RoundedCornerShape(12.dp)
    val small = RoundedCornerShape(8.dp)
    val pill = RoundedCornerShape(50)
    val capsule = RoundedCornerShape(26.dp)
}

object RsMotion {
    /** Standard: ruhig an- und auslaufend (Material „standard“) */
    val standard = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    /** Hereinkommen: schnell los, weich auslaufen (wie die Seitenwechsel im Web) */
    val enter = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
    /** Wegfahren/Ausblenden */
    val exit = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    /** Blatt/Kapsel: kein langes Nachkriechen am Ende */
    val sheet = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    const val FAST = 160
    const val MEDIUM = 280
}

val LocalRsColors = staticCompositionLocalOf { RsColors() }
val LocalRsType = staticCompositionLocalOf { RsType() }

object Rs {
    val colors: RsColors @Composable get() = LocalRsColors.current
    val type: RsType @Composable get() = LocalRsType.current
}

@Composable
fun RsTheme(colors: RsColors = RsColors(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalRsColors provides colors,
        LocalRsType provides RsType(),
        content = content,
    )
}
