package com.kadro.storage

import android.content.Context
import com.kadro.model.DownloadRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class HistoryStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _records = MutableStateFlow(loadRecords())
    val records: StateFlow<List<DownloadRecord>> = _records.asStateFlow()

    fun addRecord(record: DownloadRecord) {
        val updated = listOf(record) + _records.value.filterNot { it.id == record.id }
        val trimmed = updated.take(MAX_HISTORY)
        _records.value = trimmed
        saveRecords(trimmed)
    }

    fun removeRecord(id: String) {
        val updated = _records.value.filterNot { it.id == id }
        _records.value = updated
        saveRecords(updated)
    }

    fun clearAll() {
        _records.value = emptyList()
        prefs.edit().remove(KEY_RECORDS).apply()
    }

    private fun loadRecords(): List<DownloadRecord> {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        DownloadRecord(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            uploader = obj.optString("uploader"),
                            qualityLabel = obj.optString("qualityLabel"),
                            fileName = obj.optString("fileName"),
                            contentUri = obj.optString("contentUri"),
                            mimeType = obj.optString("mimeType", "video/mp4"),
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                            timestampMillis = obj.optLong("timestampMillis", 0L),
                            isAudioOnly = obj.optBoolean("isAudioOnly", false),
                            thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                            audioTrackLabel = obj.optString("audioTrackLabel").takeIf { it.isNotBlank() },
                            chaptersCount = obj.optInt("chaptersCount", 0),
                            folderPath = obj.optString("folderPath").takeIf { it.isNotBlank() },
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveRecords(list: List<DownloadRecord>) {
        val array = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("uploader", item.uploader)
                put("qualityLabel", item.qualityLabel)
                put("fileName", item.fileName)
                put("contentUri", item.contentUri)
                put("mimeType", item.mimeType)
                put("fileSizeBytes", item.fileSizeBytes)
                put("timestampMillis", item.timestampMillis)
                put("isAudioOnly", item.isAudioOnly)
                put("thumbnailUrl", item.thumbnailUrl ?: "")
                put("audioTrackLabel", item.audioTrackLabel ?: "")
                put("chaptersCount", item.chaptersCount)
                put("folderPath", item.folderPath ?: "")
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_RECORDS, array.toString()).apply()
    }

    private companion object {
        const val PREFS_NAME = "kadro_history"
        const val KEY_RECORDS = "download_records"
        const val MAX_HISTORY = 100
    }
}
