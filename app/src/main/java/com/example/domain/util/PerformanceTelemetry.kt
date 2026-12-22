package com.example.domain.util

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

data class PerfMetricSample(
    val operation: String,
    val durationMs: Long,
    val fromCache: Boolean,
    val success: Boolean,
    val recordedAtEpochMs: Long = System.currentTimeMillis()
)

object PerformanceTelemetry {
    private val samples = CopyOnWriteArrayList<PerfMetricSample>()
    private val counters = ConcurrentHashMap<String, AtomicInteger>()
    @Volatile
    var appCreateEpochMs: Long = 0L
        private set
    @Volatile
    var firstFrameEpochMs: Long = 0L
        private set
    @Volatile
    var usableUiEpochMs: Long = 0L
        private set

    fun markAppCreate(nowMs: Long = System.currentTimeMillis()) {
        if (appCreateEpochMs == 0L) appCreateEpochMs = nowMs
    }

    fun markFirstFrame(nowMs: Long = System.currentTimeMillis()) {
        if (firstFrameEpochMs == 0L) firstFrameEpochMs = nowMs
    }

    fun markUsableUi(nowMs: Long = System.currentTimeMillis()) {
        if (usableUiEpochMs == 0L) usableUiEpochMs = nowMs
    }

    fun recordSample(operation: String, durationMs: Long, fromCache: Boolean = false, success: Boolean = true) {
        if (samples.size > 200) {
            samples.removeAt(0)
        }
        samples.add(PerfMetricSample(operation, durationMs.coerceAtLeast(0L), fromCache, success))
    }

    fun incrementCounter(name: String): Int =
        counters.computeIfAbsent(name) { AtomicInteger(0) }.incrementAndGet()

    fun getCounter(name: String): Int = counters[name]?.get() ?: 0

    fun getRecentSamples(): List<PerfMetricSample> = samples.toList()

    fun resetForTests() {
        samples.clear()
        counters.clear()
        appCreateEpochMs = 0L
        firstFrameEpochMs = 0L
        usableUiEpochMs = 0L
    }
}
