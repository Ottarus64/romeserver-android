package at.romeserver.desktop

import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Protokoll im Speicher (die letzten Zeilen) – für den Fehlerbericht; mit --debug zusätzlich auf die Konsole */
object DesktopLog {
    private const val MAX = 3000
    private val lines = ArrayDeque<String>(MAX)
    private val fmt = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    @Volatile var echo = false

    fun add(level: Char, msg: String, t: Throwable?) {
        val line = buildString {
            append(LocalTime.now().format(fmt)).append(' ').append(level.uppercaseChar()).append(' ').append(msg)
            if (t != null) append(" | ").append(t.javaClass.simpleName).append(": ").append(t.message)
        }
        synchronized(lines) {
            if (lines.size >= MAX) lines.removeFirst()
            lines.addLast(line)
        }
        if (echo) System.err.println(line)
    }

    fun dump(): String = synchronized(lines) { lines.joinToString("\n") }
}
