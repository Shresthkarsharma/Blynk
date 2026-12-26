package com.example.bluetooth

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicLong

enum class PopupTriggerReason {
    CONNECTED,
    DISCONNECTED,
    PAIRING,
    LOW_BATTERY
}

data class PopupTriggerEvent(
    val deviceId: Long,
    val reason: PopupTriggerReason,
    val triggerNonce: Long = BluetoothEventBus.nextTriggerNonce()
)

/**
 * Reliable in-process event bus for popup triggers.
 * Only reports immediate delivery when at least one collector is actively subscribed;
 * otherwise buffers events in a bounded priority queue so critical alerts are never silently dropped.
 */
object BluetoothEventBus {
    private const val MAX_PENDING_EVENTS = 8
    private val nonceCounter = AtomicLong(1L)

    fun nextTriggerNonce(): Long = nonceCounter.getAndIncrement()

    @Volatile
    var isAppForeground: Boolean = false

    private val queueLock = Any()
    private val pendingQueue = ArrayDeque<PopupTriggerEvent>()

    private val _popupEvents = MutableSharedFlow<PopupTriggerEvent>(extraBufferCapacity = 8)
    val popupEvents: SharedFlow<PopupTriggerEvent> = _popupEvents.asSharedFlow()

    val hasActiveCollector: Boolean
        get() = _popupEvents.subscriptionCount.value > 0

    /**
     * Attempts immediate live delivery ONLY when at least one collector is actively subscribed.
     * Does NOT enqueue to the pending buffer on miss so callers can choose an alternate channel
     * (such as a system overlay window) without causing duplicate popups later.
     */
    fun tryEmitLive(event: PopupTriggerEvent): Boolean =
        _popupEvents.subscriptionCount.value > 0 && _popupEvents.tryEmit(event)

    /**
     * Emits [event] directly to active collectors if any are subscribed.
     * Returns true ONLY if an active collector actually received the event;
     * otherwise queues it for later consumption and returns false.
     */
    fun emit(event: PopupTriggerEvent): Boolean {
        if (tryEmitLive(event)) {
            return true
        }
        enqueuePending(event)
        return false
    }

    fun setPendingPopup(event: PopupTriggerEvent) {
        enqueuePending(event)
    }

    /**
     * Consumes the highest-priority pending popup (LOW_BATTERY alerts first, then most recent).
     */
    fun consumePendingPopup(): PopupTriggerEvent? = synchronized(queueLock) {
        if (pendingQueue.isEmpty()) return null
        val lowIndex = pendingQueue.indexOfLast { it.reason == PopupTriggerReason.LOW_BATTERY }
        if (lowIndex >= 0) {
            pendingQueue.removeAt(lowIndex)
        } else {
            pendingQueue.removeLast()
        }
    }

    fun pendingCount(): Int = synchronized(queueLock) { pendingQueue.size }

    fun removePending(deviceId: Long, reason: PopupTriggerReason) {
        synchronized(queueLock) {
            pendingQueue.removeAll { it.deviceId == deviceId && it.reason == reason }
        }
    }

    fun clearPending() {
        synchronized(queueLock) { pendingQueue.clear() }
    }

    private fun enqueuePending(event: PopupTriggerEvent) {
        synchronized(queueLock) {
            pendingQueue.removeAll { it.deviceId == event.deviceId && it.reason == event.reason }
            while (pendingQueue.size >= MAX_PENDING_EVENTS) {
                val nonCriticalIdx = pendingQueue.indexOfFirst { it.reason != PopupTriggerReason.LOW_BATTERY }
                if (nonCriticalIdx >= 0) {
                    pendingQueue.removeAt(nonCriticalIdx)
                } else {
                    pendingQueue.removeFirst()
                }
            }
            pendingQueue.addLast(event)
        }
    }
}
