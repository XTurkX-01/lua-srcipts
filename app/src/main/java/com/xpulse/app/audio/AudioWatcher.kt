package com.xpulse.app.audio

import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import com.xpulse.app.core.AudioEvent
import com.xpulse.app.core.Diagnosis

/**
 * Observes what Android lets a normal app observe about audio:
 *  - playback configurations (number of active players + their usage types)
 *  - media-session playback state of other apps (needs notification-listener access)
 *  - output-device changes, audio mode
 * It never closes, restarts or controls another app.
 */
class AudioWatcher(private val ctx: Context) {
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val main = Handler(Looper.getMainLooper())
    private val listenerComponent = ComponentName(ctx, XPulseListenerService::class.java)

    private val events = ArrayList<AudioEvent>()
    private val controllers = HashMap<String, MediaController>()
    private val callbacks = HashMap<String, MediaController.Callback>()
    private val lastState = HashMap<String, Int>()
    private var lastPlaybackSig = ""
    private var started = false

    /** Set by the hub so the diagnosis can use live device state. */
    @Volatile var contextProvider: ((String?) -> AudioContextInfo)? = null
    @Volatile var onEvent: ((AudioEvent) -> Unit)? = null
    @Volatile var onDiagnosis: ((Diagnosis) -> Unit)? = null
    @Volatile var watchedPkg: String = ""

    @Volatile var latestDiagnosis: Diagnosis? = null
        private set

    fun hasListenerAccess(): Boolean =
        try { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) } catch (e: Exception) { false }

    fun isMusicActive(): Boolean = try { am.isMusicActive } catch (e: Exception) { false }

    fun ignoresBatteryOpt(pkg: String): Boolean? =
        try { pm.isIgnoringBatteryOptimizations(pkg) } catch (e: Exception) { null }

    fun appLabel(pkg: String): String =
        try { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }

    @Synchronized fun recentEvents(): List<AudioEvent> = events.toList().asReversed()

    /** Live view for the Audio screen: media sessions of other apps and their state. */
    fun currentSessions(): List<Triple<String, String, String>> {
        return synchronized(controllers) {
            controllers.map { (pkg, c) ->
                Triple(pkg, appLabel(pkg), stateName(c.playbackState?.state ?: PlaybackState.STATE_NONE))
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        try { am.registerAudioPlaybackCallback(playbackCb, main) } catch (e: Exception) { }
        try { am.registerAudioDeviceCallback(deviceCb, main) } catch (e: Exception) { }
        refreshSessions()
    }

    fun stop() {
        if (!started) return
        started = false
        try { am.unregisterAudioPlaybackCallback(playbackCb) } catch (e: Exception) { }
        try { am.unregisterAudioDeviceCallback(deviceCb) } catch (e: Exception) { }
        try { msm.removeOnActiveSessionsChangedListener(sessionsCb) } catch (e: Exception) { }
        synchronized(controllers) {
            for ((pkg, c) in controllers) callbacks[pkg]?.let { try { c.unregisterCallback(it) } catch (e: Exception) { } }
            controllers.clear(); callbacks.clear(); lastState.clear()
        }
    }

    /** Call after the user grants / revokes notification access. */
    fun refreshSessions() {
        if (!hasListenerAccess()) return
        try {
            msm.addOnActiveSessionsChangedListener(sessionsCb, listenerComponent, main)
            applySessions(msm.getActiveSessions(listenerComponent))
        } catch (e: SecurityException) {
            // access revoked
        } catch (e: Exception) {
        }
    }

    private val sessionsCb = MediaSessionManager.OnActiveSessionsChangedListener { list -> applySessions(list) }

    private fun applySessions(list: List<MediaController>?) {
        val now = System.currentTimeMillis()
        val current = (list ?: emptyList()).associateBy { it.packageName }
        synchronized(controllers) {
            // sessions that disappeared
            for (pkg in controllers.keys.toList()) {
                if (pkg !in current) {
                    val wasPlaying = lastState[pkg] == PlaybackState.STATE_PLAYING
                    controllers.remove(pkg)?.let { c -> callbacks.remove(pkg)?.let { try { c.unregisterCallback(it) } catch (e: Exception) { } } }
                    lastState.remove(pkg)
                    if (wasPlaying && isWatched(pkg)) {
                        raise(AudioEvent(now, DiagnosisEngine.KIND_SESSION_GONE, pkg, "${appLabel(pkg)} oturumu kapandı", "Çalarken medya oturumu yok oldu."), true)
                    } else {
                        raise(AudioEvent(now, "session_closed", pkg, "${appLabel(pkg)} oturumu kapandı", "Çalmıyorken kapandı."), false)
                    }
                }
            }
            // new sessions
            for ((pkg, c) in current) {
                if (pkg in controllers) continue
                val cb = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) { onSessionState(pkg, state?.state ?: PlaybackState.STATE_NONE) }
                }
                try { c.registerCallback(cb, main) } catch (e: Exception) { continue }
                controllers[pkg] = c
                callbacks[pkg] = cb
                lastState[pkg] = c.playbackState?.state ?: PlaybackState.STATE_NONE
                raise(AudioEvent(now, "session_open", pkg, "${appLabel(pkg)} oturumu açıldı", "Durum: ${stateName(lastState[pkg] ?: 0)}"), false)
            }
        }
    }

    private fun onSessionState(pkg: String, state: Int) {
        val prev = lastState[pkg]
        lastState[pkg] = state
        if (prev == state) return
        val now = System.currentTimeMillis()
        val label = appLabel(pkg)
        val interrupted = prev == PlaybackState.STATE_PLAYING &&
            (state == PlaybackState.STATE_PAUSED || state == PlaybackState.STATE_STOPPED || state == PlaybackState.STATE_ERROR)
        if (interrupted && isWatched(pkg)) {
            raise(AudioEvent(now, DiagnosisEngine.KIND_MUSIC_PAUSED, pkg, "$label: ${stateName(prev ?: 0)} → ${stateName(state)}", "Oynatma kendi kendine durdu (kullanıcı dokunuşu bu verilerden ayırt edilemez)."), true)
        } else {
            raise(AudioEvent(now, "music_state", pkg, "$label: ${stateName(prev ?: 0)} → ${stateName(state)}", ""), false)
        }
    }

    private fun isWatched(pkg: String): Boolean = watchedPkg.isBlank() || watchedPkg == pkg

    private val playbackCb = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            val list = configs ?: return
            val usages = list.map { usageName(it.audioAttributes.usage) }.sorted()
            val sig = usages.joinToString(",")
            if (sig == lastPlaybackSig) return
            lastPlaybackSig = sig
            raise(
                AudioEvent(System.currentTimeMillis(), DiagnosisEngine.KIND_PLAYBACK_CHANGE, null,
                    "Aktif ses akışı: ${list.size}", if (usages.isEmpty()) "Hiçbir uygulama ses çalmıyor." else usages.joinToString(", ")),
                false
            )
        }
    }

    private val deviceCb = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { deviceEvent("bağlandı", added) }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { deviceEvent("ayrıldı", removed) }
    }

    private fun deviceEvent(what: String, devs: Array<out AudioDeviceInfo>?) {
        val d = devs?.firstOrNull { it.isSink } ?: return
        raise(AudioEvent(System.currentTimeMillis(), "device_change", null, "Ses çıkışı $what: ${deviceType(d.type)}", ""), false)
    }

    private fun raise(e: AudioEvent, diagnose: Boolean) {
        synchronized(this) {
            events.add(e)
            if (events.size > 200) events.removeAt(0)
        }
        onEvent?.invoke(e)
        if (diagnose) {
            val info = contextProvider?.invoke(e.pkg) ?: return
            val d = DiagnosisEngine.diagnose(e, synchronized(this) { events.toList() }, info)
            latestDiagnosis = d
            onDiagnosis?.invoke(d)
        }
    }

    /** Manual button: diagnose the present state without waiting for an interruption. */
    fun diagnoseNow(): Diagnosis? {
        val pkg = watchedPkg.ifBlank { synchronized(controllers) { controllers.keys.firstOrNull() } }
        val info = contextProvider?.invoke(pkg) ?: return null
        val last = synchronized(this) { events.lastOrNull { it.kind == DiagnosisEngine.KIND_SESSION_GONE || it.kind == DiagnosisEngine.KIND_MUSIC_PAUSED } }
            ?: return null
        val d = DiagnosisEngine.diagnose(last, synchronized(this) { events.toList() }, info)
        latestDiagnosis = d
        return d
    }

    private fun stateName(s: Int) = when (s) {
        PlaybackState.STATE_PLAYING -> "çalıyor"
        PlaybackState.STATE_PAUSED -> "duraklatıldı"
        PlaybackState.STATE_STOPPED -> "durdu"
        PlaybackState.STATE_BUFFERING -> "tamponlama"
        PlaybackState.STATE_ERROR -> "hata"
        PlaybackState.STATE_CONNECTING -> "bağlanıyor"
        PlaybackState.STATE_NONE -> "yok"
        else -> "durum $s"
    }

    private fun usageName(u: Int) = when (u) {
        AudioAttributes.USAGE_MEDIA -> "medya"
        AudioAttributes.USAGE_GAME -> "oyun"
        AudioAttributes.USAGE_VOICE_COMMUNICATION -> "sesli iletişim"
        AudioAttributes.USAGE_NOTIFICATION -> "bildirim"
        AudioAttributes.USAGE_ALARM -> "alarm"
        AudioAttributes.USAGE_ASSISTANT -> "asistan"
        else -> "diğer($u)"
    }

    private fun deviceType(t: Int) = when (t) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "hoparlör"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "kablolu kulaklık"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth (A2DP)"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth (arama)"
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE"
        else -> "tür $t"
    }
}
