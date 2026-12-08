package io.proximi.gadkit.visit

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `ProximiMap.endJourneyNotification` (Metis T-2045). The notification itself needs Android. */
class VisitNotificationTest {
    /**
     * A journey whose notification the app ended posts no more updates, also while its screen
     * stays open in the background. The next journey opened posts again.
     */
    @Test
    fun anEndedVisitPostsNoMoreUpdates() {
        val open = VisitNotification.nextVisit()
        assertFalse(VisitNotification.isEnded(open))
        VisitNotification.endVisitsSoFar()
        assertTrue(VisitNotification.isEnded(open))
        val next = VisitNotification.nextVisit()
        assertFalse(VisitNotification.isEnded(next))
    }
}
