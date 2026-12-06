package com.devwithzachary.mineserve.model

import com.devwithzachary.mineserve.net.portforward.PortForwardProtocol
import kotlinx.serialization.Serializable

@Serializable
enum class ServerType(
    val displayName: String,
    val description: String,
    val defaultJavaVersion: Int,
    val supportsPlugins: Boolean,
    val supportsMods: Boolean,
    val isProxy: Boolean = false,
    val isBedrockNative: Boolean = false
) {
    PAPER(
        displayName = "PaperMC",
        description = "High-performance Minecraft server fork designed for plugins and speed",
        defaultJavaVersion = 21,
        supportsPlugins = true,
        supportsMods = false
    ),
    PURPUR(
        displayName = "Purpur",
        description = "Drop-in replacement for Paper with extensive gameplay customization",
        defaultJavaVersion = 21,
        supportsPlugins = true,
        supportsMods = false
    ),
    FOLIA(
        displayName = "Folia",
        description = "Regionized multithreading server software for high player counts",
        defaultJavaVersion = 21,
        supportsPlugins = true,
        supportsMods = false
    ),
    VANILLA(
        displayName = "Vanilla",
        description = "Official Mojang Minecraft server software (Standard)",
        defaultJavaVersion = 21,
        supportsPlugins = false,
        supportsMods = false
    ),
    FABRIC(
        displayName = "Fabric",
        description = "Lightweight, modular modding toolchain & server",
        defaultJavaVersion = 21,
        supportsPlugins = false,
        supportsMods = true
    ),
    FORGE(
        displayName = "Forge",
        description = "The classic Minecraft modding platform supporting thousands of mods",
        defaultJavaVersion = 21,
        supportsPlugins = false,
        supportsMods = true
    ),
    NEOFORGE(
        displayName = "NeoForge",
        description = "Community-driven modern modding API and server",
        defaultJavaVersion = 21,
        supportsPlugins = false,
        supportsMods = true
    ),
    BEDROCK_GEYSER(
        displayName = "Paper + Geyser (Cross-Play)",
        description = "Java Paper server with GeyserMC to allow Mobile/Console/PC cross-play",
        defaultJavaVersion = 21,
        supportsPlugins = true,
        supportsMods = false
    ),
    VELOCITY(
        displayName = "Velocity Proxy",
        description = "Modern, high-performance Minecraft proxy for linking multiple servers into a network",
        defaultJavaVersion = 25,
        supportsPlugins = true,
        supportsMods = false,
        isProxy = true
    ),
    BUNGEECORD(
        displayName = "BungeeCord Proxy",
        description = "Classic Minecraft proxy for connecting Spigot and Paper servers into a network",
        defaultJavaVersion = 21,
        supportsPlugins = true,
        supportsMods = false,
        isProxy = true
    ),
    BEDROCK_BDS(
        displayName = "Bedrock Dedicated Server (Beta)",
        description = "Official Mojang Minecraft: Bedrock Edition server (Beta: uses qemu-x86_64 on ARM64; issues may occur)",
        defaultJavaVersion = 21,
        supportsPlugins = false,
        supportsMods = false,
        isBedrockNative = true
    ),
    CUSTOM(
        displayName = "Custom JAR",
        description = "Provide your own custom server.jar executable",
        defaultJavaVersion = 21,
        supportsPlugins = true,
        supportsMods = true
    );

    val modrinthLoader: String?
        get() = when (this) {
            PAPER, BEDROCK_GEYSER, CUSTOM -> "paper"
            PURPUR -> "purpur"
            FOLIA -> "folia"
            FABRIC -> "fabric"
            FORGE -> "forge"
            NEOFORGE -> "neoforge"
            VELOCITY -> "velocity"
            BUNGEECORD -> "bungeecord"
            VANILLA, BEDROCK_BDS -> null
        }

    val defaultPortForwardProtocol: PortForwardProtocol
        get() = when (this) {
            BEDROCK_BDS -> PortForwardProtocol.UDP
            BEDROCK_GEYSER -> PortForwardProtocol.BOTH
            else -> PortForwardProtocol.TCP
        }
}

@Serializable
enum class ServerStatus {
    STOPPED,
    STARTING,
    RUNNING,
    STOPPING,
    ERROR,
    STANDBY
}
