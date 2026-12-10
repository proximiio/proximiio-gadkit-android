package io.proximi.gadkit.wristband

import io.proximi.gadkit.wristband.EndedSessionRelease.Action
import io.proximi.sdk.blueiot.binding.BlueiotBindingEndReason
import io.proximi.sdk.blueiot.binding.BlueiotBindingLink
import io.proximi.sdk.blueiot.binding.BlueiotBindingSession
import io.proximi.sdk.blueiot.binding.BlueiotBindingSignal
import io.proximi.sdk.blueiot.binding.BlueiotBindingState
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Port of the iOS 1.88.0 tests of `EndedSessionRelease` (in WristbandPairingTests.swift, K-84). */
class EndedSessionReleaseTest {
    @Test
    fun everyEndReasonForgetsTheSession() {
        val reasons = listOf(
            BlueiotBindingEndReason.Returned,
            BlueiotBindingEndReason.Timeout,
            BlueiotBindingEndReason.LeftVenue,
            BlueiotBindingEndReason.UserEnded,
            BlueiotBindingEndReason.StaffRevoked,
            BlueiotBindingEndReason.Expired,
            BlueiotBindingEndReason.Superseded,
            BlueiotBindingEndReason.Replaced,
            BlueiotBindingEndReason.SessionLost,
            BlueiotBindingEndReason.Unknown("CLOSING"),
        )
        for (reason in reasons) {
            assertEquals(Action.Release(reason), EndedSessionRelease.action(BlueiotBindingState.Ended(reason), isEnabled = true), reason.rawValue)
            assertNull(EndedSessionRelease.action(BlueiotBindingState.Ended(reason), isEnabled = false), reason.rawValue)
        }
    }

    @Test
    fun aNewSessionEndsTheRelease() {
        val session = BlueiotBindingSession(bindingID = UUID.randomUUID(), endsAt = Long.MAX_VALUE, tokenExpiresAt = Long.MAX_VALUE)
        assertEquals(Action.Clear, EndedSessionRelease.action(BlueiotBindingState.Binding, isEnabled = true))
        assertEquals(
            Action.Clear,
            EndedSessionRelease.action(BlueiotBindingState.Active(session, BlueiotBindingLink.ONLINE, BlueiotBindingSignal.Ok), isEnabled = true),
        )
        assertNull(EndedSessionRelease.action(BlueiotBindingState.Unbound, isEnabled = true))
    }
}
