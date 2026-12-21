package uz.pos.admin.util

import org.junit.Assert.assertEquals
import org.junit.Test

class UnlockCodeTest {
    /** Desktop LicenseRulesTests.Phone_code_matches_admin_app_vector bilan bir xil. */
    @Test
    fun matchesDesktopVector() {
        assertEquals("77278095", UnlockCode.compute("a1b2c3d4e5f60718", 20808, 7))
    }

    @Test
    fun endOfDayIsTashkentMidnight() {
        // 1800000000000 = 2027-01-15 13:00 +05:00
        assertEquals("15.01.2027", UnlockCode.formatDate(UnlockCode.endOfTashkentDay(UnlockCode.dayIndex(1800000000000L))))
    }
}
