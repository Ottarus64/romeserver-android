package at.romeserver.nativ.data

/** Genres auf Deutsch (Jellyfin liefert je nach Metadaten Englisch) – wie in der bisherigen App */
val GENRE_DE: Map<String, String> = mapOf(
    "action" to "Action", "adventure" to "Abenteuer", "action & adventure" to "Action & Abenteuer", "animation" to "Animation", "anime" to "Anime",
    "comedy" to "Komödie", "crime" to "Krimi", "documentary" to "Dokumentation", "dokumentarfilm" to "Dokumentation", "drama" to "Drama",
    "family" to "Familie", "fantasy" to "Fantasy", "history" to "Historie", "horror" to "Horror", "music" to "Musik", "musical" to "Musical",
    "mystery" to "Mystery", "romance" to "Liebesfilm", "science fiction" to "Science-Fiction", "sci-fi" to "Science-Fiction",
    "sci-fi & fantasy" to "Sci-Fi & Fantasy", "thriller" to "Thriller", "war" to "Kriegsfilm", "war & politics" to "Krieg & Politik",
    "western" to "Western", "children" to "Kinder", "kids" to "Kinder", "suspense" to "Spannung", "reality" to "Reality", "talk" to "Talkshow",
    "news" to "Nachrichten", "sport" to "Sport", "mini-series" to "Miniserie", "tv movie" to "TV-Film", "biography" to "Biografie",
    "short" to "Kurzfilm", "game show" to "Spielshow", "food" to "Kochen", "travel" to "Reisen",
)

/** deutscher Name eines Genres („Comedy“ und „Komödie“ sind dasselbe) */
fun genreDe(name: String): String = name.trim().let { GENRE_DE[it.lowercase()] ?: it }

/** Kachel „Stöbern“: Genre und ein Titel daraus, dessen Bild sie trägt (Nummer + Bildkennung, keine Adresse – die wechselt mit dem Netz) */
data class GenreTile(val id: String, val name: String, val artId: String = "", val artTag: String = "")

/** je Genre eine ruhige Farbe (passend zum dunklen Grund), sonst reihum aus der Liste */
private val GENRE_COL: Map<String, Long> = mapOf(
    "action" to 0xFFB4523A, "abenteuer" to 0xFF3F7FA0, "action & abenteuer" to 0xFFB4523A, "action & adventure" to 0xFFB4523A, "animation" to 0xFF3E8C5A,
    "anime" to 0xFFA4508A, "komödie" to 0xFFC18F2E, "krimi" to 0xFF3C5A78, "dokumentation" to 0xFF7D6A52, "dokumentarfilm" to 0xFF7D6A52,
    "drama" to 0xFF7B4D8E, "familie" to 0xFFC2733F, "fantasy" to 0xFF6857A8, "historie" to 0xFF8C6B3E, "horror" to 0xFF8E3441, "musik" to 0xFFB0557A,
    "musical" to 0xFFB0557A, "mystery" to 0xFF4E5C8E, "liebesfilm" to 0xFFB0566C, "science-fiction" to 0xFF2D7C7A, "science fiction" to 0xFF2D7C7A,
    "sci-fi & fantasy" to 0xFF2D7C7A, "thriller" to 0xFF59609A, "kriegsfilm" to 0xFF66704A, "krieg & politik" to 0xFF66704A, "western" to 0xFFA26A36,
    "kinder" to 0xFF3E9A8A, "spannung" to 0xFF59609A,
)
private val GENRE_PAL = listOf(0xFFB4523A, 0xFF3F7FA0, 0xFF7B4D8E, 0xFF2D7C7A, 0xFFC18F2E, 0xFF3C5A78, 0xFF3E8C5A, 0xFF8E3441, 0xFF6857A8, 0xFFC2733F)

/** Farben für eine Reihe von Genre-Kacheln: keine Farbe doppelt, solange die Liste reicht */
fun genreColors(names: List<String>): List<Long> {
    val used = HashSet<Long>()
    return names.mapIndexed { n, name ->
        var c = GENRE_COL[name.lowercase()]
        if (c == null || c in used) {
            for (k in GENRE_PAL.indices) { c = GENRE_PAL[(n + k) % GENRE_PAL.size]; if (c !in used) break }
        }
        used += c!!
        c
    }
}

/** TMDB-Genres (Nummer → Name) – damit Seerr-Karten ohne Abruf ihre Genres zeigen können */
val TMDB_GENRES: Map<Int, String> = mapOf(
    28 to "Action", 12 to "Abenteuer", 16 to "Animation", 35 to "Komödie", 80 to "Krimi", 99 to "Dokumentarfilm", 18 to "Drama", 10751 to "Familie",
    14 to "Fantasy", 36 to "Historie", 27 to "Horror", 10402 to "Musik", 9648 to "Mystery", 10749 to "Liebesfilm", 878 to "Science-Fiction",
    53 to "Thriller", 10752 to "Kriegsfilm", 37 to "Western", 10759 to "Action & Adventure", 10762 to "Kinder", 10764 to "Reality",
    10765 to "Sci-Fi & Fantasy", 10768 to "Krieg & Politik", 10770 to "TV-Film", 10763 to "Nachrichten", 10766 to "Soap", 10767 to "Talkshow",
)
