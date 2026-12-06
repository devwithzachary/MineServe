# MineServe Project Roadmap

This roadmap outlines what has shipped so far and what is planned next for **MineServe** across **Android**, **Linux**, **macOS**, **Windows**, and **Docker**.

---

## Release Schedule

| Version | Focus | Target | Status |
| :--- | :--- | :--- | :--- |
| **v1.0.0 - v1.8.1** | Rootless Android host, web admin, RBAC, MineServe Cloud, Linux beta | Aug - Nov 2026 | **Shipped** |
| **v1.9.0** | Stable Linux, macOS and Windows betas, Material Design 3 redesign | Nov 2026 | **Shipped** |
| **v1.9.1** | Desktop and WebUI feature parity, Google Play Cloud billing, Windows upgrade & zip import fixes | Dec 2026 | **Shipped** |
| **v2.0.0** | Stable KMP release, new icon, port checks, Pro UDP relays, upload checks | Dec 2026 | **In Beta (v2.0.0-BETA)** |
| **v2.1.0** | Server presets, plugin/mod updater, datapacks/schematics, CurseForge & Hangar | 2027 | **Planned** |
| **v2.2.0** | Remote Fleet control, 1-click R2 resource packs, S3-compatible backups | 2027 | **Planned** |
| **v2.3.0** | Two-way Discord bot control, autonomous lag watchdog & region repair | 2027 | **Planned** |
| **v2.4.0** | iOS Remote Companion app (KMP) & WebRTC P2P hole-punching | 2027 | **Planned** |
| **v2.5.0** | Multi-device LAN clustering & bare-metal Android Bionic runtimes | 2027 | **Planned** |
| **v2.6.0+** | Managed Hosting 1-tap migration, Windows & macOS code signing | Demand-Driven | **Exploration** |

---

## Shipped Milestones

- **v1.0.0 - v1.4.2 (Rootless Android Foundation)**: Added PRoot Ubuntu runtime, OpenJDK 8/17/21/25 management, 11 server and proxy engines, Modrinth plugin/mod search, crash log analyzer, live TPS/MSPT metrics, native `bore` and `playit-agent` tunneling, and `.zip` backups.
- **v1.5.0 - v1.6.1 (Web Admin, Backups & Proxies)**: Added the built-in LAN web admin panel, UPnP/NAT-PMP router port forwarding, WebDAV and Nextcloud backup sync, `.mrpack` modpack import, Discord webhook notifications, Velocity/BungeeCord routing, Bedrock Dedicated Server beta, and R8 APK optimization.
- **v1.7.0 - v1.8.1 (Cloud, Linux Beta & Multi-User RBAC)**: Added optional MineServe Cloud tunnels and encrypted R2 backups, in-app redacted diagnostics, chunk pre-generation, Android widget and Quick Settings tile, Linux desktop GUI and headless mode, multi-user RBAC with CSV audit export, and Debian/Fedora/Arch/Docker packages.
- **v1.9.0 (Multi-Platform Desktop Betas & Material Design 3)**: Graduated Linux to stable, added macOS (Apple Silicon and Intel) and Windows (x64) desktop and headless betas, brought full automation/backup/proxy parity to desktop, and unified Android, desktop, and web admin under Material Design 3.
- **v1.9.1 (Cross-Platform Parity, Play Billing & Release Polish)**: Added offline player list editing, upstream build updaters, crash quick-fixes, Live Map full-world render, player action/QR share/Modrinth modals, console auto-complete/macros, syntax-highlighted code editing, Google Play Cloud billing, centralized player detection, and safer Windows upgrade/zip import handling.

---

## Version 2.0.0: Stable Kotlin Multiplatform Release

The `2.0.0` milestone finishes moving shared UI and business logic into Kotlin Multiplatform and promotes macOS and Windows from Beta to Stable alongside Android and Linux.

### Unified Desktop & Mobile Experience
- Share UI components and core logic across Android, Linux, macOS, and Windows alongside the embedded web admin panel.
- Introduce a refreshed MineServe app icon across Android (adaptive and monochrome), desktop installers, and the web admin panel.
- Keep full feature parity across every platform for server engines, Java runtimes, Modrinth content, UPnP/NAT-PMP, Bore and Playit tunnels, cloud backups, and scheduled tasks.
- Support a clean headless mode toggle and `--headless` CLI flag across Linux, macOS, and Windows for always-on hosting.
- Add pre-flight port checks before launching a server to detect conflicts with other Running or Standby MineServe servers or external processes and offer a quick port change before startup.
- Add Bedrock and Geyser UDP relay support for MineServe Cloud Pro (enabling simultaneous Java TCP + Bedrock UDP tunneling) and display both Java and Bedrock ports in the Share Server dialog for Paper + Geyser servers.
- Validate uploaded mods, plugins, and packs across Android, desktop, and the web admin panel to warn when a file targets the wrong server loader (for example, Fabric/Forge mods uploaded to Paper/Purpur or plugins uploaded to modded servers) or is client-only content (such as client-only rendering mods or resource packs).

### Package Managers & Distribution
- **Automated Package Publishing**: Keep Winget (`DevWithZachary.MineServe`), GPG-signed APT/RPM repositories, and Docker multi-arch images updated on every release.
- **Arch User Repository (`mineserve-bin`)**: Publish automated `PKGBUILD` updates to the AUR once new AUR account registrations reopen.

---

## Version 2.1.0: Beginner Presets, Modpacks & Content Polish

- **1-Click Curated Server Presets**: Add starter templates in the 2-step creation wizard (*Family/Friends Cross-Play* with Paper + Geyser, *Survival SMP*, and *Performance Vanilla+* with Fabric + Lithium).
- **CurseForge & Hangar Support**: Add CurseForge `.zip` modpack import (with automatic client-only mod filtering) and PaperMC Hangar plugin browsing alongside Modrinth.
- **1-Click Plugin & Mod Updater with Rollback**: Check installed plugins and mods for updates and create an automatic pre-update snapshot for 1-click rollback.
- **Datapack & Schematic Manager**: Manage `world/datapacks/` and WorldEdit `schematics/` directly inside the World & Map tab.

---

## Version 2.2.0: Remote Fleet Control & Cloud Power Features

- **Remote Server Control ("MineServe Fleet")**: Manage remote headless Docker, Linux, or Desktop MineServe instances inside the native Android and Desktop apps alongside local servers.
- **1-Click Resource Pack Hosting**: Upload a resource pack `.zip` to Cloudflare R2 and automatically write `resource-pack=` and `resource-pack-sha1=` into `server.properties`.
- **S3-Compatible Custom Backup Targets**: Support Backblaze B2, MinIO, Wasabi, and generic S3 buckets alongside WebDAV, Android SAF, and MineServe Cloud.

---

## Version 2.3.0: Community Automation & Watchdog Reliability

- **Two-Way Discord Bot Integration**: Let players run `/status`, `/players`, and `/wake` directly from their Discord server to inspect or wake a sleeping server.
- **Autonomous Watchdog**: Detect runaway entity farms or redstone lag spikes automatically and repair corrupted `.mca` region headers on crash.

---

## Version 2.4.0: iOS Companion App & P2P Networking

- **iOS Remote Companion App (KMP)**: Native iOS/iPadOS companion app for managing Desktop, Homelab, and remote MineServe servers over LAN or `*.panel.mineserve.app` (App Store compliant, remote-only).
- **WebRTC P2P Hole-Punching**: Direct peer-to-peer multiplayer across CGNAT and mobile networks without relay servers.

---

## Version 2.5.0: Clustering & Bare-Metal Android Performance

- **Multi-Device Clustering**: Split dimensions or Velocity/BungeeCord backend servers across multiple devices on the same local network.
- **Bare-Metal Android Bionic Runtimes**: Run OpenJDK compiled directly for Android Bionic without PRoot syscall overhead.

---

## Version 2.6.0+: Long-Term & Demand-Driven Milestones

- **Managed Hosting 1-Tap Migration & Group Billing**: Move local Android/Desktop servers to simple monthly 24/7 **MineServe Hosting** via Cloudflare R2 in one tap, with optional shareable group bill-splitting links (gated on waitlist and pilot demand).
- **Windows Signing**: Re-apply to the SignPath Foundation open-source signing program (or acquire a code signing certificate) once post-launch user growth meets SignPath's public-interest threshold, removing SmartScreen warnings on `.msi` and `.exe` installers.
- **macOS Signing & Notarization**: Sign and notarize macOS `.dmg` builds with an Apple Developer ID (plus a Homebrew Cask tap) once macOS adoption justifies the annual Apple Developer Program fee.

---

## Community Feedback

- **GitHub Discussions**: [github.com/devwithzachary/MineServe/discussions](https://github.com/devwithzachary/MineServe/discussions)
- **Issue Tracker**: [github.com/devwithzachary/MineServe/issues](https://github.com/devwithzachary/MineServe/issues)
- **Discord**: [discord.gg/QdT9yCrKmV](https://discord.gg/QdT9yCrKmV)
