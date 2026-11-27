package com.xpulse.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.xpulse.app.core.AlertEvent
import com.xpulse.app.core.AudioEvent
import com.xpulse.app.core.Snapshot

data class HistoryPoint(
    val ts: Long,
    val cpuSelf: Float?,
    val cpuSys: Float?,
    val tempC: Float?,
    val batPct: Int,
    val memPct: Float,
    val pingMs: Float?,
    val vpn: Boolean,
    val roblox: Boolean
)

data class SessionRow(val id: Long, val start: Long, val end: Long?, val pkg: String)

data class SessionStats(
    val session: SessionRow,
    val samples: Int,
    val avgTemp: Float?,
    val maxTemp: Float?,
    val avgPing: Float?,
    val maxPing: Float?,
    val batStart: Int?,
    val batEnd: Int?
)

/** Local-only SQLite. Nothing leaves the device. Old rows are pruned automatically. */
class HistoryDb(ctx: Context) : SQLiteOpenHelper(ctx, "xpulse.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE samples(ts INTEGER PRIMARY KEY, cpuSelf REAL, cpuSys REAL, temp REAL, " +
                "bat INTEGER, mem REAL, ping REAL, vpn INTEGER, roblox INTEGER, session INTEGER)"
        )
        db.execSQL("CREATE TABLE sessions(id INTEGER PRIMARY KEY AUTOINCREMENT, start INTEGER, end INTEGER, pkg TEXT)")
        db.execSQL("CREATE TABLE alerts(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, k TEXT, title TEXT, body TEXT, sev INTEGER)")
        db.execSQL("CREATE TABLE audio(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, kind TEXT, pkg TEXT, summary TEXT, detail TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {
        // v1 only
    }

    @Synchronized
    fun insertSample(s: Snapshot, sessionId: Long?) {
        try {
            val cv = ContentValues().apply {
                put("ts", s.ts)
                s.cpu.selfCpuPct?.let { put("cpuSelf", it) }
                s.cpu.systemLoadPct?.let { put("cpuSys", it) }
                (s.battery.tempC ?: s.thermal.batteryTempC)?.let { put("temp", it) }
                put("bat", s.battery.pct)
                put("mem", s.mem.usedPct)
                s.net.latencyMedianMs?.let { put("ping", it) }
                put("vpn", if (s.net.vpnActive) 1 else 0)
                put("roblox", if (s.robloxForeground == true) 1 else 0)
                if (sessionId != null) put("session", sessionId)
            }
            writableDatabase.insertWithOnConflict("samples", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            // history is best-effort; never crash monitoring because of storage
        }
    }

    @Synchronized
    fun prune(keepDays: Int = 14) {
        try {
            val cut = System.currentTimeMillis() - keepDays * 86_400_000L
            val db = writableDatabase
            db.delete("samples", "ts < ?", arrayOf(cut.toString()))
            db.delete("alerts", "ts < ?", arrayOf(cut.toString()))
            db.delete("audio", "ts < ?", arrayOf(cut.toString()))
            db.delete("sessions", "start < ?", arrayOf(cut.toString()))
        } catch (e: Exception) {
        }
    }

    @Synchronized
    fun samplesSince(sinceMs: Long, maxPoints: Int = 240): List<HistoryPoint> {
        val out = ArrayList<HistoryPoint>()
        try {
            readableDatabase.rawQuery(
                "SELECT ts,cpuSelf,cpuSys,temp,bat,mem,ping,vpn,roblox FROM samples WHERE ts>=? ORDER BY ts",
                arrayOf(sinceMs.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        HistoryPoint(
                            c.getLong(0),
                            if (c.isNull(1)) null else c.getFloat(1),
                            if (c.isNull(2)) null else c.getFloat(2),
                            if (c.isNull(3)) null else c.getFloat(3),
                            c.getInt(4),
                            c.getFloat(5),
                            if (c.isNull(6)) null else c.getFloat(6),
                            c.getInt(7) == 1,
                            c.getInt(8) == 1
                        )
                    )
                }
            }
        } catch (e: Exception) {
        }
        if (out.size <= maxPoints) return out
        val step = out.size.toFloat() / maxPoints
        return List(maxPoints) { out[(it * step).toInt()] }
    }

    @Synchronized
    fun startSession(pkg: String, ts: Long): Long {
        return try {
            val cv = ContentValues().apply { put("start", ts); put("pkg", pkg) }
            writableDatabase.insert("sessions", null, cv)
        } catch (e: Exception) {
            -1L
        }
    }

    @Synchronized
    fun endSession(id: Long, ts: Long) {
        try {
            val cv = ContentValues().apply { put("end", ts) }
            writableDatabase.update("sessions", cv, "id=?", arrayOf(id.toString()))
        } catch (e: Exception) {
        }
    }

    @Synchronized
    fun recentSessions(limit: Int = 10): List<SessionStats> {
        val out = ArrayList<SessionStats>()
        try {
            val rows = ArrayList<SessionRow>()
            readableDatabase.rawQuery("SELECT id,start,end,pkg FROM sessions ORDER BY start DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
                while (c.moveToNext()) rows.add(SessionRow(c.getLong(0), c.getLong(1), if (c.isNull(2)) null else c.getLong(2), c.getString(3) ?: ""))
            }
            for (r in rows) {
                readableDatabase.rawQuery(
                    "SELECT COUNT(*),AVG(temp),MAX(temp),AVG(ping),MAX(ping),MIN(ts) FROM samples WHERE session=?",
                    arrayOf(r.id.toString())
                ).use { c ->
                    if (c.moveToFirst()) {
                        var bs: Int? = null
                        var be: Int? = null
                        readableDatabase.rawQuery("SELECT bat FROM samples WHERE session=? ORDER BY ts ASC LIMIT 1", arrayOf(r.id.toString())).use { b -> if (b.moveToFirst()) bs = b.getInt(0) }
                        readableDatabase.rawQuery("SELECT bat FROM samples WHERE session=? ORDER BY ts DESC LIMIT 1", arrayOf(r.id.toString())).use { b -> if (b.moveToFirst()) be = b.getInt(0) }
                        out.add(
                            SessionStats(
                                r, c.getInt(0),
                                if (c.isNull(1)) null else c.getFloat(1),
                                if (c.isNull(2)) null else c.getFloat(2),
                                if (c.isNull(3)) null else c.getFloat(3),
                                if (c.isNull(4)) null else c.getFloat(4),
                                bs, be
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
        }
        return out
    }

    @Synchronized
    fun insertAlert(a: AlertEvent) {
        try {
            val cv = ContentValues().apply {
                put("ts", a.ts); put("k", a.key); put("title", a.title); put("body", a.text); put("sev", a.severity)
            }
            writableDatabase.insert("alerts", null, cv)
        } catch (e: Exception) {
        }
    }

    @Synchronized
    fun recentAlerts(limit: Int = 50): List<AlertEvent> {
        val out = ArrayList<AlertEvent>()
        try {
            readableDatabase.rawQuery("SELECT ts,k,title,body,sev FROM alerts ORDER BY ts DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
                while (c.moveToNext()) out.add(AlertEvent(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4)))
            }
        } catch (e: Exception) {
        }
        return out
    }

    @Synchronized
    fun insertAudio(a: AudioEvent) {
        try {
            val cv = ContentValues().apply {
                put("ts", a.ts); put("kind", a.kind); put("pkg", a.pkg); put("summary", a.summary); put("detail", a.detail)
            }
            writableDatabase.insert("audio", null, cv)
        } catch (e: Exception) {
        }
    }

    @Synchronized
    fun recentAudio(limit: Int = 60): List<AudioEvent> {
        val out = ArrayList<AudioEvent>()
        try {
            readableDatabase.rawQuery("SELECT ts,kind,pkg,summary,detail FROM audio ORDER BY ts DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
                while (c.moveToNext()) out.add(AudioEvent(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4) ?: ""))
            }
        } catch (e: Exception) {
        }
        return out
    }

    @Synchronized
    fun clearAll() {
        try {
            val db = writableDatabase
            db.delete("samples", null, null)
            db.delete("sessions", null, null)
            db.delete("alerts", null, null)
            db.delete("audio", null, null)
        } catch (e: Exception) {
        }
    }
}
