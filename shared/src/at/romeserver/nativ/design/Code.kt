package at.romeserver.nativ.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Länge eines Quick-Connect-Codes */
const val CODE_LEN = 6

/** Sechs Kästchen für einen Quick-Connect-Code, in der Mitte etwas Luft (123 456). [at]: Kästchen, das als nächstes dran ist */
@Composable
fun CodeBoxes(code: String, modifier: Modifier = Modifier, at: Int = -1, wrong: Boolean = false, ground: Color = Rs.colors.surface2) {
    val c = Rs.colors
    Row(modifier.widthIn(max = 360.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(CODE_LEN) { i ->
            if (i == CODE_LEN / 2) Spacer(Modifier.width(5.dp))
            val shape = RoundedCornerShape(13.dp)
            val line by animateColorAsState(if (wrong) c.danger.copy(alpha = 0.7f) else if (i == at) c.accent else Color.White.copy(alpha = 0.06f), tween(160), label = "rand")
            Box(Modifier.weight(1f).height(58.dp).clip(shape).background(ground).border(if (i == at) 1.5.dp else 1.dp, line, shape), contentAlignment = Alignment.Center) {
                code.getOrNull(i)?.let { RsText(it.toString(), TextStyle(fontFamily = RsFont.family, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold), c.text) }
            }
        }
    }
}

/** Eingabe dazu: ein einziges Feld hinter den Kästchen – so gehen auch Einfügen und Löschen wie gewohnt */
@Composable
fun CodeField(code: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, wrong: Boolean = false) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    BasicTextField(
        // Schreibmarke immer am Ende: mitten im Code gibt es nichts zu bearbeiten
        value = TextFieldValue(code, TextRange(code.length)),
        onValueChange = { v ->
            // nach einem falschen Code fängt die nächste Ziffer von vorne an
            val t = if (wrong && v.text.length > code.length) v.text.removePrefix(code) else v.text
            t.filter { it in '0'..'9' }.take(CODE_LEN).let { if (it != code) onChange(it) }
        },
        modifier = modifier.semantics { contentDescription = "Code" }, singleLine = true, interactionSource = src,
        textStyle = TextStyle(color = Color.Transparent), cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        decorationBox = { inner ->
            Box {
                CodeBoxes(code, at = if (focused) code.length.coerceAtMost(CODE_LEN - 1) else -1, wrong = wrong)
                Box(Modifier.matchParentSize()) { inner() }
            }
        },
    )
}
