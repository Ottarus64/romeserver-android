package at.romeserver.nativ.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Eigene Suche (wie in der bisherigen App, Abschnitt 12c): Die Titel der Bibliothek liegen als kleines Verzeichnis im Gerät –
 * Treffer bei jedem Tastendruck sofort, mit Tippfehlern („Intersteller“), Originaltitel („Godfather“ → Der Pate), ohne
 * Akzente/Umlaute, Wörter in beliebiger Reihenfolge, römische Zahlen wie Ziffern, Jahr im Begriff („dune 1984“).
 * Dazu kurz nach dem Tippen der Server (Folgen, Personen, Neues) und Seerr (was es noch nicht gibt – mit +).
 * Hier nur die Rechnung (ohne Android) – damit sie sich im Test prüfen lässt.
 */

object SearchText {
    private val STOP = setOf("der", "die", "das", "des", "dem", "den", "ein", "eine", "und", "von", "the", "a", "an", "and", "of", "le", "la", "les", "el")
    private val ROM = mapOf("ii" to "2", "iii" to "3", "iv" to "4", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9")
    private val ROM_RE = Regex("\\b(ii|iii|iv|vi|vii|viii|ix)\\b")
    private val MARKS = Regex("[\\u0300-\\u036f]")
    private val APOS = Regex("['’`´]")
    private val OTHER = Regex("[^a-z0-9\\u3040-\\u30ff\\u3400-\\u9fff\\uac00-\\ud7af]+")
    private val YEAR = Regex("^(19|20)\\d\\d$")
    private val UML = Regex("[aou]e")
    private val UML_R = Regex("([aou])e")

    /** klein, ohne Akzente, ß → ss, Satzzeichen weg */
    fun norm(t: String?): String {
        var s = (t ?: "").lowercase().replace("ß", "ss").replace("æ", "ae").replace("œ", "oe").replace("ø", "o").replace("ł", "l")
        s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(MARKS, "")
        return s.replace(APOS, "").replace(OTHER, " ").trim()
    }

    /** „Rocky ii“ = „Rocky 2“ – nur die eindeutigen (nicht i, v, x) */
    fun roman(n: String): String = ROM_RE.replace(n) { ROM.getValue(it.value) }

    class Q(val n: String) {
        val t: List<String> = if (n.isEmpty()) emptyList() else n.split(' ')
        val c: String = n.replace(" ", "")
        var r: Q? = null
        var y: Int? = null
        var ny: Q? = null
        internal var u: Q? = null
    }

    fun query(raw: String): Q {
        val n = norm(raw)
        val q = Q(n)
        val r = roman(n)
        if (r != n) q.r = Q(r)
        // Jahr im Begriff („dune 1984“): passt das Jahr, gewinnt dieser Titel; der Rest des Begriffs zählt für den Titel
        if (q.t.size > 1) for (i in q.t.indices) if (YEAR.matches(q.t[i])) {
            q.y = q.t[i].toInt()
            q.ny = query((q.t.take(i) + q.t.drop(i + 1)).joinToString(" "))
            break
        }
        return q
    }

    /** vorbereiteter Titel (Name, Originaltitel, römische Zahl als Ziffer) */
    class E(name: String, orig: String?) {
        val n = norm(name)
        val t = n.split(' ')
        val c = n.replace(" ", "")
        val on: String?
        val ot: List<String>?
        val oc: String?
        val rn: String?
        val rt: List<String>?
        val rc: String?
        init {
            val o = orig?.let { norm(it) }.orEmpty()
            if (o.isNotEmpty() && o != n) { on = o; ot = o.split(' '); oc = o.replace(" ", "") } else { on = null; ot = null; oc = null }
            val r = roman(n)
            if (r != n) { rn = r; rt = r.split(' '); rc = r.replace(" ", "") } else { rn = null; rt = null; rc = null }
        }
    }

    /** Tippfehler-Abstand (vertauschte Buchstaben zählen einfach), bricht früh ab */
    fun osa(a: String, b: String, lim: Int): Int {
        val m = a.length; val n = b.length
        if (abs(m - n) > lim) return lim + 1
        var p2 = IntArray(n + 1)
        var p1 = IntArray(n + 1) { it }
        for (i in 1..m) {
            val cur = IntArray(n + 1)
            cur[0] = i
            var lo = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = min(min(p1[j] + 1, cur[j - 1] + 1), p1[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = min(v, p2[j - 2] + 1)
                cur[j] = v
                if (v < lo) lo = v
            }
            if (lo > lim) return lim + 1
            p2 = p1; p1 = cur
        }
        return p1[n]
    }

    /** ein Suchwort gegen die Wörter eines Titels: 3 = gleich, 2.5 = Anfang, 1 = Tippfehler (Wert, Stelle) */
    private fun tok(q: String, toks: List<String>, after: Int): Pair<Double, Int>? {
        var best = 0.0; var bi = -1
        val lim = if (q.length >= 8) 2 else 1
        for (j in toks.indices) {
            val t = toks[j]
            var k = 0.0
            if (t == q) k = 3.0
            else if (t.startsWith(q)) k = 2.5
            else if (best < 1 && q.length >= 4 && t.isNotEmpty() && (t[0] == q[0] || (t.length > 1 && t[1] == q[1])) && t.length >= q.length - lim) {
                var d = osa(q, t, lim)
                if (d > lim && t.length > q.length) d = osa(q, t.substring(0, q.length), lim)
                if (d <= lim) k = 1.0
            }
            // gleich gut: das Wort nach dem vorigen Treffer zählt („herr der ringe“: das zweite „der“)
            if (k > best || (k > 0 && k == best && bi <= after && j > after)) { best = k; bi = j; if (k == 3.0 && j > after) break }
        }
        return if (best > 0) best to bi else null
    }

    private fun score1(n: String, toks: List<String>, c: String, q: Q): Int {
        if (n.isEmpty() || q.n.isEmpty()) return 0
        if (n == q.n) return 1000
        if (n.startsWith(q.n)) return 900 - min(60, n.length - q.n.length)
        // mehrere Wörter, die genau so zusammenhängend im Titel stehen, zählen mehr als dieselben Wörter verstreut
        if (q.t.size > 1) {
            val hay = " $n "
            val rest = min(60, (n.length - q.n.length) shr 1)
            if (hay.contains(" ${q.n} ")) return 820 - rest
            if (hay.contains(" ${q.n}")) return 790 - rest
        }
        var sum = 0.0; var fz = 0; var last = -1; var order = true; var hit = 0; var need = false
        for (w in q.t) {
            val r = tok(w, toks, last)
            if (r == null) { if (w in STOP && q.t.size > 1) continue; need = true; break }
            if (r.first == 1.0) fz++
            if (r.second < last) order = false
            last = r.second; hit++; sum += r.first
        }
        if (!need && hit > 0) return 600 + (if (order) 60 else 0) + (sum / q.t.size * 20).roundToInt() - fz * 150 - min(40, (toks.size - hit) * 4)
        if (q.c.length >= 3 && c.contains(q.c)) return 450          // „spiderman“ ↔ „Spider-Man“
        if (q.n.length >= 3 && n.contains(q.n)) return 400
        return 0
    }

    fun score(e: E, q: Q): Int {
        var s = score1(e.n, e.t, e.c, q)
        if (e.on != null && s < 1000) s = max(s, score1(e.on, e.ot!!, e.oc!!, q) - 30)
        // „schoene“, „muenchen“ getippt: auch wie mit Umlaut (der hier zu o/u/a wird) vergleichen
        if (s < 900 && UML.containsMatchIn(q.n)) {
            val u = q.u ?: query(q.n.replace(UML_R, "$1")).also { q.u = it }
            if (u.n != q.n) s = max(s, score1(e.n, e.t, e.c, u) - 20)
        }
        if (s < 1000 && (q.r != null || e.rn != null)) s = max(s, score1(e.rn ?: e.n, e.rt ?: e.t, e.rc ?: e.c, q.r ?: q) - 5)
        return s
    }

    /** mit Jahr: „dune 1984“ findet „Dune“ von 1984 vor dem von 2021 */
    fun scoreY(e: E, q: Q, y: Int?): Int {
        var s = score(e, q)
        val ny = q.ny
        if (q.y != null && ny != null && ny.n.isNotEmpty()) { val s2 = score(e, ny); if (s2 > 0) s = max(s, s2 + if (y == q.y) 70 else -60) }
        return s
    }

    /** genau der gesuchte Titel? (auch Originaltitel, römische Zahl ↔ Ziffer; mit Jahr im Begriff nur, wenn das Jahr stimmt) */
    fun exact(e: E, q: Q, y: Int?): Boolean {
        fun eq(x: Q?): Boolean {
            if (x == null || x.n.isEmpty()) return false
            val r = x.r
            return e.n == x.n || e.on == x.n || e.rn == x.n || (r != null && (e.n == r.n || e.rn == r.n || e.on == r.n))
        }
        val ny = q.ny
        if (q.y != null && ny != null && ny.n.isNotEmpty() && y == q.y && eq(ny)) return true
        return eq(q)
    }

    /** Bekanntheit 0…1: Stimmen bei TMDB (10 000 ≈ sehr bekannt) und aktuelle Beliebtheit */
    fun fame(stimmen: Int, beliebt: Double): Double {
        val v = ln(1.0 + stimmen) / ln(10.0) / 4
        val p = ln(1.0 + beliebt) / ln(10.0) / 2.3
        return (min(1.0, v) * 0.72 + min(1.0, p) * 0.28).coerceIn(0.0, 1.0)
    }
}

// ---- Verzeichnis der Bibliothek (im Gerät) ----

/** ein Titel der Bibliothek: k = m (Film), s (Serie), c (Sammlung) */
@Immutable @Serializable
data class IxRow(
    val id: String, val k: String, val name: String, val orig: String = "", val y: Int = 0, val pt: String = "", val bt: String = "", val lt: String = "",
    val played: Boolean = false, val cont: Boolean = false, val end: Int = 0, val unplayed: Int = 0, val cr: Double = 0.0, val rt: Double = 0.0,
)

@Serializable data class SearchIndexFile(val v: Int = 3, val user: String = "", val t: Long = 0, val full: Long = 0, val rows: List<IxRow> = emptyList())

/** Folge vom Server */
@Immutable data class EpRow(val id: String, val name: String, val series: String, val s: Int?, val e: Int?, val img: String?, val overview: String?, val played: Boolean)
/** Person vom Server (nur mit Bild) */
@Immutable data class PeRow(val id: String, val name: String, val img: String?)
/** Antwort des Servers zu einem Begriff */
@Immutable data class ServerHits(val t: Long, val items: List<IxRow>, val overviews: Map<String, String>, val eps: List<EpRow>, val people: List<PeRow>)

// ---- Ergebnis ----

enum class HitKind { MOVIE, SERIES, COLLECTION, EPISODE, PERSON }

/** eine Zeile in den Treffern – entweder aus der Bibliothek (lib/ep/pe) oder von Seerr (seerr/sp) */
@Immutable
data class SearchHit(
    val key: String,
    val kind: HitKind,
    val lib: IxRow? = null,
    val ep: EpRow? = null,
    val pe: PeRow? = null,
    val seerr: SeerrItem? = null,
    val sp: SeerrPerson? = null,
)

@Immutable data class SearchSection(val k: String, val title: String, val one: String, val hits: List<SearchHit>, val total: Int)

@Immutable
data class SearchResult(
    val sections: List<SearchSection> = emptyList(),
    /** Filter-Chips (Abschnitte, die es gibt) – leer, wenn es nur einen gibt */
    val chips: List<Pair<String, String>> = emptyList(),
    /** nichts gefunden (erst, wenn Server und Seerr geantwortet haben) */
    val none: Boolean = false,
    /** Bibliothekstreffer, für die eine Beschreibung fehlt */
    val needOverview: List<String> = emptyList(),
    /** groß oben zeigen – nur, wenn der Treffer eindeutig ist (sonst null) */
    val topKey: String? = null,
)

object SearchEngine {
    val SEC = mapOf("m" to "Filme", "s" to "Serien", "c" to "Sammlungen", "e" to "Folgen", "p" to "Personen")
    val ONE = mapOf("m" to "Film", "s" to "Serie", "c" to "Sammlung", "e" to "Folge", "p" to "Person")

    /** Verzeichnis, vorbereitet (Titel normalisiert) – einmal je Stand des Verzeichnisses */
    class Prepared(val rows: List<IxRow>) {
        val e: List<SearchText.E> = rows.map { SearchText.E(it.name, it.orig.ifBlank { null }) }
    }

    private class H(
        val s: Int, val k: String, var lib: IxRow? = null, val e: SearchText.E? = null, val y: Int = 0,
        val ep: EpRow? = null, val pe: PeRow? = null, val rq: SeerrItem? = null, val sp: SeerrPerson? = null, val i: Int = 0, var x: Boolean = false,
    ) { var rk = 0.0; var o = 0.0; var t = 0; var fm = 0.0 }

    /**
     * Treffer zu einem Begriff.
     * server: Antwort zum Begriff (oder die des vorigen, verwandten Begriffs – stale), seerr: dasselbe für Seerr.
     * seerrOn: Seerr gibt es; seerrDone: Seerr hat zu genau diesem Begriff geantwortet (oder ist gescheitert).
     */
    fun run(
        raw: String, idx: Prepared?, server: ServerHits?, serverStale: Boolean, serverDone: Boolean,
        seerr: SeerrList?, seerrStale: Boolean, seerrOn: Boolean, seerrDone: Boolean, filter: String, lim0: Int = 4,
        overviews: Map<String, String> = emptyMap(),
    ): SearchResult {
        val q = SearchText.query(raw)
        if (q.n.isEmpty()) return SearchResult()
        val hits = linkedMapOf("m" to ArrayList<H>(), "s" to ArrayList(), "c" to ArrayList(), "e" to ArrayList(), "p" to ArrayList())
        val seen = HashMap<String, H>()
        // 1) Verzeichnis
        if (idx != null) idx.rows.forEachIndexed { i, r ->
            val e = idx.e[i]
            val s = SearchText.scoreY(e, q, r.y.takeIf { it > 0 })
            if (s > 0) { val h = H(s, r.k, lib = r, e = e, y = r.y); hits.getValue(r.k).add(h); seen[r.id] = h }
        }
        // 2) Server (frisch, oder das Ergebnis des vorigen Begriffs, gefiltert – solange der neue unterwegs ist)
        if (server != null) {
            server.items.forEach { r ->
                val k = r.k
                val h = seen[r.id]
                if (h != null) { h.lib = r; return@forEach }                        // frische Angaben (gesehen …), Platz bleibt
                val e = SearchText.E(r.name, r.orig.ifBlank { null })
                val s = SearchText.scoreY(e, q, r.y.takeIf { it > 0 })
                if (s <= 0 && (serverStale || idx != null)) return@forEach
                val nh = H(if (s > 0) s else 150, k, lib = r, e = e, y = r.y)
                seen[r.id] = nh
                hits.getValue(k).add(nh)
            }
            server.eps.forEach { ep ->
                val s = max(SearchText.score(SearchText.E(ep.name, null), q), SearchText.score(SearchText.E(ep.series, null), q) - 50)
                if (serverStale && s <= 0) return@forEach
                hits.getValue("e").add(H(if (s > 0) s else 120, "e", ep = ep))      // nur in der Beschreibung gefunden: ganz hinten
            }
            server.people.forEach { p ->
                if (p.img == null) return@forEach                                     // Personen ohne Bild: nie zeigen
                val s = SearchText.score(SearchText.E(p.name, null), q)
                if (serverStale && s <= 0) return@forEach
                hits.getValue("p").add(H(if (s > 0) s else 150, "p", pe = p))
            }
        }
        // 3) Seerr: was es noch nicht gibt – in denselben Listen wie die Bibliothek, erkennbar am +. Was es schon gibt (auch
        //    teilweise), steht dort bereits; Titel ohne Bild fallen weg. Gleicher Titel + Jahr wie ein Bibliothekstreffer = derselbe.
        val rl = if (seerrOn && q.n.length >= 2) seerr?.ergebnisse.orEmpty().let { l ->
            if (seerrStale) l.filter { SearchText.score(SearchText.E(it.titel, null), q) > 0 } else l
        } else emptyList()
        val libKey = HashSet<String>()
        listOf("m", "s").forEach { k -> hits.getValue(k).forEach { h -> h.lib?.let { libKey += SearchText.norm(it.name) + "|" + (it.y.takeIf { y -> y > 0 } ?: h.y) } } }
        rl.forEachIndexed { i, x ->
            if (x.poster == null || x.jf != null || x.status == "verfuegbar" || x.status == "teilweise") return@forEachIndexed
            if (SearchText.norm(x.titel) + "|" + (x.jahr?.toIntOrNull() ?: "") in libKey) return@forEachIndexed
            val ex = SearchText.E(x.titel, x.original)
            val y = x.jahr?.take(4)?.toIntOrNull()
            val s = SearchText.scoreY(ex, q, y)
            if (s > 0) hits.getValue(if (x.art == "serie") "s" else "m").add(H(s, if (x.art == "serie") "s" else "m", e = ex, y = y ?: 0, rq = x, i = i, x = SearchText.exact(ex, q, y)))
        }
        // Personen, die Seerr kennt, die Bibliothek aber nicht → deren Seite mit allen Filmen und Serien
        if (seerrOn && q.n.length >= 2) {
            val have = hits.getValue("p").mapNotNull { it.pe?.name?.let(SearchText::norm) }.toHashSet()
            seerr?.personen.orEmpty().forEach { p ->
                val sc = SearchText.score(SearchText.E(p.name, null), q)
                val nn = SearchText.norm(p.name)
                if (sc <= 0 || p.bild == null || nn in have) return@forEach
                have += nn
                hits.getValue("p").add(H(sc - 1, "p", sp = p))
            }
        }
        // Treffer, die nicht im Titel/Namen passen (nur Beschreibung u. ä.), erst zeigen, wenn auch Seerr geantwortet hat
        if (seerrOn && q.n.length >= 2 && !seerrDone) hits.values.forEach { l -> l.removeAll { it.s <= 150 } }
        // 4) Rang – Filme/Serien in Stufen: 3 = genau der gesuchte Titel, 2 = der Titel passt, 1 = nur ungefähr. Die Bibliothek
        //    geht innerhalb derselben Stufe immer vor; eine Anfrage steht nur darüber, wenn sie genau der gesuchte Titel ist.
        val best = HashMap<String, Double>()
        for ((k, l) in hits) {
            val tiered = k == "m" || k == "s"
            l.forEach { h ->
                val rq = h.rq
                if (rq != null) {
                    val fm = SearchText.fame(rq.stimmen, rq.beliebt)
                    h.fm = fm
                    h.rk = h.s + fm * 60; h.o = h.s + fm * 200 - h.i * 0.5
                    if (fm < 0.35) h.x = false                                     // kaum bekannter Namensvetter: nicht vor die Bibliothek
                } else {
                    val cr = h.lib?.cr ?: 0.0
                    h.rk = h.s + (if (k == "m" || k == "s" || k == "c") 60 + min(20.0, cr * 2) else 0.0); h.o = h.rk
                }
                if (tiered) h.t = if (if (rq != null) h.x else h.e != null && SearchText.exact(h.e, q, h.y.takeIf { it > 0 })) 3 else if (h.s >= 440) 2 else 1
            }
            l.sortWith { a, b ->
                if (tiered && (a.t != b.t || (a.rq == null) != (b.rq == null))) {
                    val d = b.t - a.t
                    if (d != 0) return@sortWith d
                    return@sortWith (if (a.rq != null) 1 else 0) - (if (b.rq != null) 1 else 0)
                }
                val d = b.o.compareTo(a.o)
                if (d != 0) return@sortWith d
                val ln = if (a.e != null && b.e != null) a.e.n.length - b.e.n.length else 0
                if (ln != 0) ln else a.y - b.y
            }
            val top = l.firstOrNull()
            best[k] = when {
                top == null -> 0.0
                tiered -> top.rk - (if (top.rq != null && top.t < 3) 150 else 0)
                else -> l.maxOf { it.rk }
            }
        }
        // 5) Abschnitte nach ihrem besten Treffer. Personen zählen etwas weniger, wer den Namen richtig tippt, bekommt sie zuerst;
        //    Folgen, die nur über die Beschreibung gefunden wurden, ganz hinten. Sammlungen nie vor den Serien.
        val bp = best["p"] ?: 0.0
        val xr = mapOf("m" to (best["m"] ?: 0.0), "s" to (best["s"] ?: 0.0), "c" to (best["c"] ?: 0.0) * 0.97, "e" to (best["e"] ?: 0.0) * 0.8, "p" to if (bp >= 600) bp * 0.95 else bp * 0.7)
        val base = listOf("m", "s", "c", "p", "e")
        val order = base.filter { hits.getValue(it).isNotEmpty() }.sortedWith { a, b ->
            val d = xr.getValue(b).compareTo(xr.getValue(a))
            if (d != 0) d else base.indexOf(a) - base.indexOf(b)
        }.toMutableList()
        val ic = order.indexOf("c"); val iS = order.indexOf("s")
        if (ic >= 0 && iS > ic) { order.removeAt(ic); order.add(order.indexOf("s") + 1, "c") }
        val f = if (filter != "all" && filter !in order) "all" else filter
        val chips = if (order.size > 1) listOf("all" to "Alle") + order.map { it to SEC.getValue(it) } else emptyList()
        val lim = if (f == "all") lim0 else 60
        // nicht zu viele Anfragen auf einmal: unter den ersten Plätzen höchstens die Hälfte, solange die Bibliothek Passendes hat
        fun cap(l: List<H>): List<H> {
            if (f != "all") return l
            val out = ArrayList<H>(); var wait = ArrayList<H>(); var rq = 0
            var strong = l.count { it.rq == null && it.t >= 2 }
            val mx = lim / 2
            for (h in l) {
                if (wait.isNotEmpty() && out.size >= lim) { out += wait; wait = ArrayList() }
                if (h.rq == null) {
                    out += h
                    if (h.t >= 2) strong--
                    if (strong <= 0 && wait.isNotEmpty()) { out += wait; wait = ArrayList() }
                    continue
                }
                if (wait.isNotEmpty() || (strong > 0 && rq >= mx && out.size < lim)) { wait += h; continue }
                out += h; rq++
            }
            return out + wait
        }
        val need = ArrayList<String>()
        val sections = order.filter { f == "all" || f == it }.map { k ->
            val l = if (k == "m" || k == "s") cap(hits.getValue(k)) else hits.getValue(k)
            val shown = l.take(lim)
            shown.forEach { h -> h.lib?.let { if (k != "e" && it.id !in overviews && server?.overviews?.containsKey(it.id) != true) need += it.id } }
            SearchSection(k, SEC.getValue(k), ONE.getValue(k), shown.map { it.toHit() }, l.size)
        }
        val any = order.isNotEmpty()
        val done = (serverDone || (q.n.length < 2 && idx != null)) && (!seerrOn || q.n.length < 2 || seerrDone)
        // 6) Top-Treffer nur, wenn er eindeutig ist: genau der gesuchte Titel, und nur einer passt so genau (bei „Dune“ gibt es
        //    zwei – dann keiner). Vor allem aus der Bibliothek; eine Anfrage nur, wenn die Bibliothek gar nichts Passendes hat
        //    und der Titel bekannt ist.
        val topKey = if (f != "all" || q.n.length < 3) null else run {
            val k = order.firstOrNull()?.takeIf { it == "m" || it == "s" } ?: return@run null
            val h = hits.getValue(k).firstOrNull()?.takeIf { it.t == 3 } ?: return@run null
            val ms = hits.getValue("m") + hits.getValue("s")
            if (ms.count { it.t == 3 } != 1) return@run null
            if (h.rq != null && (ms.any { it.rq == null } || h.fm < 0.6)) return@run null
            h.toHit().key
        }
        return SearchResult(sections, chips, none = !any && done, needOverview = need, topKey = topKey)
    }

    private fun H.toHit(): SearchHit = when {
        rq != null -> SearchHit("q:" + rq.art + rq.tmdb, if (rq.art == "serie") HitKind.SERIES else HitKind.MOVIE, seerr = rq)
        sp != null -> SearchHit("sp:" + sp.id, HitKind.PERSON, sp = sp)
        pe != null -> SearchHit("p:" + pe.id, HitKind.PERSON, pe = pe)
        ep != null -> SearchHit("e:" + ep.id, HitKind.EPISODE, ep = ep)
        else -> SearchHit("l:" + lib!!.id, when (lib!!.k) { "s" -> HitKind.SERIES; "c" -> HitKind.COLLECTION; else -> HitKind.MOVIE }, lib = lib)
    }
}
