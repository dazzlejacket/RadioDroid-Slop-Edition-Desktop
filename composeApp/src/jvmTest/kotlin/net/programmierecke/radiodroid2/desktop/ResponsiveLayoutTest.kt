package net.programmierecke.radiodroid2.desktop

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ResponsiveLayoutTest {
    @Test
    fun narrowWindowsUseIconOnlyNavigation() {
        assertTrue(useCompactNavigation(680f))
        assertFalse(useCompactNavigation(900f))
        assertFalse(useCompactNavigation(760f))
    }
}
