package at.romeserver.nativ.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsMotion
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.rsPressable

/**
 * Abschnitt überspringen (Intro, Rückblick …): dunkles Glas, das sich in 12 s von links nach rechts mit der Akzentfarbe
 * füllt – ist es voll, geht der Knopf. Mit der Bedienung ist er danach wieder da, dann voll.
 *
 * Öffnet man die Bedienung, während er sich füllt, läuft das Füllen ungestört weiter und der Knopf gleitet über die Leiste.
 */
@Composable
fun SkipButton(
    /** Beginn und Beschriftung des Abschnitts, null = gerade keiner */
    segment: Pair<Long, String>?, controls: Boolean, low: Dp, high: Dp, modifier: Modifier = Modifier, inner: Modifier = Modifier, onSkip: () -> Unit,
) {
    val drain = remember { Animatable(0f) }
    LaunchedEffect(segment?.first) {
        if (segment != null) { drain.snapTo(0f); drain.animateTo(1f, tween(12_000, easing = LinearEasing)) } else drain.stop()
    }
    val on = segment != null && (drain.value < 1f || controls)
    // beim Ausblenden bleibt er, was und wo er war – sonst leerte er sich oder fiele im Verschwinden herunter
    var last by remember { mutableStateOf(segment) }
    if (segment != null && last != segment) last = segment
    var up by remember { mutableStateOf(controls) }
    if (on && up != controls) up = controls
    AnimatedVisibility(on, modifier, enter = fadeIn(tween(200)) + scaleIn(tween(220), initialScale = 0.94f), exit = fadeOut(tween(260))) {
        val s = last ?: return@AnimatedVisibility
        val accent = Rs.colors.accentFill
        // erscheint er mit der Bedienung zusammen, sitzt er gleich richtig; sonst gleitet er
        val bottom by animateDpAsState(if (up) high else low, tween(300, easing = RsMotion.standard), label = "hoch")
        Row(
            inner.padding(bottom = bottom).clip(CircleShape).background(Color(0xD9282A30))
                .drawBehind { drawRect(accent, size = Size(size.width * drain.value, size.height)) }
                .rsPressable(onSkip).padding(start = 17.dp, end = 21.dp, top = 11.5.dp, bottom = 11.5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            RsText(s.second, Rs.type.button, Color.White)
        }
    }
}
