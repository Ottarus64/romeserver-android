package at.romeserver.nativ.data

/** Auswahl fürs Spotlight: sechs Plätze, verteilt nach der eingestellten Reihenfolge der Quellen (oben = Vorrang) */
object Spots {
    const val MAX = 6
    private val SHARES = listOf(listOf(6), listOf(4, 2), listOf(3, 2, 1), listOf(2, 2, 1, 1))

    fun share(from: List<String>, key: String): Int = from.indexOf(key).let { i -> if (i < 0) 0 else SHARES[from.size.coerceIn(1, SHARES.size) - 1].getOrElse(i) { 1 } }

    /**
     * Jede Quelle bekommt ihren Anteil; bleibt etwas frei, füllt die wichtigste Quelle auf. „Weiter ansehen“ behält die Reihenfolge
     * der Startseite, sonst kommt zuerst, was länger nicht zu sehen war ([rested]), dann, was ein Logo hat.
     */
    fun pick(from: List<String>, pools: Map<String, List<SpotItem>>, rested: (String) -> Boolean): List<SpotItem> {
        // Angefangenes zählt immer als „Weiter ansehen“, auch wenn es zugleich neu oder gemerkt ist
        val begun = pools["resume"].orEmpty().map { it.id }.toSet()
        val out = LinkedHashMap<String, SpotItem>()
        fun take(k: String, n: Int) {
            if (n <= 0) return
            val l = pools[k].orEmpty().filter { it.id !in out && it.backdropUrl != null && (k == "resume" || it.id !in begun) }
            (if (k == "resume") l else l.sortedByDescending { (if (rested(it.id)) 2 else 0) + (if (it.logoUrl != null) 1 else 0) }).take(n).forEach { out[it.id] = it }
        }
        from.forEach { take(it, minOf(share(from, it), MAX - out.size)) }
        from.forEach { take(it, MAX - out.size) }
        return out.values.sortedBy { from.indexOf(it.from) }
    }

    /** neuer Stand von „Weiter ansehen“ im gezeigten Spotlight: nur diese Plätze ändern sich, alles andere bleibt stehen */
    fun weave(shown: List<SpotItem>, resume: List<SpotItem>, from: List<String>): List<SpotItem> {
        if ("resume" !in from) return shown
        val new = resume.filter { it.backdropUrl != null }.take(maxOf(share(from, "resume"), shown.count { it.from == "resume" }))
        fun rank(x: SpotItem) = from.indexOf(x.from).let { if (it < 0) from.size else it }
        val rest = shown.filter { x -> x.from != "resume" && new.none { it.id == x.id } }.sortedBy(::rank).take(MAX - new.size)
        return (new + rest).sortedBy(::rank).ifEmpty { shown }
    }
}
