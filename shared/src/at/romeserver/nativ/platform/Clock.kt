package at.romeserver.nativ.platform

/** Laufzeit seit Start in ms, unabhängig von der Uhrzeit (Android: inkl. Tiefschlaf – elapsedRealtime) */
object Clock {
    @Volatile var source: () -> Long = { System.nanoTime() / 1_000_000 }
    fun elapsed(): Long = source()
}
