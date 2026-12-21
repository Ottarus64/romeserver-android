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
    @Test fun adminLaptop() = shot("a00b-verwaltung-laptop", w = 1366, h = 768) { withRail(settings = true) { adminScreens[0].second() } }

    private fun adminShot(i: Int) = adminScreens[i].let { (n, c) -> shot("a%02d-%s".format(i, n)) { withRail(settings = true) { c() } } }
}
