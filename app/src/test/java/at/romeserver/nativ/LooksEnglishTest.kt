package at.romeserver.nativ

import at.romeserver.nativ.feature.requests.looksEnglish
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TMDB-Text ohne deutsche Fassung erkennen – die Empfehlung der Woche zeigt dann keinen englischen Absatz */
class LooksEnglishTest {
    @Test fun english() = assertTrue(looksEnglish("Sitcom following a successful African-American couple, George and Louise Jefferson as they move on up from working-class Queens to a ritzy Manhattan apartment."))
    @Test fun german() = assertFalse(looksEnglish("Die unglücklichste Frau der Welt soll die Welt vor dem Glück retten. Eine Serie vom Schöpfer von „Breaking Bad“ – leise, seltsam und sehr komisch."))
    @Test fun germanWithEnglishNames() = assertFalse(looksEnglish("Sheldon Cooper ist neun Jahre alt und geht in Texas auf die High School – mit seiner Familie, die ihn nicht immer versteht."))
    @Test fun short() = assertFalse(looksEnglish("The End"))
}
