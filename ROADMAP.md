# MineServe Project Roadmap

This roadmap outlines what has shipped so far and what is planned next for **MineServe** across **Android**, **Linux**, **macOS**, **Windows**, and **Docker**.

---

## Release Schedule

| Version | Focus | Target | Status |
| :--- | :--- | :--- | :--- |
| **v1.0.0 - v1.8.1** | Rootless Android host, web admin, RBAC, MineServe Cloud, Linux beta | Aug - Nov 2026 | **Shipped** |
| **v1.9.0** | Stable Linux, macOS and Windows betas, Material Design 3 redesign | Nov 2026 | **Shipped** |
| **v1.9.1** | Desktop and WebUI feature parity, player detection fixes, automated test hardening | Nov 2026 | **In Progress** |
| **v2.0.0** | Stable Kotlin Multiplatform release across Android, Linux, macOS, and Windows | Dec 2026 | **Target Milestone** |
| **v2.1.0+** | Autonomous watchdog, multi-device clustering, bare-metal Android, multi-game | 2027 | **Exploration** |

---

## Shipped Milestones

- **v1.0.0 - v1.4.2 (Rootless Android Foundation)**: Added PRoot Ubuntu runtime, OpenJDK 8/17/21/25 management, 11 server and proxy engines, Modrinth plugin/mod search, crash log analyzer, live TPS/MSPT metrics, native `bore` and `playit-agent` tunneling, and `.zip` backups.
- **v1.5.0 - v1.6.1 (Web Admin, Backups & Proxies)**: Added the built-in LAN web admin panel, UPnP/NAT-PMP router port forwarding, WebDAV and Nextcloud backup sync, `.mrpack` modpack import, Discord webhook notifications, Velocity/BungeeCord routing, Bedrock Dedicated Server beta, and R8 APK optimization.
- **v1.7.0 - v1.8.1 (Cloud, Linux Beta & Multi-User RBAC)**: Added optional MineServe Cloud tunnels and encrypted R2 backups, in-app redacted diagnostics, chunk pre-generation, Android widget and Quick Settings tile, Linux desktop GUI and headless mode, multi-user RBAC with CSV audit export, and Debian/Fedora/Arch/Docker packages.
- **v1.9.0 (Multi-Platform Desktop Betas & Material Design 3)**: Graduated Linux to stable, added macOS (Apple Silicon and Intel) and Windows (x64) desktop and headless betas, brought full automation/backup/proxy parity to desktop, and unified Android, desktop, and web admin under Material Design 3.

---

## Version 1.9.1: Cross-Platform Parity & Release Polish

- Bring desktop and WebUI parity for offline player list editing, upstream build updates, crash log quick-fixes, full-world Live Map rendering, player action dialogs, QR server sharing, Modrinth details, console history/auto-complete/macros, file duplication, syntax-highlighted code editing, and opt-in GitHub update checks.
- Centralize console log event parsing across Java, Bedrock, Geyser, Velocity, and BungeeCord so online players sync reliably in the Players tab and WebUI.
- Harden automated unit and integration tests across `:core`, `:designsystem`, `:desktop`, and `:app`, and complete F-Droid store alignment.

---

## Version 2.0.0: Stable Kotlin Multiplatform Release

The `2.0.0` milestone finishes moving shared UI and business logic into Kotlin Multiplatform and promotes macOS and Windows from Beta to Stable alongside Android and Linux.

### Unified Desktop & Mobile Experience
- Share UI components and core logic across Android, Linux, macOS, and Windows alongside the embedded web admin panel.
- Keep full feature parity across every platform for server engines, Java runtimes, Modrinth content, UPnP/NAT-PMP, Bore and Playit tunnels, cloud backups, and scheduled tasks.
- Support a clean headless mode toggle and `--headless` CLI flag across Linux, macOS, and Windows for always-on hosting.

### Official Code Signing & Package Managers
- **macOS Signing & Homebrew**: Sign and notarize macOS `.dmg` builds with an Apple Developer ID and publish a Homebrew Cask tap (`brew install --cask mineserve`).
- **Windows Signing**: Sign Windows `.msi` and `.exe` installers via the SignPath Foundation open-source signing program so SmartScreen warnings are resolved.
- **Arch User Repository (`mineserve-bin`)**: Publish automated `PKGBUILD` updates to the AUR once new AUR account registrations reopen.

---

## Version 2.1.0+: Long-Term Exploration

- **Autonomous Watchdog**: Detect runaway entity farms or redstone lag spikes automatically and repair corrupted `.mca` region headers on crash.
- **Multi-Device Clustering**: Split dimensions or Velocity/BungeeCord backend servers across multiple devices on the same local network.
- **WebRTC P2P Hole-Punching**: Direct peer-to-peer multiplayer across CGNAT and mobile networks without relay servers.
- **Bare-Metal Android Bionic Runtimes**: Run OpenJDK compiled directly for Android Bionic without PRoot syscall overhead.
- **Additional Dedicated Game Servers**: Extend process management, backups, and tunneling to games such as Terraria and Mindustry.

---

## Community Feedback

- **GitHub Discussions**: [github.com/devwithzachary/MineServe/discussions](https://github.com/devwithzachary/MineServe/discussions)
- **Issue Tracker**: [github.com/devwithzachary/MineServe/issues](https://github.com/devwithzachary/MineServe/issues)
- **Discord**: [discord.gg/QdT9yCrKmV](https://discord.gg/QdT9yCrKmV)
