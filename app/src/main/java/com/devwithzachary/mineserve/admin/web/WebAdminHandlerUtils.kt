package com.devwithzachary.mineserve.admin.web

import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.util.FileStorageUtils
import org.json.JSONObject
import java.io.File

internal fun webApiOk(body: JSONObject) = WebApiResult(200, "OK", body)
internal fun webApiBadRequest(msg: String) = WebApiResult(400, "Bad Request", JSONObject().put("error", msg))
internal fun webApiNotFound(msg: String) = WebApiResult(404, "Not Found", JSONObject().put("error", msg))
internal fun parseWebJsonObject(body: String): JSONObject =
    runCatching { JSONObject(if (body.isBlank()) "{}" else body) }.getOrElse { JSONObject() }
internal fun resolveSafeWebChild(parentDir: File, fileName: String): File? =
    FileStorageUtils.resolveSafeChild(parentDir, fileName)

internal fun loaderForServerType(type: ServerType): String = when (type) {
    ServerType.FABRIC -> "fabric"
    ServerType.FORGE -> "forge"
    ServerType.NEOFORGE -> "neoforge"
    ServerType.VELOCITY -> "velocity"
    ServerType.BUNGEECORD -> "bungeecord"
    ServerType.FOLIA -> "folia"
    ServerType.PURPUR -> "purpur"
    else -> "paper"
}
