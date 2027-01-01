// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.dive

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DiveEvent(
    val id: Long,
    val type: String,
    val text: String,
    val timestampMs: Long,
    val framePath: String? = null,
)

/**
 * Shared live state for kzldive (continuous screen frames + microphone transcript events).
 * The foreground service writes frames/events; the loopback bridge long-polls them for the
 * kzldive MCP tools. Kept free of Android framework types so it can be unit tested on the JVM.
 */
object KzlDiveState {
    private val lock = Any()
    private val events = ArrayDeque<DiveEvent>()
    private var nextEventId = 1L
    private const val MAX_EVENTS = 60

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /** Short, non-reasoning work summary shown in the kzldive floating bubble. */
    private val _workSummary = MutableStateFlow("")
    val workSummary: StateFlow<String> = _workSummary.asStateFlow()

    /** Current task goal (voice command or phone-use request) shown in the floating bubble. */
    private val _workGoal = MutableStateFlow("")
    val workGoal: StateFlow<String> = _workGoal.asStateFlow()

    private val _workActive = MutableStateFlow(false)
    val workActive: StateFlow<Boolean> = _workActive.asStateFlow()

    /** True while the overlay bubble should be visible even when kzldive itself is not running
     *  (e.g. a kzlphoneuse phone-control turn or its completion/problem reminder). */
    private val _overlayRequested = MutableStateFlow(false)
    val overlayRequested: StateFlow<Boolean> = _overlayRequested.asStateFlow()

    /** Cumulative tokens consumed by the current conversation, shown in the work bubble. */
    private val _workTokens = MutableStateFlow<Long?>(null)
    val workTokens: StateFlow<Long?> = _workTokens.asStateFlow()

    @Volatile
    private var emergencyStopping = false

    /** Set by the ViewModel so the overlay's emergency-stop button can interrupt the active turn. */
    @Volatile
    var onEmergencyStop: (() -> Unit)? = null

    private var workSeq: Long = 0L

    fun setWorkTokens(tokens: Long?) {
        _workTokens.value = tokens?.takeIf { it > 0L }
    }

    fun markEmergencyStopping() {
        emergencyStopping = true
    }

    fun consumeEmergencyStopping(): Boolean {
        val value = emergencyStopping
        emergencyStopping = false
        return value
    }

    fun clearEmergencyStopping() {
        emergencyStopping = false
    }

    /** Called by the overlay stop button; returns false when no host is attached. */
    fun requestEmergencyStop(): Boolean {
        val callback = onEmergencyStop ?: return false
        callback()
        return true
    }

    fun setWork(summary: String, active: Boolean): Long = synchronized(lock) {
        workSeq += 1
        _workSummary.value = summary
        _workActive.value = active
        workSeq
    }

    fun setWorkGoal(goal: String?) {
        _workGoal.value = goal.orEmpty().trim().take(80)
    }

    fun setOverlayRequested(value: Boolean) {
        _overlayRequested.value = value
    }

    fun clearWorkIfSeq(seq: Long) {
        synchronized(lock) {
            if (workSeq == seq) {
                _workSummary.value = ""
                _workGoal.value = ""
                _workActive.value = false
                _overlayRequested.value = false
            }
        }
    }

    fun resetWork() {
        synchronized(lock) {
            workSeq += 1
            _workSummary.value = ""
            _workGoal.value = ""
            _workActive.value = false
            _overlayRequested.value = false
        }
    }

    @Volatile
    var latestFramePath: String? = null
        private set

    @Volatile
    var latestFrameSeq: Long = 0L
        private set

    @Volatile
    var latestFrameAt: Long = 0L
        private set

    @Volatile
    var audioActive: Boolean = false
        internal set

    /** Set from Compose (MainActivity) while the app can show the system screen-capture dialog. */
    @Volatile
    var onConsentNeeded: (() -> Unit)? = null

    fun setActive(value: Boolean) {
        _active.value = value
    }

    fun setError(message: String?) {
        _lastError.value = message
    }

    fun clearError() {
        _lastError.value = null
    }

    fun resetSession() {
        synchronized(lock) {
            events.clear()
            nextEventId = 1L
        }
        latestFramePath = null
        latestFrameSeq = 0L
        latestFrameAt = 0L
        audioActive = false
        _lastError.value = null
        resetWork()
    }

    fun addEvent(type: String, text: String, framePath: String? = latestFramePath): DiveEvent {
        synchronized(lock) {
            val event = DiveEvent(
                id = nextEventId++,
                type = type,
                text = text,
                timestampMs = System.currentTimeMillis(),
                framePath = framePath,
            )
            events.addLast(event)
            while (events.size > MAX_EVENTS) events.removeFirst()
            return event
        }
    }

    fun eventsAfter(afterId: Long): List<DiveEvent> = synchronized(lock) {
        events.filter { it.id > afterId }
    }

    fun eventCount(): Int = synchronized(lock) { events.size }

    fun updateFrame(path: String, takenAt: Long) {
        latestFramePath = path
        latestFrameAt = takenAt
        latestFrameSeq += 1
    }

    /** Long-polls for the next event with id > [afterId]. */
    suspend fun waitForEvent(afterId: Long, timeoutMs: Long): DiveEvent? {
        val deadline = System.currentTimeMillis() + timeoutMs.coerceIn(0L, 30_000L)
        while (true) {
            eventsAfter(afterId).firstOrNull()?.let { return it }
            if (System.currentTimeMillis() >= deadline) return null
            delay(100)
        }
    }

    /** Triggers the system screen-capture consent flow; returns false when no UI host is attached. */
    fun requestConsent(): Boolean {
        val callback = onConsentNeeded ?: return false
        callback()
        return true
    }
}
