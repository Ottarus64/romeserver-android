package at.romeserver.nativ.data

/*
 * Schreibweisen, die überall gleich sein sollen: Dauer („2 h 17 min“) und Folge („S2:E3“). Früher stand je nach Seite
 * „2h 54m“, „49 Min.“ oder „1 Std 56 Min“ da.
 */

/** „49 min“, „2 h“, „2 h 17 min“ */
fun dauer(min: Int): String = when {
    min < 60 -> "$min min"
    min % 60 == 0 -> "${min / 60} h"
    else -> "${min / 60} h ${min % 60} min"
}

private val CODE = Regex("""\bS0*(\d+)\s*E0*(\d+)\b""", RegexOption.IGNORE_CASE)

/** Folgen aus Sonarr/SABnzbd („S02E03“) so schreiben wie im Rest der App („S2:E3“) */
fun folgenCode(t: String): String = CODE.replace(t) { "S${it.groupValues[1]}:E${it.groupValues[2]}" }
