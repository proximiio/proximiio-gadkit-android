package io.proximi.gadkit.wristband

import io.proximi.gadkit.FieldLog
import io.proximi.sdk.blueiot.binding.BlueiotBindingEndReason
import io.proximi.sdk.blueiot.binding.BlueiotBindingState
import io.proximi.sdk.blueiot.binding.BlueiotWristbandBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Moves an ended wristband session of a host app to "no session", as iOS `EndedSessionRelease`
 * (1.88.0, Metis K-84, K-86). When the binding state becomes `Ended(reason)`, the library calls
 * `forgetLocalSession()` on the host app's binding, and the state becomes `Unbound`: the state of an
 * app without a wristband.
 *
 * Why: the relay closes a session with RETURNED when the visitor returns the wristband at the
 * reception (relay-api 0.36.0). In the UAT test of 2026-12-09 the Nagarro app did not react to an
 * ended session it had restored at launch: it kept the map and the guidance on the ended session for
 * 1 h 38 min (RETURNED 21:22:31 UTC, Android install bae55488), and it did not react to TIMEOUT
 * either (install 1bf763d5, 18:39:54). Nagarro does not change its app, and the operator chose
 * `Unbound` as the state the app reacts to.
 *
 * Every end reason gets it: an ended session is final, no position arrives after it, and only a new
 * scan starts a session. `Ended(reason)` still comes first in `stateChanges()`, so an app that reads
 * the reason gets it.
 *
 * It follows the binding the host app hands to [FieldLog.startUploading] and to [FieldLog.bind],
 * also while the field log is off. `ProximiMap` owns its binding and does not use it: its pairing
 * binds through the internal [FieldLog.logged].
 */
internal object EndedSessionRelease {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var followed: BlueiotWristbandBinding? = null
    private var job: Job? = null

    /** [FieldLog.forgetsEndedSession]. */
    @Volatile
    var isEnabled: Boolean = true

    /**
     * `true` from the release until the followed binding binds again. [TrackingMonitor] reads it:
     * after `forgetLocalSession()` the provider's connection is `UNKNOWN`, not `ENDED`.
     */
    @Volatile
    var isReleased: Boolean = false
        private set

    /** Follows [binding] until another binding is followed. A second call with the same binding keeps the running job. */
    @Synchronized
    fun follow(binding: BlueiotWristbandBinding) {
        if (followed === binding) return
        followed = binding
        isReleased = false
        job?.cancel()
        job = scope.launch {
            binding.stateChanges().collect { state ->
                when (val action = action(state, isEnabled)) {
                    is Action.Release -> {
                        isReleased = true
                        FieldLog.log("wristband: session forgotten after ended, ${action.reason.rawValue}")
                        binding.forgetLocalSession()
                    }
                    Action.Clear -> isReleased = false
                    null -> Unit
                }
            }
        }
    }

    sealed interface Action {
        /** Call `forgetLocalSession()`: the session ended with [reason]. */
        data class Release(val reason: BlueiotBindingEndReason) : Action

        /** A new session: the release is over. */
        data object Clear : Action
    }

    /** What a binding state asks for. `Unbound` asks for nothing: it follows the release. Pure; covered by tests. */
    fun action(state: BlueiotBindingState, isEnabled: Boolean): Action? = when (state) {
        is BlueiotBindingState.Ended -> if (isEnabled) Action.Release(state.reason) else null
        is BlueiotBindingState.Binding, is BlueiotBindingState.Active -> Action.Clear
        is BlueiotBindingState.Unbound -> null
    }
}
