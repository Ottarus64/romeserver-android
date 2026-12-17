package at.romeserver.nativ.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/** ein Punkt des Server-Checks: passt es, und wenn nicht, was bringt die Änderung */
@Immutable
data class ServerHint(val key: String, val ok: Boolean, val title: String, val text: String, val fixable: Boolean = true)

/**
 * Prüft die Transkodier-Einstellungen des Servers auf das, was Umwandeln langsam und den Prozessor heiß macht.
 * Grund: Mit Intel Quick Sync sollte die Grafikeinheit fast alles machen – ist ein Haken aus, rechnet der Prozessor
 * (z. B. 10-Bit-HEVC ohne Hardware-Entschlüsselung oder Tone-Mapping ohne VPP).
 */
object ServerCheck {
    private const val HW = "HardwareAccelerationType"

    fun hints(o: JSONObject): List<ServerHint> {
        val hw = o.optString(HW, "none").lowercase()
        val dec = o.optJSONArray("HardwareDecodingCodecs").toList()
        val intel = hw == "qsv" || hw == "vaapi"
        val out = mutableListOf<ServerHint>()
        out += ServerHint(
            "hw", hw != "none" && hw.isNotEmpty(), if (hw == "none" || hw.isEmpty()) "Hardware-Beschleunigung aus" else "Hardware-Beschleunigung: ${hw.uppercase()}",
            "Ohne sie rechnet der Prozessor alles selbst. Für Intel im Dashboard → Wiedergabe → Transkodierung „Intel QuickSync (QSV)“ wählen.",
            fixable = false,
        )
        if (hw == "none" || hw.isEmpty()) return out
        out += ServerHint("enc", o.optBoolean("EnableHardwareEncoding", false), "Hardware-Kodierung",
            "Das Kodieren ist der teuerste Teil – ohne diesen Haken macht es der Prozessor.")
        out += ServerHint("dec", "h264" in dec && "hevc" in dec, "Hardware-Entschlüsselung H.264 und HEVC",
            "Sonst entpackt der Prozessor die Quelle, bevor die Grafikeinheit kodiert.")
        out += ServerHint("dec10", o.optBoolean("EnableDecodingColorDepth10Hevc", false), "HEVC 10 Bit in Hardware",
            "Fast alle 4K- und HDR-Filme sind 10-Bit-HEVC – ohne den Haken landet genau das beim Prozessor.")
        if (o.optBoolean("EnableTonemapping", false) || o.optBoolean("EnableVppTonemapping", false)) {
            if (intel) out += ServerHint("vpp", o.optBoolean("EnableVppTonemapping", false), "Tone-Mapping über Intel VPP",
                "HDR → SDR in der Grafikeinheit statt über OpenCL/Prozessor – deutlich schneller.")
        } else {
            out += ServerHint("tone", false, "Tone-Mapping aus",
                "HDR-Filme werden beim Umwandeln dann blass. Mit dem Haken (bei Intel über VPP) bleiben die Farben richtig.")
        }
        out += ServerHint("hevc", o.optBoolean("AllowHevcEncoding", false), "HEVC-Kodierung erlaubt",
            "HEVC braucht für dasselbe Bild etwa ein Drittel weniger Platz als H.264 – Downloads werden kleiner.")
        val preset = o.optString("EncoderPreset", "").lowercase()
        out += ServerHint("preset", preset.isEmpty() || preset == "auto" || preset in setOf("veryfast", "faster", "fast", "superfast", "ultrafast"),
            "Kodier-Voreinstellung${if (preset.isNotEmpty()) ": $preset" else ""}",
            "„medium“ oder langsamer kostet viel Zeit für kaum besseres Bild. „veryfast“ ist für Downloads ideal.")
        return out
    }

    /** setzt die empfohlenen Werte für alle nicht passenden, behebbaren Punkte – der Rest der Einstellungen bleibt unberührt */
    fun fix(o: JSONObject): JSONObject {
        val n = JSONObject(o.toString())
        val todo = hints(o).filter { !it.ok && it.fixable }.map { it.key }.toSet()
        if ("enc" in todo) n.put("EnableHardwareEncoding", true)
        if ("dec" in todo) {
            val l = n.optJSONArray("HardwareDecodingCodecs").toList().toMutableList()
            for (k in listOf("h264", "hevc")) if (k !in l) l += k
            n.put("HardwareDecodingCodecs", JSONArray(l))
        }
        if ("dec10" in todo) n.put("EnableDecodingColorDepth10Hevc", true)
        if ("vpp" in todo || "tone" in todo) {
            n.put("EnableTonemapping", true)
            if (n.optString(HW).lowercase() in setOf("qsv", "vaapi")) n.put("EnableVppTonemapping", true)
        }
        if ("hevc" in todo) n.put("AllowHevcEncoding", true)
        if ("preset" in todo) n.put("EncoderPreset", "veryfast")
        return n
    }

    private fun JSONArray?.toList(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it).lowercase() }
}
