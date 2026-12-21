package at.romeserver.nativ.platform

/** Abspielen vorbereiten (Android: Geräteprofil + Abspiel-Infos vorab; Linux: mpv braucht das nicht) */
interface Warmer {
    fun warm(id: String) {}
    fun forget(id: String) {}
}
