package com.devwithzachary.mineserve.repository

import com.devwithzachary.mineserve.model.BannedIpEntry
import com.devwithzachary.mineserve.model.BannedPlayerEntry
import com.devwithzachary.mineserve.model.OpEntry
import com.devwithzachary.mineserve.model.ServerPlayerLists
import com.devwithzachary.mineserve.model.WhitelistEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

class PlayerListRepository(
    private val serversDir: File,
    @Suppress("UNUSED_PARAMETER") private val json: Json = Json { ignoreUnknownKeys = true; prettyPrint = true }
) {
    private fun serverDir(serverId: String): File = File(serversDir, serverId)

    suspend fun loadPlayerLists(serverId: String): ServerPlayerLists = withContext(Dispatchers.IO) {
        PlayerListStore.loadPlayerLists(serverDir(serverId))
    }

    suspend fun saveWhitelist(serverId: String, list: List<WhitelistEntry>): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.saveWhitelist(serverDir(serverId), list)
    }

    suspend fun saveOps(serverId: String, list: List<OpEntry>): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.saveOps(serverDir(serverId), list)
    }

    suspend fun saveBannedPlayers(serverId: String, list: List<BannedPlayerEntry>): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.saveBannedPlayers(serverDir(serverId), list)
    }

    suspend fun saveBannedIps(serverId: String, list: List<BannedIpEntry>): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.saveBannedIps(serverDir(serverId), list)
    }

    suspend fun addWhitelistPlayer(serverId: String, name: String, uuid: String = ""): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.addWhitelistPlayer(serverDir(serverId), name, uuid)
    }

    suspend fun removeWhitelistPlayer(serverId: String, name: String): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.removeWhitelistPlayer(serverDir(serverId), name)
    }

    suspend fun addOp(serverId: String, name: String, level: Int = 4, uuid: String = ""): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.addOp(serverDir(serverId), name, level, uuid)
    }

    suspend fun removeOp(serverId: String, name: String): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.removeOp(serverDir(serverId), name)
    }

    suspend fun addBannedPlayer(
        serverId: String,
        name: String,
        reason: String = "Banned by an operator.",
        uuid: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.addBannedPlayer(serverDir(serverId), name, reason, uuid)
    }

    suspend fun removeBannedPlayer(serverId: String, name: String): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.removeBannedPlayer(serverDir(serverId), name)
    }

    suspend fun addBannedIp(
        serverId: String,
        ip: String,
        reason: String = "Banned by an operator."
    ): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.addBannedIp(serverDir(serverId), ip, reason)
    }

    suspend fun removeBannedIp(serverId: String, ip: String): Boolean = withContext(Dispatchers.IO) {
        PlayerListStore.removeBannedIp(serverDir(serverId), ip)
    }
}
