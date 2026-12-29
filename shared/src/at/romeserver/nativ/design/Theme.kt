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
/** Farben mit Bedeutung – überall dieselben, damit „gut“, „wartet“ und „Fehler“ auf jeder Seite gleich aussehen */
object Status {
    val good = Color(0xFF34C77B)
    val warn = Color(0xFFF0B040)
    val bad = Color(0xFFF0605F)
    /** gefüllter roter Knopf (etwas tiefer, weiße Schrift bleibt gut lesbar) */
    val badFill = Color(0xFFD03A40)
    /** Hinweis ohne Wertung: über Tailscale, in Arbeit */
    val info = Color(0xFF6FA8F5)
}

@Immutable
data class RsColors(
    val bg: Color = Color(0xFF15171B),
    val surface: Color = Color(0xFF21242A),
    val surface2: Color = Color(0xFF2B2E36),
    val button: Color = Color(0xFF2D3039),
    val border: Color = Color(0xFF32353F),
    val bar: Color = Color(0xFF1B1D22),
    val text: Color = Color(0xFFF1F2F5),
    val textDim: Color = Color(0xFFA9ADB8),
    val accent: Color = Color(0xFFD97757),
    val accentText: Color = Color(0xFFEBA085),
    /** gefüllter Akzent (Abspielknöpfe) – etwas tiefer als der Akzent */
    val accentFill: Color = Color(0xFFB85632),
    /** Schrift und Zeichen auf [accentFill]: weiß – nur auf dem hellen Bernstein dunkel */
    val onAccent: Color = Color.White,
    val danger: Color = Status.bad,
) {
    /** mit einer Titel-Stimmung: Akzente und Knopf-Flächen im Ton des Titels, Grund bleibt ruhig */
    fun withMood(m: MoodColors?, buttons: Boolean = true): RsColors = if (m == null) this else
        copy(accent = m.accent, accentText = m.text, accentFill = m.fill, onAccent = m.on, button = if (buttons) m.button else button)

    companion object {
        fun of(accent: Palette.Accent, ground: Palette.Ground) = RsColors(
            bg = ground.bg, surface = ground.surface, surface2 = ground.surface2, button = ground.button, border = ground.border, bar = ground.bar,
            accent = accent.accent, accentText = accent.text, accentFill = accent.fill, onAccent = accent.on,
        )
    }
}

/** Farbwechsel weich (Stimmung kommt an, Akzent gewählt): jede Farbe gleitet in knapp ⅕ s hinüber */
@Composable
fun animated(c: RsColors): RsColors {
    val spec = androidx.compose.animation.core.tween<Color>(180, easing = RsMotion.standard)
    @Composable fun a(x: Color) = androidx.compose.animation.animateColorAsState(x, spec, label = "c").value
    return RsColors(
        bg = a(c.bg), surface = a(c.surface), surface2 = a(c.surface2), button = a(c.button), border = a(c.border), bar = a(c.bar),
        text = c.text, textDim = c.textDim, accent = a(c.accent), accentText = a(c.accentText), accentFill = a(c.accentFill), onAccent = a(c.onAccent), danger = c.danger,
    )
}

@Immutable
data class RsType(
    val pageTitle: TextStyle = TextStyle(fontFamily = RsFont.family, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    val sectionTitle: TextStyle = TextStyle(fontFamily = RsFont.family, fontSize = 21.5.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    /** Zwischenüberschrift in Listen, Titel von Blättern und Dialogen – überall gleich groß */
    val groupTitle: TextStyle = TextStyle(fontFamily = RsFont.family, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    val cardTitle: TextStyle = TextStyle(fontFamily = RsFont.family, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
    val cardSub: TextStyle = TextStyle(fontFamily = RsFont.family, fontSize = 11.5.sp, lineHeight = 15.sp),
    val body: TextStyle = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, lineHeight = 21.sp),
    val label: TextStyle = TextStyle(fontFamily = RsFont.family, fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    val button: TextStyle = TextStyle(fontFamily = RsFont.family, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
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
    val layout: RsLayout @Composable get() = LocalLayout.current
}

@Composable
fun RsTheme(colors: RsColors = RsColors(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalRsColors provides colors,
        LocalRsType provides RsType(),
        content = content,
    )
}
