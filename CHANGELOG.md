# Changelog

All notable changes to the MineServe project will be documented in this file.

## [2.0.2] - 2026-12-15

### What's Fixed
- Fixed a crash when selecting and dragging text in the server console while log lines scroll or update.

## [2.0.1] - 2026-12-15

### What's New
- Added an informed-consent confirmation dialog on F-Droid builds before downloading or reinstalling the external Ubuntu Linux runtime and OpenJDK packages, with equally prominent Decline and Download actions.
- Added a Local Rootfs Import guide showing the detected device architecture, expected Ubuntu Base filename, official releases URL with one-tap copy, and archive requirements before opening the file picker.
- Added full 32-bit ARM support with bundled native Playit.gg and Bore tunnel agents compiled from source, removing runtime Playit binary downloads on Android.

### What's Changed
- Renamed remaining "Headless" labels to "Web-Only" across the desktop app, web admin panel, service configs, and Linux installer while keeping existing command-line flags working.
- Updated F-Droid builds to hide the Google Play rating button and note that F-Droid users receive app updates through F-Droid.
- Updated core networking, image loading, serialization, and Google Play billing libraries across Android and desktop.

### What's Fixed
- Fixed 32-bit ARM Android devices attempting to install incompatible 64-bit Bedrock emulation or allocate more memory than 32-bit processes support.
- Fixed stale version wording in the What's New settings description and web admin placeholders.

## [2.0.0] - 2026-12-07

### What's New
- Promoted macOS and Windows desktop builds from beta to stable releases alongside Android, Linux, Docker, and the web admin panel.
- Added persistent Headless Mode in desktop and web admin settings, live switching from desktop to headless without stopping running servers, a `--gui` override alongside `--headless`, and copyable background service setups for Linux, macOS, and Windows.
- Added pre-flight port conflict checks before starting a server across Android, desktop, and the web admin panel, offering a quick port change when a port is already in use.
- Added Bedrock Dedicated Server and Paper + Geyser UDP relay support for MineServe Cloud Pro with simultaneous Java TCP and Bedrock UDP tunneling, plus dual Java and Bedrock ports in the Share Server dialog.
- Added claimed MineServe Cloud domain management, including listing, releasing, and clearing claimed subdomains from account settings.
- Added upload validation for mods, plugins, and modpacks across Android, desktop, and the web admin panel to warn on mismatched server loaders, client-only mods, resource or shader packs, and datapacks.
- Added full cloud backup restore, download, and delete controls, all five scheduled task frequency modes, backup retention settings, and router port forwarding protocol selection on desktop and the web admin panel.
- Added player skin avatars in the Players tab and player action dialog, plus user password updates and access controls in web admin Users & Audit.

### What's Changed
- Updated the MineServe app icon to the Obsidian server-block mark across Android, desktop, the web admin panel, installers, and packaging, including Android monochrome and notification icons.
- Rendered formatted Markdown and HTML descriptions with clickable links in Modrinth project details on desktop.
- Unified desktop text inputs to match button heights and improved compact window layout alignment across modals, dialogs, and server tabs.
- Used native Linux desktop file and folder pickers instead of Swing fallback dialogs when browsing for archives or folders.
- Disabled native Bedrock Dedicated Server creation on macOS hosts where no macOS server binary is published, with guidance to use Paper + Geyser cross-play.

### What's Fixed
- Fixed tunnel error reporting to show detailed relay failure messages with one-click copy support across Android, desktop, and the web admin panel.
- Fixed Bedrock server sharing showing unsupported non-Cloud tunnel options when a Bedrock server uses a tunnel provider that cannot relay UDP traffic.
- Fixed the World Import & Export and Chunk Pruner sections disappearing on the desktop World & Map tab.
- Fixed the web admin login form clearing the password field without signing in, desktop LAN IP detection picking virtual adapter addresses, and Modrinth plugin searches on Paper + Geyser servers.

## [1.9.1] - 2026-12-03

### What's New
- Added offline editing for Whitelist, Operators, Banned Players, and Banned IPs on desktop and the web admin panel, plus Ban IP support on desktop.
- Added a build update checker and one-click updater for Paper, Purpur, Folia, Velocity, and GeyserMC on desktop.
- Added a crash log analyzer with one-click fixes in the web admin panel.
- Added full-world Live Map render and cancel controls for the Overworld, Nether, and The End in the web admin panel.
- Added a player action dialog to change gamemode, teleport, give items, kick, or ban players with a custom reason on desktop and the web admin panel.
- Added a server share modal with a scannable QR code, Java and Bedrock addresses, one-tap Bedrock join link, and copyable invite text on desktop and the web admin panel.
- Added a Modrinth project details modal with full descriptions, supported versions, and project links on desktop and the web admin panel.
- Added a save dialog to export local backup `.zip` files directly from desktop.
- Added console command history (Up and Down arrows) on desktop, plus a Clear Console button on desktop and the web admin panel.
- Added slash command and online player auto-complete with Tab completion and a customizable console macro editor on desktop and the web admin panel.
- Added one-click file duplication and a syntax-highlighted code editor with line numbers and Find & Replace on desktop and the web admin panel.
- Added opt-in automatic GitHub update checks and an update prompt on desktop and the web admin panel.
- Added Google Play subscription billing for MineServe Cloud Plus and Pro on Google Play Store builds while keeping F-Droid and GitHub builds 100% open source.

### What's Changed
- Improved Android release shrinking and code optimization while preserving full local server compatibility.

### What's Fixed
- Fixed online players not appearing in the Players tab across Java, Bedrock Dedicated Server, Geyser/Floodgate, Velocity, and BungeeCord servers, and fixed live player list syncing and Viewer access in the web admin panel.
- Fixed Windows updates risking existing server data by moving user servers and settings out of the Windows installation folder with automatic migration from older installs.
- Fixed world and server `.zip` imports on desktop and the web admin panel failing to unwrap nested folders, replace old world files, or detect non-server archives clearly.

## [1.9.0] - 2026-11-27

### What's New
- Added beta builds for macOS (Apple Silicon and Intel) and Windows (x64) with both the desktop app and headless mode, available as native installers or portable archives.
- Added scheduled tasks on desktop for automatic backups, restarts, broadcasts, and custom commands.
- Added idle sleep and auto-wake on ping on desktop so empty servers shut down automatically and wake up when a player joins.
- Added automatic tunnels, router port forwarding, Discord webhook notifications, and MineServe Cloud web panel relays on desktop.
- Added chunk pre-generation, automatic GeyserMC setup for Bedrock cross-play, and a crash log analyzer with one-click fixes on desktop.
- Added WebDAV backup sync and a built-in Velocity and BungeeCord proxy route editor on desktop.
- Added an optional Material You dynamic color toggle on Android 12 and newer.
- Added per-server access controls when creating panel users on desktop, plus CSV export for the audit log on Android and desktop.
- Added settings to choose custom folders for server data and Java runtimes on desktop and the web panel.

### What's Changed
- Redesigned the Android app, desktop app, and web admin panel with a unified Material Design 3 look, updated fonts, and both dark and light themes.
- Organized server management across every platform into six consistent tabs: Console, Performance, Players, Content, World & Map, and Management.
- Simplified server creation across Android, desktop, and the web panel into a single two-step flow.
- Updated the web admin panel to bundle its fonts locally for offline LAN use, replace browser popups with built-in dialogs, and match the desktop app's settings layout.

## [1.8.1] - 2026-11-24

### What's Changed
- Updated Android Google Play Store builds to hide external donation links and GitHub self-update prompts while keeping them available on direct APK and F-Droid builds.
- Updated Linux packages and Docker builds so headless containers no longer require an Android SDK and Linux binaries install with executable permissions and desktop icons.
- Updated the desktop app to shut down running servers cleanly when quitting or receiving a stop signal and to keep UI refreshes responsive in the background.

### What's Fixed
- Fixed Bore and MineServe Cloud tunnels crashing on Android 6 through 12.
- Fixed the Keep Screen Awake toggle on the Android console tab and kept the foreground service running while the web admin panel is active.
- Fixed custom JVM flags being ignored on Android server launches.
- Fixed Playit.gg public port detection and password reset reloading on running Linux headless servers.
- Fixed the chunk pruner so it safely skips newer Minecraft 1.20.5+ compressed and external chunk files instead of deleting valid world data.
- Fixed Forge vs. NeoForge and proxy filtering when searching Modrinth.
- Fixed web admin telemetry chart fills, cloud backup loading when no local backups exist, and Live Map tile loading when panning quickly.
- Fixed file path validation, per-username login rate limiting, and active session revocation across Android and Linux web admin servers.

## [1.8.0] - 2026-11-23

### What's New
- Added native Linux Desktop GUI and headless server beta support, including system tray integration, HiDPI scaling, portable OpenJDK downloads, firewall detection, and systemd service setup.
- Added multi-user accounts with Owner, Admin, Moderator, and Viewer roles, per-server access scoping, session revocation, password changes, and a searchable audit log with CSV export.
- Added real-time console streaming, drag-and-drop file uploads, Java runtime management, in-place server version upgrades, and `.zip` server imports in the web admin panel.
- Added in-app 6-digit email code sign-in for MineServe Cloud and regional currency pricing estimates on direct builds.
- Added automatic detection and disabling of client-only mods when importing `.mrpack` modpacks or starting modded servers.

### What's Changed
- Changed the default Squaremap live map port from `8080` to `8081` so it does not collide with the web admin panel.
- Re-weighted first-run Android setup progress across download, extraction, and OpenJDK installation stages so the progress bar updates smoothly instead of stalling at 98%.

### What's Fixed
- Fixed clicking Restart in the web admin panel only stopping the server instead of starting it back up.
- Fixed the Live Map tab continuing to show an installed state after uninstalling Squaremap.
- Fixed MineServe Cloud tunnels reconnecting unnecessarily on server startup or looping indefinitely when reclaiming a relay port.
- Fixed web admin login rate limiting behind reverse proxies so one failed login no longer locks out other users.

## [1.7.0] - 2026-11-19

### What's New
- Added optional MineServe Cloud integration for linking an account, reserving custom game and web panel subdomains, and syncing encrypted cloud backups.
- Added an in-app diagnostics screen and web panel tool to capture redacted logs, run network and tunnel self-tests, and export diagnostic `.zip` bundles.
- Added chunk pre-generation around spawn and a visual `.mca` region file inspector in the World tab and web admin panel.
- Added an Android home screen widget and Quick Settings tile to check status and start or stop your primary server with one tap.
- Added configurable low-battery and high-temperature auto-stop safeguards on Android.
- Added a What's New screen on major updates with step-by-step guides to new features.

### What's Changed
- Updated initial Ubuntu rootfs and server JAR downloads to stay active in the background and resume from partial `.part` files if interrupted.
- Updated the terminal view to reflow text lines cleanly across both phone screens and wide browser windows.

## [1.6.1] - 2026-11-16

### What's Changed
- Enabled R8 code shrinking and optimization for smaller release APKs and F-Droid build compliance.

## [1.6.0] - 2026-11-12

### What's New
- Added full feature parity to the web admin panel, including server creation and deletion, player management, world import/export, chunk pruning, Squaremap live map, backups, Modrinth search, `.mrpack` imports, and tunnel controls.
- Added per-server Discord webhook notifications for server start, stop, crash, player join/leave events, and completed backups without requiring plugins.
- Added Velocity and BungeeCord proxy server support with multi-server routing and internal `127.0.0.1` backend binding.
- Added beta support for Mojang's official Bedrock Dedicated Server on Android.
- Added a manual Java version selector (Java 8, 17, 21, and 25) in Server Settings.

### What's Fixed
- Fixed NeoForge 21.x servers being assigned Java 8 instead of Java 21 on startup.

## [1.5.1] - 2026-11-11

### What's Changed
- Expanded project supporter recognition on the Credits and About screens and added a direct Buy Me a Coffee link.
- Updated the About screen supporter list to wrap cleanly across rows on narrower screens.

## [1.5.0] - 2026-10-29

### What's New
- Added a built-in LAN web remote admin panel with live console, file editor, performance metrics, QR code sharing, and rate-limited login security.
- Added automatic UPnP and NAT-PMP router port forwarding so players can connect directly without manual router setup.
- Added F-Droid compliant cloud backup sync via Nextcloud, WebDAV, and Android Storage Access Framework folders.
- Added a one-tap Modrinth `.mrpack` modpack importer with automatic client-side mod filtering and checksum verification.
- Added live rolling TPS and MSPT charts, lag diagnostics, Aikar's JVM flag presets, and low-storage warnings.

### What's Fixed
- Fixed the EULA link wrapping on narrow screens in the server creation wizard and improved mod toggle switch contrast.

## [1.4.2] - 2026-10-29

### What's Changed
- Updated initial Android setup to stay on the setup screen while OpenJDK 21 installs and show detailed error logs with retry controls if setup fails.
- Updated the server creation wizard to choose default and maximum RAM limits based on total device memory.

### What's Fixed
- Fixed `apt-get` and `dpkg` installation failures and SELinux permission log spam under PRoot on `x86_64` Android emulators and devices.
- Fixed server console logs disappearing across startup errors so pre-launch diagnostic messages stay visible.

## [1.4.1] - 2026-10-20

### What's Changed
- Updated the server creation wizard to require explicit acceptance of the Minecraft EULA before creating a server, and stopped overwriting existing `eula.txt` files on startup.
- Disabled Android automatic cloud backups for app data so server worlds and tunnel secrets are never uploaded unencrypted.
- Disabled automatic GitHub update checks at startup by default while keeping manual and opt-in checks available in Settings.
- Pinned upstream `playit-agent` and `bore` Rust sources as git submodules and dropped unofficial Mojang archive mirror fallbacks for F-Droid compliance.

## [1.4.0] - 2026-10-02

### What's New
- Added support for Minecraft Forge servers (1.1 through 1.20+) and historical Vanilla releases down to 1.0 with automatic Java 8 mapping.
- Added in-app `.zip` extraction in the file manager with subfolder routing, optional archive cleanup, and multi-file batch import.
- Added visual management tables and a dedicated player management page with 3D player avatars for whitelists, operators, and bans.
- Added dynamic RAM reallocation for existing servers and automatic port conflict warnings in the setup wizard.

### What's Changed
- Moved Playit.gg and Bore tunneling agents to run directly as native Android processes, reducing multiplayer latency and jitter.

### What's Fixed
- Fixed NeoForge version upgrades leaving older server JAR files behind.
- Fixed boolean parsing in `server.properties` and native memory cleanup if process launch fails.

## [1.3.1] - 2026-09-17

### What's New
- Added manual backup deletion and automatic backup retention limits for scheduled backup tasks.
- Added full-world map rendering across Overworld, Nether, and End dimensions in Live Map.

### What's Changed
- Reduced horizontal margins across cards for more readable layouts on mobile screens and clarified CPU load as single-core load.

### What's Fixed
- Fixed standby auto-wake port binding retries on shutdown and added Bedrock server list status responses while in standby.
- Fixed WebView memory leaks when leaving the Live Map tab and prevented leaked network connections during API requests.
- Fixed non-default ports briefly reverting on the wizard review step and improved compatibility down to Android 6.0.

## [1.3.0] - 2026-09-10

### What's New
- Added smart idle auto-shutdown and auto-wake on player ping for both Java and Bedrock servers.
- Added an Automation tab with scheduled backups, restarts, and announcements using interval, daily, weekly, or custom cron schedules.
- Added customizable console quick-command macros, slash-command auto-completion, and command history navigation.
- Added one-tap Paper and Purpur build updates and in-place Minecraft version upgrades with automatic pre-upgrade backups.
- Added `.zip` and `.mcworld` world import/export, one-tap Nether and End resets, chunk pruning, and embedded Squaremap live maps.

### What's Changed
- Formatted dashboard RAM usage above 1,000 MB in GB so server cards stay compact without wrapping.

## [1.2.0] - 2026-09-02

### What's New
- Added an in-app file explorer and syntax-highlighted config editor with line numbers and search and replace.
- Added a crash log analyzer that detects common startup errors and offers one-tap fixes.
- Added live TPS, MSPT, and overload diagnostics in the Performance tab and synced server console timestamps to local device time.
- Added system back-gesture navigation across all app screens.

### What's Fixed
- Fixed Playit.gg public tunnel address detection and claim banner dismissal.

## [1.1.0] - 2026-08-28

### What's New
- Added public multiplayer tunneling with both instant `bore.pub` tunnels and persistent Playit.gg tunnels.
- Added server sharing via QR codes, Bedrock one-tap `minecraft://` deep links, and formatted share-sheet invites.
- Added scrollable terminal history with word selection, drag handles, copy, and share actions.
- Added optional GitHub release update checking in App Settings.

### What's Fixed
- Fixed false error messages when turning off public tunneling cleanly.

## [1.0.0] - 2026-08-26

### What's New
- Initial release of MineServe for rootless Android devices using PRoot and an Ubuntu 24.04 container.
- Added a 4-step server creation wizard supporting Paper, Purpur, Folia, Fabric, NeoForge, Vanilla, and Bedrock cross-play via GeyserMC.
- Added automatic OpenJDK 8, 17, 21, and 25 installation per server version.
- Added Modrinth plugin and mod search with one-tap installation and custom `.jar` file import.
- Added a live colored terminal console, CPU/RAM/disk performance metrics, foreground service persistence, visual `server.properties` editing, and world/full `.zip` backups.
