package com.xpulse.app.core

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.xpulse.app.audio.AudioContextInfo
import com.xpulse.app.audio.AudioWatcher
import com.xpulse.app.data.HistoryDb
import com.xpulse.app.data.Prefs
import com.xpulse.app.monitor.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One sampler for the whole app, one background thread. Cost control:
 *  - UI visible: fgInterval (default 2 s). App in background with service: bgInterval (default 10 s).
 *  - Safe Mode: fixed 15 s, no latency probes on every tick.
 *  - Nothing runs at all unless the screen is open or the user started the monitor service.
 */
class MonitorHub(private val ctx: Context) {
    val prefs = Prefs(ctx)
    val db = HistoryDb(ctx)
    val audio = AudioWatcher(ctx)
    val alerts = AlertCenter(ctx, prefs, db)

    private val cpu = CpuMonitor()
    private val gpu = GpuMonitor(ctx)
    private val thermal by lazy { ThermalMonitor(ctx) }
    private val battery = BatteryMonitor(ctx)
    private val memory = MemoryMonitor(ctx)
    private val network = NetworkMonitor(ctx)
    val usage = UsageMonitor(ctx)

    private val thread = HandlerThread("xpulse-sampler").apply { start() }
    private val handler = Handler(thread.looper)
    private val running = AtomicBoolean(false)

    private val _snapshot = MutableStateFlow<Snapshot?>(null)
    val snapshot: StateFlow<Snapshot?> = _snapshot

    private val _history = MutableStateFlow<List<Snapshot>>(emptyList())
    val history: StateFlow<List<Snapshot>> = _history          // last ~3 min, for live charts

    private val _alertLog = MutableStateFlow<List<AlertEvent>>(emptyList())
    val alertLog: StateFlow<List<AlertEvent>> = _alertLog

    private val _diagnosis = MutableStateFlow<Diagnosis?>(null)
    val diagnosis: StateFlow<Diagnosis?> = _diagnosis

    private val _audioLog = MutableStateFlow<List<AudioEvent>>(emptyList())
    val audioLog: StateFlow<List<AudioEvent>> = _audioLog

    @Volatile var uiVisible = false
    @Volatile var serviceRunning = false

    private var latencies: List<LatencyResult> = emptyList()
    private var lastLatencyAt = 0L
    private var sessionId: Long? = null
    private var sessionPkg: String? = null
    private var lastSaveAt = 0L
    private var lastPruneAt = 0L
    private var lastForeground: String? = null
    private var lowMemSeen = false

    init {
        audio.contextProvider = { pkg -> audioContext(pkg) }
        audio.onEvent = { e ->
            handler.post { db.insertAudio(e) }
            _audioLog.value = audio.recentEvents().take(60)
        }
        audio.onDiagnosis = { d -> _diagnosis.value = d }
        audio.watchedPkg = prefs.musicPkg
    }

    private fun audioContext(pkg: String?): AudioContextInfo {
        val s = _snapshot.value
        val p = pkg ?: prefs.musicPkg.ifBlank { null }
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        return AudioContextInfo(
            musicPkg = p,
            musicLabel = p?.let { audio.appLabel(it) },
            musicIgnoresBatteryOpt = p?.let { audio.ignoresBatteryOpt(it) },
            musicInForeground = if (p == null || s?.usageAccess != true) null else s.foregroundPkg == p,
            robloxForeground = s?.robloxForeground,
            lowMemory = s?.mem?.lowMemory == true || lowMemSeen,
            powerSave = s?.battery?.powerSave == true,
            thermalStatus = s?.thermal?.status ?: 0,
            vpnActive = s?.net?.vpnActive == true,
            audioMode = try { am.mode } catch (e: Exception) { 0 },
            listenerAccess = audio.hasListenerAccess()
        )
    }

    /** Reference-counted by callers: activity start/stop and service start/stop. */
    @Synchronized
    fun ensureRunning() {
        if (running.compareAndSet(false, true)) {
            audio.watchedPkg = prefs.musicPkg
            audio.start()
            handler.post(tick)
        }
    }

    @Synchronized
    fun stopIfIdle() {
        if (!uiVisible && !serviceRunning && running.compareAndSet(true, false)) {
            handler.removeCallbacks(tick)
            audio.stop()
            endSession()
        }
    }

    fun clearHistory() {
        db.clearAll()
        _history.value = emptyList()
        _alertLog.value = emptyList()
        _audioLog.value = emptyList()
    }

    private fun intervalMs(): Long = when {
        prefs.safeMode -> 15_000L
        uiVisible -> prefs.fgIntervalMs
        else -> prefs.bgIntervalMs
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            if (!running.get()) return
            try {
                sampleOnce()
            } catch (t: Throwable) {
                // a failed sample must never stop monitoring
            }
            if (running.get()) handler.postDelayed(this, intervalMs())
        }
    }

    private fun sampleOnce() {
        val now = System.currentTimeMillis()
        val safe = prefs.safeMode
        val bat = battery.read()
        val mem = memory.read()
        if (mem.lowMemory) lowMemSeen = true
        val th = thermal.read(bat.tempC)
        val cpuInfo = cpu.read()
        val gpuInfo = gpu.read()

        val access = usage.hasAccess()
        val fg = usage.pollForeground()
        lastForeground = if (access) fg?.ifEmpty { null } else null
        val roblox: Boolean? = if (!access) null else (lastForeground == prefs.robloxPkg)

        // Latency probes cost battery: only when it matters (VPN or Roblox) and at most every 20 s (60 s in Safe Mode).
        val needProbe = !safe || roblox == true
        val minGap = if (safe) 60_000L else if (roblox == true) 10_000L else 30_000L
        val nowMono = SystemClock.elapsedRealtime()
        if (needProbe && nowMono - lastLatencyAt >= minGap) {
            lastLatencyAt = nowMono
            latencies = NetworkMonitor.DEFAULT_TARGETS.map { (h, p) -> NetworkMonitor.tcpConnect(h, p) }
        }
        val net = network.read(latencies)

        val snap = Snapshot(
            ts = now, cpu = cpuInfo, gpu = gpuInfo, thermal = th, battery = bat, mem = mem, net = net,
            usageAccess = access, foregroundPkg = lastForeground, robloxForeground = roblox,
            musicActive = audio.isMusicActive(), safeMode = safe, intervalMs = intervalMs()
        )
        _snapshot.value = snap
        _history.value = (_history.value + snap).takeLast(90)

        trackSession(snap)
        if (prefs.historyEnabled && now - lastSaveAt >= 30_000L) {
            lastSaveAt = now
            db.insertSample(snap, sessionId)
        }
        if (now - lastPruneAt > 6 * 3_600_000L) {
            lastPruneAt = now
            db.prune()
        }

        val fired = alerts.evaluate(snap)
        if (fired.isNotEmpty()) {
            alerts.deliver(fired)
            _alertLog.value = (fired + _alertLog.value).take(50)
        }
        if (mem.lowMemory.not()) lowMemSeen = false
    }

    private fun trackSession(s: Snapshot) {
        val playing = s.robloxForeground == true
        if (playing && sessionId == null) {
            sessionPkg = prefs.robloxPkg
            sessionId = db.startSession(prefs.robloxPkg, s.ts).takeIf { it > 0 }
        } else if (!playing && sessionId != null && s.usageAccess) {
            endSession()
        }
    }

    private fun endSession() {
        sessionId?.let { db.endSession(it, System.currentTimeMillis()) }
        sessionId = null
    }

    val inSession: Boolean get() = sessionId != null

    /** One-off probe for the Network screen button. */
    fun probeNow() {
        handler.post {
            latencies = NetworkMonitor.DEFAULT_TARGETS.map { (h, p) -> NetworkMonitor.tcpConnect(h, p) }
            lastLatencyAt = SystemClock.elapsedRealtime()
            _snapshot.value?.let { _snapshot.value = it.copy(net = network.read(latencies)) }
        }
    }

    fun setDiagnosis(d: Diagnosis) { _diagnosis.value = d }

    fun loadAlertLog() { _alertLog.value = db.recentAlerts() }
    fun loadAudioLog() { _audioLog.value = db.recentAudio() }
}
