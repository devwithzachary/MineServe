package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.net.http.WebHttpUtils
import java.io.File
import java.io.OutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared JSON parsing and response helpers for Desktop Web Admin server and handlers.
 */
internal object DesktopWebJsonUtils {

    fun parseJson(body: String): JSONObject =
        runCatching { JSONObject(if (body.isBlank()) "{}" else body) }.getOrDefault(JSONObject())

    fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optString(i, "").trim()
                if (item.isNotBlank()) add(item)
            }
        }
    }

    fun sendJson(out: OutputStream, statusCode: Int, statusText: String, payload: JSONObject) {
        WebHttpUtils.sendResponse(
            out,
            statusCode,
            statusText,
            "application/json; charset=utf-8",
            payload.toString().toByteArray(Charsets.UTF_8)
        )
    }

    fun readJsonArrayFile(dir: File, fileName: String): JSONArray {
        val file = File(dir, fileName)
        if (!file.exists() || !file.isFile) return JSONArray()
        return runCatching {
            val raw = file.readText().trim()
            if (raw.isBlank()) JSONArray() else JSONArray(raw)
        }.getOrDefault(JSONArray())
    }
}
