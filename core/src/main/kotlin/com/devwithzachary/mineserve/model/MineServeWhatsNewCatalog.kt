package com.devwithzachary.mineserve.model

data class SharedWhatsNewFeature(
    val badge: String,
    val title: String,
    val summary: String,
    val stepsToFind: List<String>,
    val iconKey: String,
    val platform: ChangelogPlatform = ChangelogPlatform.ALL
)

data class SharedWhatsNewRelease(
    val majorVersion: String,
    val displayVersion: String,
    val headline: String,
    val subtitle: String,
    val features: List<SharedWhatsNewFeature>
)

/**
 * Single source of truth for the "What's New" major release feature guide across
 * Android, Linux Desktop, and the Web Remote Admin UI.
 */
object MineServeWhatsNewCatalog {
    const val CURRENT_MAJOR_VERSION = "2.0"
    const val CURRENT_DISPLAY_VERSION = "v2.0"

    private val ALL_FEATURES_2_0 = listOf(
        SharedWhatsNewFeature(
            badge = "Cloud Pro",
            title = "Bedrock & Geyser UDP Tunnels",
            summary = "MineServe Cloud Pro now relays Bedrock Dedicated Server and Paper + Geyser UDP traffic alongside Java TCP tunnels, and the Share Server dialog displays both Java and Bedrock ports for cross-play servers.",
            stepsToFind = listOf(
                "Open a Bedrock or Paper + Geyser server, sign in to MineServe Cloud Pro, and start your Cloud tunnel.",
                "Click Share in the server header to copy or scan separate Java and Bedrock connection addresses."
            ),
            iconKey = "cloud",
            platform = ChangelogPlatform.ALL
        ),
        SharedWhatsNewFeature(
            badge = "Startup Safety",
            title = "Pre-Flight Port Conflict Checks",
            summary = "MineServe now checks for port conflicts with other active servers or host processes before launching a server across Android, desktop, and the web admin panel, offering a free port switch right in the warning dialog.",
            stepsToFind = listOf(
                "Click Start on any server whose port is already in use to see which server or process holds the port.",
                "Choose Switch to Free Port to update server.properties and start cleanly, or override and start anyway."
            ),
            iconKey = "security",
            platform = ChangelogPlatform.ALL
        ),
        SharedWhatsNewFeature(
            badge = "Content Safety",
            title = "Mod, Plugin & Modpack Upload Checks",
            summary = "Uploaded .jar, .zip, and .mrpack files are now checked across Android, desktop, and the web admin panel to warn on mismatched server loaders, client-only mods, resource or shader packs, and datapacks before installing.",
            stepsToFind = listOf(
                "Open a server's Content tab and upload a mod, plugin, or modpack file.",
                "Review any loader or client-only warning before confirming installation."
            ),
            iconKey = "mods",
            platform = ChangelogPlatform.ALL
        ),
        SharedWhatsNewFeature(
            badge = "Always-On Hosting",
            title = "Persistent Headless Mode & Service Setup",
            summary = "Desktop hosts now support a persistent Headless Mode toggle, live switching from the desktop window to headless mode without stopping running servers, --headless and --gui CLI flags, and copyable background service configs for Linux, macOS, and Windows.",
            stepsToFind = listOf(
                "Open App Settings -> Appearance & Web on Desktop or App Settings in the Web Admin panel to toggle Headless Mode.",
                "Use Switch to Headless Now to close the window while keeping servers and the web panel running, or copy the OS service setup."
            ),
            iconKey = "desktop",
            platform = ChangelogPlatform.ALL
        ),
        SharedWhatsNewFeature(
            badge = "Desktop & WebUI",
            title = "Cloud Backups, Full Schedules & Port Protocols",
            summary = "Desktop and the web admin panel now include cloud backup restore, download, and delete controls, all five scheduled task modes (interval, daily, every X days, weekly, and custom cron), backup retention limits, and TCP, UDP, or Both router port forwarding selection.",
            stepsToFind = listOf(
                "Open Management -> Backups to manage Cloud Backups or set backup retention, or Management -> Automation for all five schedule types.",
                "Open Management -> Settings on Desktop to choose TCP, UDP, or Both for UPnP or NAT-PMP port forwarding."
            ),
            iconKey = "web",
            platform = ChangelogPlatform.ALL
        )
    )

    fun getForPlatform(platform: ChangelogPlatform): SharedWhatsNewRelease {
        return SharedWhatsNewRelease(
            majorVersion = CURRENT_MAJOR_VERSION,
            displayVersion = CURRENT_DISPLAY_VERSION,
            headline = "What's New in MineServe 2.0",
            subtitle = "Here are the main additions in this update and where to find them.",
            features = ALL_FEATURES_2_0.filter { it.platform.matches(platform) }
        )
    }
}
