package com.hibernet.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Penyimpanan riwayat sesi Ultra Mode.
 * Data disimpan hanya di penyimpanan internal aplikasi (context.filesDir).
 * Tidak ada pengiriman data ke server eksternal.
 */
object HistoryStore {

    private const val FILE_NAME = "hibernet_history.json"
    private const val MAX_ENTRIES = 200

    private fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun load(context: Context): List<SessionRecord> {
        return try {
            val arr = JSONArray(file(context).readText())
            val list = ArrayList<SessionRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    SessionRecord(
                        startedAt = o.getLong("startedAt"),
                        endedAt = o.getLong("endedAt"),
                        durationMs = o.getLong("durationMs"),
                        startBattery = o.getInt("startBattery"),
                        endBattery = o.getInt("endBattery"),
                        maxClients = o.getInt("maxClients")
                    )
                )
            }
            list
        } catch (t: Throwable) {
            emptyList()
        }
    }

    fun add(context: Context, record: SessionRecord) {
        val list = load(context).toMutableList()
        list.add(0, record)
        while (list.size > MAX_ENTRIES) {
            list.removeAt(list.size - 1)
        }
        save(context, list)
    }

    fun clear(context: Context) {
        try {
            file(context).delete()
        } catch (t: Throwable) {
            // diamkan - clear history tidak boleh crash
        }
    }

    private fun save(context: Context, list: List<SessionRecord>) {
        try {
            val arr = JSONArray()
            for (r in list) {
                arr.put(
                    JSONObject()
                        .put("startedAt", r.startedAt)
                        .put("endedAt", r.endedAt)
                        .put("durationMs", r.durationMs)
                        .put("startBattery", r.startBattery)
                        .put("endBattery", r.endBattery)
                        .put("maxClients", r.maxClients)
                )
            }
            file(context).writeText(arr.toString())
        } catch (t: Throwable) {
            // gagal simpan tidak boleh membuat aplikasi crash
        }
    }
}
