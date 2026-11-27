package com.xpulse.app.core

data class CpuInfo(
    val cores: Int,
    val abi: String,
    val systemLoadPct: Float?,
    val selfCpuPct: Float?,
    val coreFreqMhz: List<Int?>,
    val note: String
)

data class GpuInfo(
    val renderer: String?,
    val vendor: String?,
    val busyPct: Float?,
    val refreshHz: Float?,
    val note: String
)

data class ThermalInfo(
    val status: Int,
    val statusName: String,
    val headroom: Float?,
    val batteryTempC: Float?,
    val zones: List<Pair<String, Float>>
)

data class BatteryInfo(
    val pct: Int,
    val charging: Boolean,
    val plugged: String,
    val tempC: Float?,
    val voltageMv: Int?,
    val currentMa: Int?,
    val health: String,
    val cycleCount: Int?,
    val powerSave: Boolean,
    val drainPctPerHour: Float?
)

data class MemInfo(
    val totalMb: Long,
    val availMb: Long,
    val usedPct: Float,
    val lowMemory: Boolean
)

data class LatencyResult(val target: String, val ms: Float?, val error: String?)

data class NetInfo(
    val connected: Boolean,
    val transport: String,
    val vpnActive: Boolean,
    val underlying: String?,
    val iface: String?,
    val dns: List<String>,
    val defaultRoute: String?,
    val mtu: Int?,
    val downKbps: Int?,
    val upKbps: Int?,
    val rssi: Int?,
    val latencies: List<LatencyResult>,
    val latencyMedianMs: Float?
)

data class Snapshot(
    val ts: Long,
    val cpu: CpuInfo,
    val gpu: GpuInfo,
    val thermal: ThermalInfo,
    val battery: BatteryInfo,
    val mem: MemInfo,
    val net: NetInfo,
    val usageAccess: Boolean,
    val foregroundPkg: String?,
    val robloxForeground: Boolean?,
    val musicActive: Boolean,
    val safeMode: Boolean,
    val intervalMs: Long
)

data class AlertEvent(
    val ts: Long,
    val key: String,
    val title: String,
    val text: String,
    val severity: Int // 1 info, 2 warning, 3 critical
)

data class AudioEvent(
    val ts: Long,
    val kind: String,
    val pkg: String?,
    val summary: String,
    val detail: String
)

data class Cause(val text: String, val confidence: String)

data class Diagnosis(
    val ts: Long,
    val pkg: String?,
    val headline: String,
    val causes: List<Cause>,
    val suggestions: List<String>
)
