package at.romeserver.nativ.update

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import at.romeserver.nativ.design.Palette
import at.romeserver.nativ.design.Rs
import at.romeserver.nativ.design.RsButton
import at.romeserver.nativ.design.RsText
import at.romeserver.nativ.design.sheetBox
import at.romeserver.nativ.design.sheetShape
import at.romeserver.nativ.design.wheel
import kotlinx.coroutines.launch

/** eine wichtige Neuerung */
class Feature(val icon: ImageVector, val hue: Int, val title: String, val text: String)

/**
 * „Was ist neu“: kommt nach dem Update beim ersten Öffnen einmal von selbst, später unter App & Updates. Für Android und Linux
 * getrennt geschrieben. Neue Übersicht: [ID] ändern – sonst bleibt sie bei allen, die sie schon gesehen haben, zu.
 */
object WhatsNew {
    const val ID = "3.1"
    const val INTRO = "Das Wichtigste aus 3.1, 3.0 und den letzten Tagen"

    private val search = Feature(Icons.Rounded.Search, 210, "Suche komplett neu", "Treffer stehen in Reihen mit großen Postern. Alles erscheint ruhig und bleibt an seinem Platz.")
    private val requests = Feature(Icons.Rounded.AddCircle, 155, "Anfragen, die sofort da sind", "Jede Seite öffnet sich sofort. Dazu Empfehlungen für dich und der Weg jeder Anfrage bis zum fertigen Film.")
    private val resume = Feature(Icons.Rounded.PlayCircle, 20, "Weiter ansehen, wo du gerade bist", "Am Handy angefangen, kurz darauf am PC bereit, auch im Spotlight. Was dort zuerst kommt, bestimmst du.")
    private val admin = Feature(Icons.Rounded.Dns, 222, "Für Verwalter", "Benutzer, Bibliotheken, Aufgaben und Plugins direkt in der App. Titel, Texte und Bilder lassen sich bearbeiten.")

    val android = listOf(
        search, requests,
        Feature(Icons.Rounded.AccountCircle, 272, "Ein Profil, überall gleich", "Aussehen, Startseite, Sprache und Untertitel gehören jetzt zu deinem Profil und gelten auf allen Geräten."),
        Feature(Icons.Rounded.Computer, 235, "Jetzt auch für Linux", "Romeserver gibt es als eigene App für den PC, mit derselben Versionsnummer und deinen Einstellungen."),
        resume,
        Feature(Icons.Rounded.Widgets, 320, "Widget und Benachrichtigungen", "„Weiter ansehen“ direkt am Startbildschirm und eine Meldung, wenn etwas Angefragtes da ist."),
        admin,
    )
    val linux = listOf(
        Feature(Icons.Rounded.Computer, 235, "Für den PC gebaut", "Leiste links, scharfe Poster und Detailseiten, die das ganze Fenster füllen. Auch die Einstellungen sind neu und kompakter."),
        search, requests,
        Feature(Icons.Rounded.Fullscreen, 32, "Fenster und Vollbild", "Der Inhalt passt sich jeder Fenstergröße an. Du stellst ein, wie die App startet und ob Filme im Vollbild laufen. F11 wechselt jederzeit."),
        Feature(Icons.Rounded.AccountCircle, 272, "Ein Profil, überall gleich", "Aussehen, Startseite, Sprache und Untertitel gelten am PC und am Handy."),
        Feature(Icons.Rounded.Speed, 195, "Schneller und ruhiger", "Die App startet schneller, läuft direkt unter Wayland und scrollt flüssiger."),
        resume, admin,
    )

    private val fixesBoth = listOf(
        "Angefangene Folgen lassen sich auch als ungesehen markieren (gedrückt halten)",
        "Angefangene Filme zeigen ein Bild nahe deiner Stelle, wenn der Server Kapitelbilder hat",
        "Von der Filmseite zu Seerr springen Bild und Poster nicht mehr",
        "Die Empfehlungen bei den Anfragen wechseln nicht mehr, während du etwas anfragst",
        "Untertitel sind weicher statt grellweiß, die Helligkeit ist einstellbar",
        "Nach dem Herunterladen von Untertiteln bleibt die Tonspur gleich",
        "Bald da: Ladestand in Prozent, Fertiges verschwindet von selbst",
        "Fertig Geschautes heißt jetzt „Neu starten“",
        "Echte Logos bei Seerr, IMDb und TMDB, rundere Menüs",
    )
    val androidFixes = fixesBoth + listOf(
        "„Nicht erreichbar“ bleibt nicht mehr fälschlich stehen",
        "Spulen in heruntergeladenen Titeln funktioniert wieder",
    )
    val linuxFixes = listOf(
        "Im Player blendet sich die Bedienung aus, und das Schließen ist ruhiger",
        "Der Abstand zu den Staffeln ist immer gleich, und in den Bibliotheken passen mehr Poster in eine Reihe",
    ) + fixesBoth
}

/** Handy: Blatt von unten, eine Spalte; Rechner: Fenster in der Mitte, zwei Spalten. Der Knopf bleibt unten immer sichtbar. */
@Composable
fun WhatsNewContent(desktop: Boolean, onClose: () -> Unit) {
    val c = Rs.colors
    val wide = Rs.layout.wide
    val list = if (desktop) WhatsNew.linux else WhatsNew.android
    val fixes = if (desktop) WhatsNew.linuxFixes else WhatsNew.androidFixes
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val h = at.romeserver.nativ.platform.screenDp().height
    val side = if (wide) 34.dp else 22.dp
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose), contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter) {
        Column(
            Modifier.sheetBox(900.dp).fillMaxWidth().heightIn(max = h * (if (wide) 0.88f else 0.9f)).clip(sheetShape(26.dp)).background(c.surface)
                .clickable(remember { MutableInteractionSource() }, indication = null) {},
        ) {
            val scroll = rememberScrollState()
            Box(Modifier.weight(1f, fill = false)) {
            Column(Modifier.fillMaxWidth().wheel(scroll).verticalScroll(scroll).padding(start = side, end = side, top = if (wide) 32.dp else 28.dp, bottom = 22.dp)) {
                RsText("Neu in Romeserver ${WhatsNew.ID}", Rs.type.pageTitle.copy(fontSize = 26.sp, lineHeight = 32.sp), c.text)
                RsText(WhatsNew.INTRO, Rs.type.body.copy(fontSize = 15.sp, lineHeight = 21.sp), c.textDim, Modifier.padding(top = 4.dp), maxLines = 2)
                Spacer(Modifier.height(if (wide) 26.dp else 22.dp))
                if (wide) Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    list.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                            row.forEach { FeatureRow(it, Modifier.weight(1f)) }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else Column(verticalArrangement = Arrangement.spacedBy(20.dp)) { list.forEach { FeatureRow(it, Modifier.fillMaxWidth()) } }
                Column(Modifier.padding(top = 28.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.bg.copy(alpha = 0.5f)).padding(horizontal = 18.dp, vertical = 16.dp)) {
                    RsText("Kleinigkeiten und behobene Fehler", Rs.type.cardTitle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), c.text)
                    fixes.forEach { t ->
                        Row(Modifier.padding(top = 8.dp)) {
                            Box(Modifier.padding(top = 8.dp).size(4.dp).clip(CircleShape).background(c.textDim))
                            RsText(t, Rs.type.body.copy(fontSize = 14.5.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(start = 12.dp), maxLines = 4)
                        }
                    }
                }
            }
            // endet die Liste genau am Rand, sähe man sonst nicht, dass es darunter weitergeht
            val go = rememberCoroutineScope()
            androidx.compose.animation.AnimatedVisibility(
                scroll.canScrollForward && scroll.value < 40, Modifier.align(Alignment.BottomCenter),
                enter = androidx.compose.animation.fadeIn(tween(200)), exit = androidx.compose.animation.fadeOut(tween(200)),
            ) {
                Box(Modifier.fillMaxWidth().height(84.dp).background(Brush.verticalGradient(listOf(c.surface.copy(alpha = 0f), c.surface))), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.padding(bottom = 8.dp).size(36.dp).clip(CircleShape).background(c.button).clickable { go.launch { scroll.animateScrollTo(scroll.maxValue, tween(600)) } }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Weiter unten", tint = c.text, modifier = Modifier.size(24.dp))
                    }
                }
            }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            Box(Modifier.fillMaxWidth().padding(start = side, end = side, top = 14.dp, bottom = 16.dp + nav), contentAlignment = Alignment.CenterEnd) {
                RsButton("Los geht’s", if (wide) Modifier.widthIn(min = 200.dp) else Modifier.fillMaxWidth(), onClick = onClose)
            }
        }
    }
}

@Composable
private fun FeatureRow(f: Feature, modifier: Modifier) {
    val c = Rs.colors
    Row(modifier) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Palette.tile(f.hue)), contentAlignment = Alignment.Center) {
            Icon(f.icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(15.dp))
        Column(Modifier.weight(1f)) {
            RsText(f.title, Rs.type.cardTitle.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold), c.text, maxLines = 2)
            RsText(f.text, Rs.type.body.copy(fontSize = 14.5.sp, lineHeight = 20.sp), c.textDim, Modifier.padding(top = 3.dp), maxLines = 6)
        }
    }
}
