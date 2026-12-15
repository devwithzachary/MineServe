package com.devwithzachary.mineserve.model

/**
 * Target platform filter for changelog highlights and software credits.
 */
enum class ChangelogPlatform {
    ALL,
    ANDROID,
    LINUX,
    MACOS,
    WINDOWS;

    val isDesktop: Boolean
        get() = this == LINUX || this == MACOS || this == WINDOWS

    fun matches(target: ChangelogPlatform): Boolean {
        return this == ALL || target == ALL || this == target
    }
}

data class PlatformChangelogHighlight(
    val text: String,
    val platform: ChangelogPlatform = ChangelogPlatform.ALL
)

data class PlatformReleaseChangelog(
    val version: String,
    val date: String,
    val initialExpanded: Boolean = false,
    val highlights: List<PlatformChangelogHighlight>
)

data class FilteredReleaseChangelog(
    val version: String,
    val date: String,
    val initialExpanded: Boolean = false,
    val highlights: List<String>
)

enum class SharedCreditCategory(val label: String) {
    ALL("All"),
    SERVERS("Server Software"),
    SYSTEM("Runtime & System"),
    TUNNELING("Tunneling"),
    LIBRARIES("APIs & Libraries")
}

data class SharedSoftwareCredit(
    val name: String,
    val category: SharedCreditCategory,
    val description: String,
    val url: String,
    val license: String,
    val tag: String,
    val platform: ChangelogPlatform = ChangelogPlatform.ALL
)

data class SharedSupporter(
    val name: String,
    val tier: String
)

/**
 * Single source of truth for MineServe version numbers, platform-filtered changelogs,
 * open-source software credits, and project supporters across Android, Linux Desktop, and Web UI.
 */
object MineServeAboutData {
    /**
     * Unified release version shared across Android, Linux Desktop, and Web Remote Admin.
     * Always kept in lockstep with `versionName` in `app/build.gradle.kts`.
     */
    const val APP_VERSION = "2.0.2"
    const val VERSION_CODE = 22

    const val WEBSITE_URL = "https://mineserve.app"
    const val GITHUB_REPO_URL = "https://github.com/devwithzachary/MineServe"
    const val GITHUB_ISSUES_URL = "https://github.com/devwithzachary/MineServe/issues"
    const val GITHUB_RELEASES_URL = "https://github.com/devwithzachary/MineServe/releases"
    const val DISCORD_URL = "https://discord.gg/QdT9yCrKmV"
    const val PATREON_URL = "https://patreon.com/devwithzachary"
    const val BUYMEACOFFEE_URL = "https://www.buymeacoffee.com/devwithzachary"
    const val PRIVACY_URL = "https://mineserve.app/privacy.html"
    const val LICENSE_NAME = "GNU General Public License v3.0 (GPL-3.0)"

    val SUPPORTERS: List<SharedSupporter> = listOf(
        SharedSupporter(name = "Alen", tier = "Tinkerer (BuyMeACoffee)"),
        SharedSupporter(name = "Many Fun Adventures", tier = "Supporter (BuyMeACoffee)"),
        SharedSupporter(name = "Old PC Gunk (and stuff)", tier = "Supporter (Patreon)"),
        SharedSupporter(name = "ShoaffSquatch", tier = "Supporter (YouTube)"),
        SharedSupporter(name = "Swamp Gaming Network", tier = "Supporter (Patreon)"),
        SharedSupporter(name = "насэр Хорр", tier = "Supporter (Patreon)"),
        SharedSupporter(name = "Alcove Electronics Workshop", tier = "Tipper (YouTube)"),
        SharedSupporter(name = "Ian Scales", tier = "Tipper (YouTube)")
    )

    val SOFTWARE_CREDITS: List<SharedSoftwareCredit> = listOf(
        SharedSoftwareCredit(
            name = "PaperMC",
            category = SharedCreditCategory.SERVERS,
            description = "High-performance, secure Minecraft server engine designed for speed and extensive plugin API support.",
            url = "https://papermc.io",
            license = "GPL-3.0",
            tag = "Core Engine"
        ),
        SharedSoftwareCredit(
            name = "PurpurMC",
            category = SharedCreditCategory.SERVERS,
            description = "Drop-in replacement for Paper with extensive gameplay customization and performance optimizations.",
            url = "https://purpurmc.org",
            license = "MIT",
            tag = "Configurable"
        ),
        SharedSoftwareCredit(
            name = "Folia",
            category = SharedCreditCategory.SERVERS,
            description = "Regionized multithreading Minecraft server software by the PaperMC team for high player counts.",
            url = "https://papermc.io/software/folia",
            license = "GPL-3.0",
            tag = "Multithreaded"
        ),
        SharedSoftwareCredit(
            name = "Mojang Vanilla Server",
            category = SharedCreditCategory.SERVERS,
            description = "Official standalone Minecraft server software developed by Mojang Studios / Microsoft.",
            url = "https://www.minecraft.net",
            license = "Proprietary",
            tag = "Official"
        ),
        SharedSoftwareCredit(
            name = "FabricMC",
            category = SharedCreditCategory.SERVERS,
            description = "Lightweight, modular modding toolchain and server environment for fast snapshots and releases.",
            url = "https://fabricmc.net",
            license = "Apache-2.0",
            tag = "Modular Modding"
        ),
        SharedSoftwareCredit(
            name = "NeoForged",
            category = SharedCreditCategory.SERVERS,
            description = "Community-driven, modern modding API and server platform for modern Minecraft editions.",
            url = "https://neoforged.net",
            license = "LGPL-2.1",
            tag = "Modding Platform"
        ),
        SharedSoftwareCredit(
            name = "Minecraft Forge",
            category = SharedCreditCategory.SERVERS,
            description = "Classic modding API and server loader supporting historical and modern Minecraft mod ecosystems.",
            url = "https://files.minecraftforge.net",
            license = "LGPL-2.1",
            tag = "Legacy & Modern Mods"
        ),
        SharedSoftwareCredit(
            name = "Velocity & BungeeCord",
            category = SharedCreditCategory.SERVERS,
            description = "High-performance Minecraft proxy servers for linking multiple servers into a single network.",
            url = "https://papermc.io/software/velocity",
            license = "GPL-3.0 / BSD-3-Clause",
            tag = "Proxy Network"
        ),
        SharedSoftwareCredit(
            name = "GeyserMC & Floodgate",
            category = SharedCreditCategory.SERVERS,
            description = "Protocol translation proxy that lets Bedrock Edition players join Java Edition servers.",
            url = "https://geysermc.org",
            license = "MIT",
            tag = "Cross-Play"
        ),
        SharedSoftwareCredit(
            name = "Squaremap",
            category = SharedCreditCategory.SERVERS,
            description = "Lightweight 2D live web map for Minecraft servers with live player tracking and low resource usage.",
            url = "https://github.com/jpenilla/squaremap",
            license = "MIT",
            tag = "Live Web Map"
        ),
        SharedSoftwareCredit(
            name = "Adoptium Temurin OpenJDK",
            category = SharedCreditCategory.SYSTEM,
            description = "Open-source, TCK-certified OpenJDK 8, 17, 21, and 25 runtime binaries built by the Eclipse Adoptium Working Group.",
            url = "https://adoptium.net",
            license = "GPL-2.0-with-classpath-exception",
            tag = "Java Runtime"
        ),
        SharedSoftwareCredit(
            name = "Ubuntu Rootfs",
            category = SharedCreditCategory.SYSTEM,
            description = "Official Ubuntu base root filesystem providing the isolated Linux user-space container and APT package ecosystem.",
            url = "https://ubuntu.com",
            license = "Canonical",
            tag = "Linux Environment",
            platform = ChangelogPlatform.ANDROID
        ),
        SharedSoftwareCredit(
            name = "LinuxOnAndroid Project",
            category = SharedCreditCategory.SYSTEM,
            description = "PRoot virtualization engine, terminal emulator architecture, and Android compatibility foundation.",
            url = "https://github.com/devwithzachary/LinuxOnAndroid",
            license = "GPL-3.0",
            tag = "Virtualization Runtime",
            platform = ChangelogPlatform.ANDROID
        ),
        SharedSoftwareCredit(
            name = "PRoot",
            category = SharedCreditCategory.SYSTEM,
            description = "User-space implementation of chroot, mount --bind, and binfmt_misc without requiring root privileges.",
            url = "https://proot-me.github.io",
            license = "GPL-2.0",
            tag = "Rootless Sandbox",
            platform = ChangelogPlatform.ANDROID
        ),
        SharedSoftwareCredit(
            name = "bore (bore.pub)",
            category = SharedCreditCategory.TUNNELING,
            description = "Modern, simple TCP tunnel that exposes local Minecraft server ports to the Internet with zero configuration.",
            url = "https://github.com/ekzhang/bore",
            license = "MIT",
            tag = "TCP Tunnel"
        ),
        SharedSoftwareCredit(
            name = "Playit.gg",
            category = SharedCreditCategory.TUNNELING,
            description = "Global tunneling proxy network enabling persistent subdomains and zero-port-forwarding multiplayer.",
            url = "https://playit.gg",
            license = "MIT / AGPL-3.0",
            tag = "Global Proxy"
        ),
        SharedSoftwareCredit(
            name = "Modrinth",
            category = SharedCreditCategory.LIBRARIES,
            description = "Open-source community platform and public REST API for discovering and downloading Minecraft plugins and mods.",
            url = "https://modrinth.com",
            license = "AGPL-3.0",
            tag = "Plugin Directory"
        ),
        SharedSoftwareCredit(
            name = "Jetpack Compose & Compose Multiplatform",
            category = SharedCreditCategory.LIBRARIES,
            description = "Declarative UI framework by Google and JetBrains powering MineServe on Android and Linux Desktop.",
            url = "https://www.jetbrains.com/compose-multiplatform/",
            license = "Apache-2.0",
            tag = "UI Framework"
        ),
        SharedSoftwareCredit(
            name = "OkHttp",
            category = SharedCreditCategory.LIBRARIES,
            description = "HTTP and HTTP/2 client for Android and Java applications by Square.",
            url = "https://square.github.io/okhttp",
            license = "Apache-2.0",
            tag = "Networking"
        ),
        SharedSoftwareCredit(
            name = "Coil Compose",
            category = SharedCreditCategory.LIBRARIES,
            description = "Fast, lightweight image loading library for Android and Jetpack Compose.",
            url = "https://coil-kt.github.io/coil",
            license = "Apache-2.0",
            tag = "Image Loading",
            platform = ChangelogPlatform.ANDROID
        ),
        SharedSoftwareCredit(
            name = "KotlinX Coroutines & Serialization",
            category = SharedCreditCategory.LIBRARIES,
            description = "Asynchronous concurrency libraries and multiplatform JSON serialization for Kotlin by JetBrains.",
            url = "https://github.com/Kotlin",
            license = "Apache-2.0",
            tag = "Kotlin Ecosystem"
        )
    )

    val FULL_CHANGELOG_HISTORY: List<PlatformReleaseChangelog> = listOf(
        PlatformReleaseChangelog(
            version = "v2.0.2",
            date = "December 15, 2026",
            initialExpanded = true,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Fixed a crash when selecting and dragging text in the server console while log lines scroll or update.",
                    platform = ChangelogPlatform.ALL
                )
            )
        ),
        PlatformReleaseChangelog(
            version = "v2.0.1",
            date = "December 15, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Added an informed-consent confirmation dialog on F-Droid builds before downloading or reinstalling the external Ubuntu Linux runtime and OpenJDK packages, with equally prominent Decline and Download actions.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Added a Local Rootfs Import guide showing the detected device architecture, expected Ubuntu Base filename, official releases URL with one-tap copy, and archive requirements before opening the file picker.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Added full 32-bit ARM support with bundled native Playit.gg and Bore tunnel agents compiled from source, removing runtime Playit binary downloads on Android.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Renamed remaining \"Headless\" labels to \"Web-Only\" across the desktop app, web admin panel, service configs, and Linux installer while keeping existing command-line flags working.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Updated F-Droid builds to hide the Google Play rating button and note that F-Droid users receive app updates through F-Droid.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Updated core networking, image loading, serialization, and Google Play billing libraries across Android and desktop.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Fixed 32-bit ARM Android devices attempting to install incompatible 64-bit Bedrock emulation or allocate more memory than 32-bit processes support.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Fixed stale version wording in the What's New settings description and web admin placeholders.",
                    platform = ChangelogPlatform.ALL
                )
            )
        ),
        PlatformReleaseChangelog(
            version = "v2.0.0",
            date = "December 7, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Promoted macOS and Windows desktop builds from beta to stable releases alongside Android, Linux, Docker, and the web admin panel.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added persistent Headless Mode in desktop and web admin settings, live switching from desktop to headless without stopping running servers, a --gui override alongside --headless, and copyable background service setups for Linux, macOS, and Windows.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added pre-flight port conflict checks before starting a server across Android, desktop, and the web admin panel, offering a quick port change when a port is already in use.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added Bedrock Dedicated Server and Paper + Geyser UDP relay support for MineServe Cloud Pro with simultaneous Java TCP and Bedrock UDP tunneling, plus dual Java and Bedrock ports in the Share Server dialog.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added claimed MineServe Cloud domain management, including listing, releasing, and clearing claimed subdomains from account settings.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added upload validation for mods, plugins, and modpacks across Android, desktop, and the web admin panel to warn on mismatched server loaders, client-only mods, resource or shader packs, and datapacks.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added full cloud backup restore, download, and delete controls, all five scheduled task frequency modes, backup retention settings, and router port forwarding protocol selection on desktop and the web admin panel.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added player skin avatars in the Players tab and player action dialog, plus user password updates and access controls in web admin Users & Audit.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Updated the MineServe app icon to the Obsidian server-block mark across Android, desktop, the web admin panel, installers, and packaging, including Android monochrome and notification icons.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Rendered formatted Markdown and HTML descriptions with clickable links in Modrinth project details on desktop, unified desktop text inputs, and added native Linux file pickers.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Disabled native Bedrock Dedicated Server creation on macOS hosts where no macOS server binary is published, with guidance to use Paper + Geyser cross-play.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Fixed tunnel error reporting with detailed messages and one-click copy, Bedrock sharing tunnel options, World Import & Export visibility on desktop, web admin login, LAN IP detection, and Modrinth plugin search.",
                    platform = ChangelogPlatform.ALL
                )
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.9.1",
            date = "December 3, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Added offline editing for Whitelist, Operators, Banned Players, and Banned IPs on desktop and the web admin panel, plus Ban IP support on desktop.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added a build update checker and one-click updater for Paper, Purpur, Folia, Velocity, and GeyserMC on desktop.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added a crash log analyzer with one-click fixes and full-world Live Map render and cancel controls in the web admin panel.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added a player action dialog, QR server share modal, Modrinth project details modal, and local backup export on desktop and the web admin panel.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added console command history on desktop, Clear Console, slash command and player auto-complete with Tab completion, and a customizable console macro editor on desktop and the web admin panel.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added one-click file duplication, a syntax-highlighted code editor with Find & Replace, and opt-in automatic GitHub update checks on desktop and the web admin panel.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added Google Play subscription billing for MineServe Cloud Plus and Pro on Google Play Store builds.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Fixed online players not appearing in the Players tab across Java, Bedrock Dedicated Server, Geyser/Floodgate, Velocity, and BungeeCord servers, and fixed live player syncing and Viewer access in the web admin panel.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Fixed Windows updates risking existing server data by moving user servers and settings out of the Windows installation folder with automatic migration from older installs.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Fixed world and server .zip imports on desktop and the web admin panel failing to unwrap nested folders, replace old world files, or detect non-server archives clearly.",
                    platform = ChangelogPlatform.ALL
                )
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.9.0",
            date = "November 27, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Added beta builds for macOS (Apple Silicon and Intel) and Windows (x64) with both the desktop app and headless mode.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added scheduled tasks, idle sleep with auto-wake on ping, automatic tunnels and port forwarding, and Discord webhook alerts on desktop.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added chunk pre-generation, automatic GeyserMC setup, crash log quick-fixes, WebDAV backup sync, and Velocity/BungeeCord proxy routing on desktop.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added an optional Material You dynamic color toggle on Android 12 and newer.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Added per-server access controls for desktop panel users, custom server data and Java folder settings on desktop, and audit log CSV export.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Redesigned Android, desktop, and the web admin panel with a unified Material Design 3 look and dark and light themes.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Organized server management into six consistent tabs and simplified server creation into a two-step flow across every platform.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Updated the web admin panel with locally bundled fonts for offline LAN use, built-in dialogs, and a desktop-matched settings layout.",
                    platform = ChangelogPlatform.ALL
                )
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.8.1",
            date = "November 24, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Updated Google Play Store builds to hide external donation links and GitHub self-update prompts while keeping them on direct APK and F-Droid builds.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Fixed Bore and MineServe Cloud tunnels on Android 6 through 12, wired Keep Screen Awake on the console, and respected custom JVM flags.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Fixed Linux package executable permissions, desktop icons, clean server shutdown on quit, Playit.gg port detection, and Docker builds.",
                    platform = ChangelogPlatform.LINUX
                ),
                PlatformChangelogHighlight(
                    text = "Made the chunk pruner skip Minecraft 1.20.5+ compressed and external chunk files safely, and fixed Forge, NeoForge, and proxy searches on Modrinth.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Hardened file path checks, login rate limiting, and session revocation, and fixed web admin telemetry charts and cloud backup loading.",
                    platform = ChangelogPlatform.ALL
                )
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.8.0",
            date = "November 23, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Added a native Linux desktop app and headless server beta with system tray support, HiDPI scaling, portable OpenJDK downloads, firewall checks, and systemd setup.",
                    platform = ChangelogPlatform.LINUX
                ),
                PlatformChangelogHighlight(
                    text = "Added multi-user web admin accounts with Owner, Admin, Moderator, and Viewer roles, per-server access limits, session management, and CSV audit export.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added in-app 6-digit email sign-in for MineServe Cloud and regional currency pricing estimates on direct builds.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Re-weighted Android first-run setup stages so progress advances steadily during OpenJDK installation instead of stalling at 98%.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Added live console streaming, drag-and-drop file uploads, Java runtime management, in-place upgrades, and .zip imports in the web admin panel.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Added automatic disabling of client-only mods when importing .mrpack modpacks or booting modded servers.",
                    platform = ChangelogPlatform.ALL
                ),
                PlatformChangelogHighlight(
                    text = "Changed Squaremap's default port to 8081 to avoid colliding with the web panel and fixed web restart, Live Map uninstall refresh, and tunnel reconnect loops.",
                    platform = ChangelogPlatform.ALL
                )
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.7.0",
            date = "November 19, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Added optional MineServe Cloud integration for linking an account, reserving custom game and panel subdomains, and syncing cloud backups."),
                PlatformChangelogHighlight("Added an in-app diagnostics screen and web panel tool to capture redacted logs, run network self-tests, and export diagnostic .zip bundles."),
                PlatformChangelogHighlight(
                    text = "Updated initial rootfs and server JAR downloads to continue in the background and resume from partial downloads if interrupted.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Added an Android home screen widget, a Quick Settings tile, and configurable battery and temperature auto-stop safeguards.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight(
                    text = "Added a What's New screen on major updates with step-by-step guides to new features.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight("Added chunk pre-generation around spawn and a visual .mca region file inspector in the World tab and web panel."),
                PlatformChangelogHighlight("Updated the terminal view to reflow text lines cleanly across both phone screens and wide browser windows.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.6.1",
            date = "November 16, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Enabled R8 code shrinking and optimization for smaller release APKs and F-Droid packaging compliance.",
                    platform = ChangelogPlatform.ANDROID
                )
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.6.0",
            date = "November 12, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Added full feature parity to the web admin panel for server creation, player management, world tools, live maps, backups, mods, and tunnels."),
                PlatformChangelogHighlight("Added per-server Discord webhook alerts for server start, stop, crash, player join/leave events, and completed backups."),
                PlatformChangelogHighlight("Added Velocity and BungeeCord proxy support with multi-server routing and internal 127.0.0.1 backend binding."),
                PlatformChangelogHighlight("Added beta support for Mojang's official Bedrock Dedicated Server on Android."),
                PlatformChangelogHighlight("Fixed NeoForge 21.x servers being assigned Java 8 instead of Java 21 and added a manual Java version selector in Server Settings.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.5.1",
            date = "November 11, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Expanded supporter recognition on the Credits and About screens and added a direct Buy Me a Coffee link."),
                PlatformChangelogHighlight("Updated the About screen supporter list to wrap cleanly across rows on narrower screens.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.5.0",
            date = "October 29, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Added a built-in LAN web remote admin panel with live console, file editor, metrics, QR code sharing, and rate-limited login."),
                PlatformChangelogHighlight("Added automatic UPnP and NAT-PMP router port forwarding for direct connections without manual router configuration."),
                PlatformChangelogHighlight("Added F-Droid compliant cloud backup sync via Nextcloud, WebDAV, and Android Storage Access Framework folders."),
                PlatformChangelogHighlight("Added a one-tap Modrinth .mrpack modpack importer with client-only mod filtering and checksum checks."),
                PlatformChangelogHighlight("Added rolling TPS and MSPT telemetry charts, lag diagnostics, Aikar's JVM flag presets, and low-storage warnings."),
                PlatformChangelogHighlight("Improved EULA link wrapping in the server creation wizard and increased mod toggle switch contrast.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.4.2",
            date = "October 29, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight(
                    text = "Fixed OpenJDK installation failures and SELinux permission log spam under PRoot on x86_64 Android devices and emulators.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight("Updated initial setup to stream OpenJDK installation logs with retry controls and kept server console logs visible across startup errors."),
                PlatformChangelogHighlight("Updated the server creation wizard to choose default and maximum RAM limits based on total device memory.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.4.1",
            date = "October 20, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Updated the server creation wizard to require explicit acceptance of the Minecraft EULA and preserved existing eula.txt files on startup."),
                PlatformChangelogHighlight(
                    text = "Disabled Android automatic cloud backups for app data so server worlds and tunnel secrets are never backed up unencrypted.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight("Disabled automatic GitHub update checks at startup by default while keeping opt-in checks in App Settings."),
                PlatformChangelogHighlight("Pinned playit-agent and bore sources as git submodules and removed unofficial archive mirror fallbacks for F-Droid compliance.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.4.0",
            date = "October 2, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Moved Playit.gg and Bore tunneling agents to native host processes to reduce multiplayer latency and jitter."),
                PlatformChangelogHighlight("Added Minecraft Forge support (1.1 through 1.20+) and historical Vanilla versions down to 1.0 with automatic Java 8 mapping."),
                PlatformChangelogHighlight("Added in-app .zip extraction in the file manager with subfolder routing, optional cleanup, and batch file imports."),
                PlatformChangelogHighlight("Added visual management tables and a dedicated player management page with 3D avatars for whitelists, ops, and bans."),
                PlatformChangelogHighlight("Added dynamic RAM adjustment for existing servers and automatic port conflict warnings in the setup wizard.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.3.1",
            date = "September 17, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Fixed standby auto-wake port binding retries on shutdown and added Bedrock server list status responses while in standby."),
                PlatformChangelogHighlight("Added manual backup deletion and automatic retention limits for scheduled backup tasks."),
                PlatformChangelogHighlight("Added full-world map rendering across Overworld, Nether, and End dimensions in Live Map."),
                PlatformChangelogHighlight("Fixed WebView memory leaks when leaving Live Map, prevented leaked network connections, and improved Android 6.0 compatibility.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.3.0",
            date = "September 10, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Added smart idle auto-shutdown and auto-wake on player ping for both Java and Bedrock servers."),
                PlatformChangelogHighlight("Added an Automation tab with scheduled backups, restarts, and announcements using interval, daily, weekly, or cron schedules."),
                PlatformChangelogHighlight("Added customizable console quick-command macros, slash-command auto-completion, and command history navigation."),
                PlatformChangelogHighlight("Added one-tap Paper and Purpur build updates and in-place Minecraft version upgrades with automatic safety backups."),
                PlatformChangelogHighlight("Added .zip and .mcworld world import/export, one-tap Nether and End resets, chunk pruning, and embedded Squaremap live maps.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.2.0",
            date = "September 2, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Added an in-app file explorer and syntax-highlighted config editor with line numbers and search and replace."),
                PlatformChangelogHighlight("Added a crash log analyzer that detects common startup errors and offers one-tap fixes."),
                PlatformChangelogHighlight("Added live TPS, MSPT, and overload diagnostics in the Performance tab and synced server console timestamps to local device time."),
                PlatformChangelogHighlight("Fixed Playit.gg public tunnel address detection and claim banner dismissal.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.1.0",
            date = "August 28, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Added public multiplayer tunneling with both instant bore.pub tunnels and persistent Playit.gg tunnels."),
                PlatformChangelogHighlight("Added server sharing via QR codes, Bedrock one-tap deep links, and formatted share-sheet invites."),
                PlatformChangelogHighlight("Added scrollable terminal history with word selection, drag handles, copy, and share actions."),
                PlatformChangelogHighlight("Added optional GitHub release update checking in App Settings and supporter recognition on Credits and About.")
            )
        ),
        PlatformReleaseChangelog(
            version = "v1.0.0",
            date = "August 26, 2026",
            initialExpanded = false,
            highlights = listOf(
                PlatformChangelogHighlight("Initial release supporting Paper, Purpur, Folia, Fabric, NeoForge, Vanilla, and Bedrock cross-play via GeyserMC."),
                PlatformChangelogHighlight(
                    text = "Runs 100% rootless on Android using PRoot and an Ubuntu 24.04 container.",
                    platform = ChangelogPlatform.ANDROID
                ),
                PlatformChangelogHighlight("Added automatic OpenJDK 8, 17, 21, and 25 installation per server version."),
                PlatformChangelogHighlight("Added Modrinth plugin and mod search with one-tap installation and custom .jar file import."),
                PlatformChangelogHighlight("Added a live colored terminal console, CPU/RAM/disk performance metrics, visual server.properties editing, and .zip backups.")
            )
        )
    )

    fun getChangelogForPlatform(platform: ChangelogPlatform): List<FilteredReleaseChangelog> {
        val entries = if (platform.isDesktop) {
            // Desktop & Headless launched in v1.8.0; omit pre-1.8.0 Android-only releases
            FULL_CHANGELOG_HISTORY.takeWhile { it.version != "v1.7.0" }
        } else {
            FULL_CHANGELOG_HISTORY
        }
        return entries.mapNotNull { release ->
            val matching = release.highlights
                .filter { it.platform.matches(platform) }
                .map { it.text }
            if (matching.isEmpty()) {
                null
            } else {
                FilteredReleaseChangelog(
                    version = release.version,
                    date = release.date,
                    initialExpanded = release.initialExpanded,
                    highlights = matching
                )
            }
        }
    }

    fun getCreditsForPlatform(
        platform: ChangelogPlatform,
        category: SharedCreditCategory = SharedCreditCategory.ALL
    ): List<SharedSoftwareCredit> {
        return SOFTWARE_CREDITS.filter { credit ->
            credit.platform.matches(platform) &&
                (category == SharedCreditCategory.ALL || credit.category == category)
        }
    }
}
