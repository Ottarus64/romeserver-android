package at.romeserver.nativ

import org.junit.Test

/** Verwaltungsseiten in 16:9 (mit Leiste links, wie in der App) */
class LinuxAdmin : DesktopShots() {
    @Test fun admin() = adminShot(0)
    @Test fun adminBottom() = adminShot(1)
    @Test fun adminUsers() = adminShot(2)
    @Test fun adminUserNew() = adminShot(3)
    @Test fun adminUser() = adminShot(4)
    @Test fun adminLibs() = adminShot(5)
    @Test fun adminLibFolder() = adminShot(6)
    @Test fun adminLibNew() = adminShot(7)
    @Test fun adminTasks() = adminShot(8)
    @Test fun adminLogs() = adminShot(9)
    @Test fun adminLogFiles() = adminShot(10)
    @Test fun adminLogFile() = adminShot(11)
    @Test fun adminDevices() = adminShot(12)
    @Test fun adminIdentify() = adminShot(13)
    @Test fun adminIntros() = adminShot(14)
    @Test fun adminIntrosRule() = adminShot(15)
    @Test fun adminIntrosNoDir() = adminShot(16)
    @Test fun adminPlugins() = adminShot(17)
    @Test fun adminPluginsCat() = adminShot(18)
    @Test fun adminServer() = adminShot(19)
    @Test fun adminBackups() = adminShot(20)
    @Test fun metaFilm() = adminShot(21)
    @Test fun metaFolge() = adminShot(22)
    @Test fun metaBild() = adminShot(23)
    @Test fun metaPoster() = adminShot(24)
    @Test fun metaSerie() = adminShot(25)
    @Test fun metaPhones() = phoneShots(listOf(21, 22, 23, 24, 25))
    /** Handyformat der neuen Seiten */
    @Test fun phones() = phoneShots(listOf(0, 14, 15, 16, 17, 18, 19, 20, 8))
    private fun phoneShots(l: List<Int>) = l.forEach { i ->
        shot("b%02d-%s".format(i, adminScreens[i].first), w = 900, h = 2004, scale = 2f) { androidx.compose.runtime.CompositionLocalProvider(at.romeserver.nativ.design.LocalLayout provides at.romeserver.nativ.design.RsLayout.Phone) { adminScreens[i].second() } }
    }
    @Test fun adminLaptop() = shot("a00b-verwaltung-laptop", w = 1366, h = 768) { withRail(settings = true) { adminScreens[0].second() } }

    private fun adminShot(i: Int) = adminScreens[i].let { (n, c) -> shot("a%02d-%s".format(i, n)) { withRail(settings = true) { c() } } }
}
