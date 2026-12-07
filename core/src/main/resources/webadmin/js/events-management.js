"use strict";

function bindManagementEvents() {
    // Create Server 2-Step Wizard Modal
    $("open-create-modal-btn").addEventListener("click", openCreateModal);
    $("empty-create-btn").addEventListener("click", openCreateModal);
    $("close-create-modal").addEventListener("click", () => closeDialog("create-modal"));
    $("cancel-create-btn").addEventListener("click", () => closeDialog("create-modal"));
    $("create-next-btn")?.addEventListener("click", () => setCreateStep(2));
    $("create-back-btn")?.addEventListener("click", () => setCreateStep(1));
    $("create-type").addEventListener("change", (e) => loadVersionsForType(e.target.value));

    $("create-server-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      $("create-error").classList.add("hidden");
      if (!$("create-eula").checked) {
        $("create-error").textContent = "You must agree to the Minecraft EULA before creating a server.";
        $("create-error").classList.remove("hidden");
        return;
      }

      $("submit-create-btn").disabled = true;
      $("create-progress-box").classList.remove("hidden");
      $("create-progress-msg").textContent = "Starting...";
      $("create-progress-pct").textContent = "0%";
      $("create-progress-fill").style.width = "0%";

      try {
        const res = await apiFetch("/api/servers", {
          method: "POST",
          body: JSON.stringify({
            name: $("create-name").value.trim(),
            type: $("create-type").value,
            version: $("create-version").value,
            port: parseInt($("create-port").value, 10) || 25565,
            ramMb: parseInt($("create-ram").value, 10) || 2048,
            motd: $("create-motd").value.trim() || "A MineServe Minecraft Server",
            eulaAccepted: true
          })
        });
        await pollCreationJob(res.jobId);
      } catch (err) {
        $("create-error").textContent = err.message;
        $("create-error").classList.remove("hidden");
        $("submit-create-btn").disabled = false;
      }
    });

    // Host Tools (Cloud, Safeguards, Diagnostics)
    const loadHostTools = async () => {
      await loadCloudAccount();
      if (state.systemInfo && (state.systemInfo.isDesktopHost || ["linux", "macos", "windows"].includes(state.systemInfo.platform))) return;
      try {
        const sg = await apiFetch("/api/safeguards");
        $("sg-battery-enabled").checked = !!sg.batteryAutoStopEnabled;
        $("sg-battery-pct").value = String(sg.minBatteryPercent || 15);
        $("sg-thermal-enabled").checked = !!sg.thermalAutoStopEnabled;
        $("sg-thermal-c").value = String(sg.maxBatteryTempC || 45);
      } catch (err) { console.warn("WebUI background request failed", err); }
    };

    const openCloudModal = () => {
      if (state.isPlayStore) return;
      openDialog("cloud-modal");
      loadCloudAccount();
    };
    $("open-cloud-modal-btn")?.addEventListener("click", openCloudModal);
    $("tunnel-open-cloud-modal-btn")?.addEventListener("click", openCloudModal);
    $("backups-open-cloud-modal-btn")?.addEventListener("click", openCloudModal);
    $("close-cloud-modal")?.addEventListener("click", () => closeDialog("cloud-modal"));

    const switchHostTab = (tabName) => {
      document.querySelectorAll("[data-host-tab]").forEach((b) => {
        b.classList.toggle("active", b.dataset.hostTab === tabName);
      });
      ["appearance", "java", "diagnostics", "updates"].forEach((name) => {
        $(`host-pane-${name}`)?.classList.toggle("active", name === tabName);
      });
    };

    document.querySelectorAll("[data-host-tab]").forEach((btn) => {
      btn.addEventListener("click", () => switchHostTab(btn.dataset.hostTab));
    });

    const loadHostDirectories = async () => {
      try {
        const dirs = await apiFetch("/api/host/directories");
        if ($("host-dir-servers") && dirs.serversDir) $("host-dir-servers").value = dirs.serversDir;
        if ($("host-dir-runtimes") && dirs.runtimesDir) $("host-dir-runtimes").value = dirs.runtimesDir;
      } catch (err) { console.warn("WebUI background request failed", err); }
    };

    const saveHostDirectories = async (serversDir, runtimesDir) => {
      try {
        const res = await apiFetch("/api/host/directories", {
          method: "POST",
          body: JSON.stringify({ serversDir, runtimesDir })
        });
        if ($("host-dir-servers") && res.serversDir) $("host-dir-servers").value = res.serversDir;
        if ($("host-dir-runtimes") && res.runtimesDir) $("host-dir-runtimes").value = res.runtimesDir;
        if (state.systemInfo) {
          state.systemInfo.serversDir = res.serversDir;
          state.systemInfo.runtimesDir = res.runtimesDir;
        }
        showToast("Updated host directories");
        loadJavaRuntimes();
      } catch (err) {
        showToast(err.message, "error");
      }
    };

    $("host-dirs-save-btn")?.addEventListener("click", () => {
      saveHostDirectories(
        ($("host-dir-servers")?.value || "").trim(),
        ($("host-dir-runtimes")?.value || "").trim()
      );
    });
    $("host-dirs-reset-btn")?.addEventListener("click", () => {
      saveHostDirectories("", "");
    });

    let hostHeadlessData = null;

    const renderHostHeadless = (data) => {
      hostHeadlessData = data;
      if ($("host-headless-toggle")) $("host-headless-toggle").checked = !!data.headlessModeEnabled;
      if ($("host-headless-status")) {
        $("host-headless-status").textContent = data.runningHeadless
          ? `Currently running in Headless Mode on ${data.platformName || "Desktop"} (port ${data.webPort}).`
          : `Currently running with Desktop GUI + Web Admin on ${data.platformName || "Desktop"} (port ${data.webPort}).`;
      }
      if ($("host-headless-cli")) {
        $("host-headless-cli").textContent = `Headless: ${data.cliHeadlessCommand || "mineserve --headless"}\nForce GUI: ${data.cliGuiCommand || "mineserve --gui"}`;
        $("host-headless-cli").style.whiteSpace = "pre-wrap";
      }
      if ($("host-headless-hint")) {
        $("host-headless-hint").textContent = data.serviceInstallHint || "";
      }
      $("host-headless-switch-btn")?.classList.toggle("hidden", !data.canSwitchNow);
    };

    const loadHostHeadless = async () => {
      try {
        const data = await apiFetch("/api/host/headless");
        renderHostHeadless(data);
      } catch (err) { console.warn("WebUI background request failed", err); }
    };

    $("host-headless-toggle")?.addEventListener("change", async (e) => {
      const enabled = !!e.target.checked;
      try {
        const data = await apiFetch("/api/host/headless", {
          method: "POST",
          body: JSON.stringify({ headlessModeEnabled: enabled })
        });
        renderHostHeadless(data);
        showToast(enabled ? "Headless Mode enabled for future launches" : "Headless Mode disabled; desktop GUI will open on launch");
      } catch (err) {
        e.target.checked = !enabled;
        showToast(err.message, "error");
      }
    });

    $("host-headless-switch-btn")?.addEventListener("click", async () => {
      const ok = await showConfirmDialog({
        title: "Switch to Headless Mode Now?",
        message: "The desktop window will close while all running servers and this Web Admin panel stay online. You can reopen the GUI later with --gui or by turning Headless Mode off here.",
        confirmText: "Switch to Headless"
      });
      if (!ok) return;
      try {
        const data = await apiFetch("/api/host/headless", {
          method: "POST",
          body: JSON.stringify({ switchNow: true })
        });
        renderHostHeadless({ ...data, runningHeadless: true, canSwitchNow: false });
        showToast("Desktop window closed; continuing in Headless Mode");
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    $("host-headless-copy-cli-btn")?.addEventListener("click", () => {
      const cmd = hostHeadlessData?.cliHeadlessCommand || "mineserve --headless";
      copyText(cmd, "Copied --headless CLI command");
    });

    $("host-headless-copy-svc-btn")?.addEventListener("click", () => {
      const cfg = hostHeadlessData?.serviceConfig || "";
      if (!cfg) {
        showToast("Service config not loaded yet", "error");
        return;
      }
      copyText(cfg, "Copied background service config");
    });

    const openHostToolsModal = () => {
      applyUserPermissionsUi();
      switchHostTab("appearance");
      openDialog("host-tools-modal");
      const isPlay = !!state.isPlayStore;
      $("web-update-check-btn")?.classList.toggle("hidden", isPlay);
      $("web-update-link-btn")?.classList.toggle("hidden", isPlay);
      $("web-update-autocheck-row")?.classList.toggle("hidden", isPlay);
      if ($("web-update-status")) {
        $("web-update-status").textContent = isPlay
          ? "App updates are managed via Google Play Store."
          : "Check GitHub Releases for new MineServe versions.";
      }
      if (!isPlay) {
        loadUpdatePrefs();
      }
      if (hasPerm("MANAGE_HOST")) {
        const isDesktop = !!(state.systemInfo && (state.systemInfo.isDesktopHost || ["linux", "macos", "windows"].includes(state.systemInfo.platform)));
        if (isDesktop) {
          loadHostDirectories();
          loadHostHeadless();
        }
        loadHostTools();
        loadJavaRuntimes();
        loadWhatsNewData(false);
      }
    };
    $("open-host-tools-btn")?.addEventListener("click", openHostToolsModal);

    // What's New Feature Guide Modal (Synced with Desktop & Android UI)
    const closeWhatsNewModal = async () => {
      closeDialog("whatsnew-modal");
      const neverShow = !!$("whatsnew-never-show-chk")?.checked;
      try {
        await apiFetch("/api/whats-new", {
          method: "POST",
          body: JSON.stringify({
            markSeen: true,
            showOnUpdateEnabled: !neverShow
          })
        });
        if ($("settings-whatsnew-autoshow")) $("settings-whatsnew-autoshow").checked = !neverShow;
      } catch (err) { console.warn("WebUI background request failed", err); }
    };

    $("close-whatsnew-modal")?.addEventListener("click", closeWhatsNewModal);
    $("whatsnew-got-it-btn")?.addEventListener("click", closeWhatsNewModal);
    $("whatsnew-never-show-chk")?.addEventListener("change", async (e) => {
      const showOnUpdateEnabled = !e.target.checked;
      if ($("settings-whatsnew-autoshow")) $("settings-whatsnew-autoshow").checked = showOnUpdateEnabled;
      try {
        await apiFetch("/api/whats-new", {
          method: "POST",
          body: JSON.stringify({ markSeen: true, showOnUpdateEnabled })
        });
      } catch (err) { console.warn("WebUI background request failed", err); }
    });
    $("settings-whatsnew-autoshow")?.addEventListener("change", async (e) => {
      const showOnUpdateEnabled = !!e.target.checked;
      if ($("whatsnew-never-show-chk")) $("whatsnew-never-show-chk").checked = !showOnUpdateEnabled;
      try {
        await apiFetch("/api/whats-new", {
          method: "POST",
          body: JSON.stringify({ showOnUpdateEnabled })
        });
        showToast(showOnUpdateEnabled ? "What's New guide will show after major updates" : "What's New auto-popup disabled");
      } catch (err) { console.warn("WebUI background request failed", err); }
    });
    $("open-whatsnew-from-settings-btn")?.addEventListener("click", () => {
      loadWhatsNewData(false, true);
    });
    $("open-whatsnew-from-about-btn")?.addEventListener("click", () => {
      closeDialog("about-modal");
      loadWhatsNewData(false, true);
    });

    // App Updates Checker in App Settings
    $("web-update-check-btn")?.addEventListener("click", async () => {
      if (state.isPlayStore) return;
      const btn = $("web-update-check-btn");
      const statusEl = $("web-update-status");
      const notesEl = $("web-update-notes");
      btn.disabled = true;
      btn.textContent = "Checking...";
      statusEl.textContent = "Contacting GitHub Releases API...";
      notesEl?.classList.add("hidden");
      try {
        const res = await apiFetch("/api/updates/check");
        if (res.status === "MANAGED_BY_PLAY_STORE") {
          statusEl.textContent = res.message || "App updates are managed via Google Play Store.";
        } else if (res.status === "UPDATE_AVAILABLE") {
          statusEl.textContent = `Update Available: ${res.latestTag} (Current: v${res.currentVersion})`;
          if (res.htmlUrl && $("web-update-link-btn")) {
            $("web-update-link-btn").href = res.htmlUrl;
          }
          if (res.releaseNotes && notesEl) {
            notesEl.textContent = res.releaseNotes;
            notesEl.classList.remove("hidden");
          }
          showToast(`New update available: ${res.latestTag}`);
        } else if (res.status === "UP_TO_DATE") {
          statusEl.textContent = `You are running the latest version (v${res.currentVersion}).`;
          showToast("MineServe is up to date!");
        } else {
          statusEl.textContent = res.error || "Unable to check for updates.";
        }
      } catch (err) {
        statusEl.textContent = err.message;
      } finally {
        btn.disabled = false;
        btn.textContent = "Check for Updates";
      }
    });

    $("web-update-autocheck")?.addEventListener("change", async (e) => {
      const checked = !!e.target.checked;
      try {
        await apiFetch("/api/updates/prefs", {
          method: "POST",
          body: JSON.stringify({ autoCheckEnabled: checked })
        });
        showToast(checked ? "Automatic GitHub update checks enabled" : "Automatic GitHub update checks disabled");
      } catch (err) {
        e.target.checked = !checked;
        showToast(err.message, "error");
      }
    });

    $("gh-update-close-btn")?.addEventListener("click", () => $("github-update-modal")?.close());
    $("gh-update-later-btn")?.addEventListener("click", () => $("github-update-modal")?.close());
    $("gh-update-skip-btn")?.addEventListener("click", async () => {
      const tag = state.pendingUpdateTag;
      if (!tag) {
        $("github-update-modal")?.close();
        return;
      }
      try {
        await apiFetch("/api/updates/prefs", {
          method: "POST",
          body: JSON.stringify({ ignoredVersion: tag })
        });
        $("github-update-modal")?.close();
        showToast(`Skipped version ${tag}`);
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    // About, Platform Changelog & Open-Source Credits Modal
    let cachedAboutData = null;
    let selectedCreditCategory = "ALL";

    const renderAboutCredits = () => {
      const listEl = $("about-credits-list");
      if (!listEl || !cachedAboutData) return;
      const credits = (cachedAboutData.credits || []).filter((c) =>
        selectedCreditCategory === "ALL" || c.category === selectedCreditCategory
      );
      listEl.innerHTML = credits.map((c) => `
        <div class="m3-table-row" style="align-items:flex-start;">
          <div style="flex:1;min-width:0;">
            <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <strong>${escapeHtml(c.name)}</strong>
              <span class="m3-chip m3-chip--primary">${escapeHtml(c.tag || c.categoryLabel || "")}</span>
              <span class="m3-chip m3-chip--neutral mono">${escapeHtml(c.license || "")}</span>
            </div>
            <div class="player-sub" style="margin-top:4px;">${escapeHtml(c.description || "")}</div>
          </div>
          <a href="${escapeHtml(c.url || "#")}" target="_blank" rel="noopener" class="btn btn-secondary btn-sm" style="white-space:nowrap;">Open Project ↗</a>
        </div>
      `).join("");
    };

    const switchAboutTab = (tabName) => {
      document.querySelectorAll("[data-about-tab]").forEach((b) => {
        b.classList.toggle("active", b.dataset.aboutTab === tabName);
      });
      $("about-changelog-section")?.classList.toggle("hidden", tabName !== "changelog");
      $("about-supporters-section")?.classList.toggle("hidden", tabName !== "supporters");
      $("about-credits-section")?.classList.toggle("hidden", tabName !== "credits");
    };

    const loadAboutModal = async () => {
      try {
        const data = await apiFetch("/api/about");
        cachedAboutData = data;
        if ($("about-version-badge")) $("about-version-badge").textContent = `v${data.version || "2.0.0-BETA"}`;
        if ($("about-platform-badge")) $("about-platform-badge").textContent = String(data.platform || "linux").toUpperCase();

        const links = data.links || {};
        if (links.website && $("about-link-website")) $("about-link-website").href = links.website;
        if (links.githubRepo && $("about-link-github")) $("about-link-github").href = links.githubRepo;
        if (links.githubIssues && $("about-link-issues")) $("about-link-issues").href = links.githubIssues;
        if (links.discord && $("about-link-discord")) $("about-link-discord").href = links.discord;
        if (links.patreon && $("about-link-patreon")) $("about-link-patreon").href = links.patreon;
        if (links.buyMeACoffee && $("about-link-bmac")) $("about-link-bmac").href = links.buyMeACoffee;

        const isPlay = !!data.isPlayStore;
        $("about-link-patreon")?.classList.toggle("hidden", isPlay);
        $("about-link-bmac")?.classList.toggle("hidden", isPlay);
        $("about-tab-supporters-btn")?.classList.toggle("hidden", isPlay);

        const supporters = data.supporters || [];
        if ($("about-tab-supporters-btn")) {
          $("about-tab-supporters-btn").textContent = `Supporters (${supporters.length})`;
        }
        if ($("about-tab-credits-btn")) {
          $("about-tab-credits-btn").textContent = `Open-Source Credits (${(data.credits || []).length})`;
        }
        if ($("about-supporters-list")) {
          if (supporters.length === 0) {
            $("about-supporters-list").innerHTML = `<div class="player-sub" style="padding:14px;">Supporters list will appear here.</div>`;
          } else {
            $("about-supporters-list").innerHTML = supporters.map((s) => `
              <div class="m3-table-row">
                <div style="display:flex;align-items:center;gap:12px;min-width:0;flex:1;">
                  <span class="supporter-heart-badge">
                    <svg class="ms-icon ms-icon--sm" viewBox="0 0 24 24" fill="currentColor"><path d="m12 21l-1.45-1.3q-2.525-2.275-4.175-3.925T3.75 12.812T2.388 10.4T2 8.15Q2 5.8 3.575 4.225T7.5 2.65q1.3 0 2.475.55T12 4.75q.85-1 2.025-1.55t2.475-.55q2.35 0 3.925 1.575T22 8.15q0 1.15-.387 2.25t-1.363 2.412t-2.625 2.963T13.45 19.7z"/></svg>
                  </span>
                  <div style="min-width:0;">
                    <div><strong>${escapeHtml(s.name)}</strong></div>
                    <div style="font-size:11px;font-weight:600;color:var(--md-sys-color-primary);">${escapeHtml(s.tier || "")}</div>
                  </div>
                </div>
                <span class="m3-chip m3-chip--error">Supporter</span>
              </div>
            `).join("");
          }
        }

        const changelog = data.changelog || [];
        if ($("about-changelog-list")) {
          $("about-changelog-list").innerHTML = changelog.map((rel) => `
            <div class="m3-card" style="background:var(--md-sys-color-surface-container-low);padding:12px 14px;">
              <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;">
                <strong style="color:var(--md-sys-color-primary);font-size:14px;">${escapeHtml(rel.version)}</strong>
                <span class="player-sub mono">${escapeHtml(rel.date)}</span>
              </div>
              <ul style="margin:0;padding-left:18px;font-size:12px;color:var(--md-sys-color-on-surface);line-height:1.65;">
                ${(rel.highlights || []).map((h) => `<li>${escapeHtml(h)}</li>`).join("")}
              </ul>
            </div>
          `).join("");
        }
        renderAboutCredits();
      } catch (err) {
        showToast(err.message, "error");
      }
    };

    $("open-about-modal-btn")?.addEventListener("click", () => {
      switchAboutTab("changelog");
      openDialog("about-modal");
      loadAboutModal();
    });
    $("close-about-modal")?.addEventListener("click", () => closeDialog("about-modal"));

    document.querySelectorAll("[data-about-tab]").forEach((btn) => {
      btn.addEventListener("click", () => switchAboutTab(btn.dataset.aboutTab));
    });

    document.querySelectorAll("#about-credits-filters [data-credit-cat]").forEach((btn) => {
      btn.addEventListener("click", () => {
        selectedCreditCategory = btn.dataset.creditCat || "ALL";
        document.querySelectorAll("#about-credits-filters [data-credit-cat]").forEach((b) => {
          b.classList.toggle("active", b === btn);
        });
        renderAboutCredits();
      });
    });
    $("btn-analyze-crash")?.addEventListener("click", () => {
      if (typeof loadCrashReport === "function") loadCrashReport(true);
    });
    $("btn-clear-console")?.addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/console/clear`, { method: "POST" });
        updateConsoleOutput([]);
        showToast("Console cleared");
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("btn-copy-console")?.addEventListener("click", async () => {
      const text = ($("console-output")?.textContent || "").trim();
      if (!text) {
        showToast("Console is empty", "error");
        return;
      }
      try {
        if (navigator.clipboard && navigator.clipboard.writeText) {
          await navigator.clipboard.writeText(text);
        } else {
          const ta = document.createElement("textarea");
          ta.value = text;
          document.body.appendChild(ta);
          ta.select();
          document.execCommand("copy");
          ta.remove();
        }
        showToast("Console output copied to clipboard!");
      } catch (_) {
        showToast("Failed to copy console output", "error");
      }
    });
    $("close-host-tools-modal").addEventListener("click", () => closeDialog("host-tools-modal"));
    $("cloud-refresh-btn").addEventListener("click", async () => {
      try {
        await apiFetch("/api/cloud/refresh", { method: "POST" });
        await loadHostTools();
        showToast("Cloud profile refreshed");
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("cloud-otp-request-btn")?.addEventListener("click", async () => {
      const email = ($("cloud-otp-email")?.value || "").trim();
      if (!email || !email.includes("@")) {
        showToast("Enter a valid email address.", "error");
        return;
      }
      const btn = $("cloud-otp-request-btn");
      btn.disabled = true;
      try {
        await apiFetch("/api/cloud/otp/request", { method: "POST", body: JSON.stringify({ email }) });
        $("cloud-otp-verify-row")?.classList.remove("hidden");
        showToast("6-digit verification code sent! Check your email.");
      } catch (err) {
        showToast(err.message, "error");
      } finally {
        btn.disabled = false;
      }
    });
    $("cloud-otp-verify-btn")?.addEventListener("click", async () => {
      const email = ($("cloud-otp-email")?.value || "").trim();
      const code = ($("cloud-otp-code")?.value || "").trim();
      if (code.length < 6) {
        showToast("Enter the 6-digit code from your email.", "error");
        return;
      }
      const btn = $("cloud-otp-verify-btn");
      btn.disabled = true;
      try {
        await apiFetch("/api/cloud/otp/verify", { method: "POST", body: JSON.stringify({ email, code }) });
        $("cloud-otp-code").value = "";
        $("cloud-otp-verify-row")?.classList.add("hidden");
        await loadHostTools();
        if (state.selectedServerId) loadCloudBackups();
        showToast("Signed in to MineServe Cloud!");
      } catch (err) {
        showToast(err.message, "error");
      } finally {
        btn.disabled = false;
      }
    });
    $("cloud-logout-btn")?.addEventListener("click", async () => {
      const ok = await showConfirmDialog({
        title: "Sign Out of MineServe Cloud",
        message: "Sign out of MineServe Cloud on this host?",
        confirmText: "Sign Out",
        destructive: true
      });
      if (!ok) return;
      try {
        await apiFetch("/api/cloud/logout", { method: "POST" });
        await loadHostTools();
        if (state.selectedServerId) loadCloudBackups();
        showToast("Signed out of MineServe Cloud");
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("sg-save-btn").addEventListener("click", async () => {
      try {
        await apiFetch("/api/safeguards", {
          method: "POST",
          body: JSON.stringify({
            batteryAutoStopEnabled: $("sg-battery-enabled").checked,
            minBatteryPercent: parseInt($("sg-battery-pct").value, 10) || 15,
            thermalAutoStopEnabled: $("sg-thermal-enabled").checked,
            maxBatteryTempC: parseInt($("sg-thermal-c").value, 10) || 45
          })
        });
        showToast("Safeguards saved");
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("diag-logcat-btn").addEventListener("click", async () => {
      const mode = $("diag-filter-mode").value;
      $("diag-logcat-output").textContent = "Capturing redacted logcat...";
      try {
        const res = await apiFetch(`/api/diagnostics/logcat?filter=${encodeURIComponent(mode)}`);
        $("diag-logcat-output").textContent = res.logs || "(No matching log lines)";
      } catch (err) {
        $("diag-logcat-output").textContent = err.message;
      }
    });
    $("diag-selftest-btn").addEventListener("click", async () => {
      const list = $("diag-selftest-list");
      list.innerHTML = `<div class="player-sub">Running network & tunnel self-tests...</div>`;
      try {
        const res = await apiFetch("/api/diagnostics/selftest");
        const checks = res.checks || [];
        list.innerHTML = checks.map((c) => `
          <div class="m3-table-row">
            <div>
              <div style="display:flex;align-items:center;gap:8px;">
                <span class="m3-chip ${c.passed ? "m3-chip--primary" : "m3-chip--error"}">${c.passed ? "PASS" : "FAIL"}</span>
                <strong>${escapeHtml(c.name)}</strong>
              </div>
              <div class="player-sub">${escapeHtml(c.detail)}</div>
            </div>
          </div>
        `).join("");
      } catch (err) {
        list.innerHTML = `<div class="player-sub">${escapeHtml(err.message)}</div>`;
      }
    });
    $("diag-bundle-btn").addEventListener("click", () => {
      const mode = $("diag-filter-mode").value;
      window.location.href = `/api/diagnostics/bundle?filter=${encodeURIComponent(mode)}`;
    });
    $("cloud-backups-refresh-btn").addEventListener("click", () => loadCloudBackups());
    $("regions-refresh-btn").addEventListener("click", () => loadRegions());
    $("pregen-start-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/world/pregen`, {
          method: "POST",
          body: JSON.stringify({
            action: "start",
            dimension: $("pregen-dim").value,
            radiusBlocks: parseInt($("pregen-radius").value, 10) || 500
          })
        });
        showToast("Chunk pre-generation started");
        loadPregenStatus();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("pregen-stop-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/world/pregen`, {
          method: "POST",
          body: JSON.stringify({ action: "stop" })
        });
        showToast("Chunk pre-generation stopped");
        loadPregenStatus();
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    // Multi-User, Sessions & Audit Log Modal
    const uploadFilesToCurrentDir = async (fileList) => {
      if (!state.selectedServerId || !fileList || !fileList.length) return;
      for (const file of Array.from(fileList)) {
        try {
          showToast(`Uploading ${file.name}...`);
          const url = `/api/servers/${encodeURIComponent(state.selectedServerId)}/files/upload?path=${encodeURIComponent(state.currentPath || "")}&name=${encodeURIComponent(file.name)}`;
          const res = await fetch(url, {
            method: "POST",
            credentials: "same-origin",
            headers: { "Content-Type": "application/octet-stream" },
            body: file
          });
          const data = await res.json().catch(() => ({}));
          if (!res.ok) throw new Error(data.error || `Upload failed (${res.status})`);
          showToast(`Uploaded ${file.name}`);
        } catch (err) {
          showToast(err.message, "error");
        }
      }
      loadFiles(state.currentPath);
    };
    $("files-new-file-btn")?.addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      const name = await showPromptDialog({
        title: "Create New File",
        message: "Enter a file name (e.g. config.yml):",
        placeholder: "config.yml",
        confirmText: "Create"
      });
      if (!name || !name.trim()) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/files/create`, {
          method: "POST",
          body: JSON.stringify({ path: state.currentPath || "", name: name.trim(), content: "" })
        });
        showToast(`Created ${name.trim()}`);
        await loadFiles(state.currentPath);
        const rel = state.currentPath ? `${state.currentPath}/${name.trim()}` : name.trim();
        openFileEditor(rel);
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("files-new-dir-btn")?.addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      const name = await showPromptDialog({
        title: "Create New Folder",
        message: "Enter a folder name:",
        placeholder: "plugins",
        confirmText: "Create"
      });
      if (!name || !name.trim()) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/files/mkdir`, {
          method: "POST",
          body: JSON.stringify({ path: state.currentPath || "", name: name.trim() })
        });
        showToast(`Created folder ${name.trim()}`);
        loadFiles(state.currentPath);
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("files-upload-btn")?.addEventListener("click", () => {
      const inp = $("files-upload-input");
      if (inp) {
        inp.value = "";
        inp.click();
      }
    });
    $("files-upload-input")?.addEventListener("change", (e) => {
      uploadFilesToCurrentDir(e.target.files);
    });
    const filesDropEl = $("files-list");
    if (filesDropEl) {
      filesDropEl.addEventListener("dragover", (e) => {
        e.preventDefault();
        filesDropEl.classList.add("drag-over");
      });
      filesDropEl.addEventListener("dragleave", () => {
        filesDropEl.classList.remove("drag-over");
      });
      filesDropEl.addEventListener("drop", (e) => {
        e.preventDefault();
        filesDropEl.classList.remove("drag-over");
        if (e.dataTransfer?.files?.length) {
          uploadFilesToCurrentDir(e.dataTransfer.files);
        }
      });
    }

    const switchUsersModalTab = async (tabName) => {
      const showAudit = tabName === "audit";
      $("users-subtab-btn")?.classList.toggle("active", !showAudit);
      $("audit-subtab-btn")?.classList.toggle("active", showAudit);
      $("users-tab-users")?.classList.toggle("hidden", showAudit);
      $("users-tab-audit")?.classList.toggle("hidden", !showAudit);
      if (showAudit) {
        await loadAuditLog();
      } else {
        await Promise.all([loadPanelUsers(), loadActiveSessions()]);
      }
    };

    const openUsersModal = async () => {
      const canManageUsers = hasPerm("MANAGE_USERS");
      const canViewAudit = hasPerm("VIEW_AUDIT_LOG");
      $("users-subtab-btn")?.classList.toggle("hidden", !canManageUsers);
      $("audit-subtab-btn")?.classList.toggle("hidden", !canViewAudit);
      openDialog("users-modal");
      renderUserServerCheckboxes();
      await switchUsersModalTab(canManageUsers ? "users" : "audit");
    };
    $("open-users-modal-btn")?.addEventListener("click", openUsersModal);
    $("users-subtab-btn")?.addEventListener("click", () => switchUsersModalTab("users"));
    $("audit-subtab-btn")?.addEventListener("click", () => switchUsersModalTab("audit"));
    $("close-users-modal-btn")?.addEventListener("click", () => closeDialog("users-modal"));
    $("users-refresh-btn")?.addEventListener("click", () => loadPanelUsers());
    $("sessions-refresh-btn")?.addEventListener("click", () => loadActiveSessions());

    // Audit Log Controls
    $("audit-refresh-btn")?.addEventListener("click", () => loadAuditLog());
    $("audit-limit-select")?.addEventListener("change", () => loadAuditLog());
    $("audit-search-input")?.addEventListener("input", () => renderFilteredAuditLog());
    $("audit-category-filter")?.addEventListener("change", () => renderFilteredAuditLog());
    $("audit-user-filter")?.addEventListener("change", () => renderFilteredAuditLog());
    $("audit-export-csv-btn")?.addEventListener("click", () => exportAuditCsv());

    // Java Runtime Manager
    $("java-refresh-btn")?.addEventListener("click", () => loadJavaRuntimes());

    // Server Version & Latest Build Upgrader
    const runServerUpgradeJob = async (newVersion, confirmText) => {
      if (!state.selectedServerId) return;
      const createBackup = !!$("upgrade-create-backup")?.checked;
      if (!newVersion) {
        showToast("Select a target version first", "error");
        return;
      }
      const ok = await showConfirmDialog({
        title: "Upgrade Server Software",
        message: confirmText,
        confirmText: "Upgrade"
      });
      if (!ok) return;
      const btn = $("upgrade-server-btn");
      const buildBtn = $("upgrade-latest-build-btn");
      const box = $("upgrade-progress-box");
      if (btn) btn.disabled = true;
      if (buildBtn) buildBtn.disabled = true;
      box.classList.remove("hidden");
      $("upgrade-progress-msg").textContent = "Starting update...";
      $("upgrade-progress-pct").textContent = "2%";
      $("upgrade-progress-fill").style.width = "2%";
      try {
        const res = await apiFetch(`/api/servers/${state.selectedServerId}/upgrade`, {
          method: "POST",
          body: JSON.stringify({ newVersion, createBackup })
        });
        const jobId = res.jobId;
        const pollUpgrade = setInterval(async () => {
          try {
            const job = await apiFetch(`/api/servers/jobs/${jobId}`);
            $("upgrade-progress-msg").textContent = job.message || "Updating...";
            $("upgrade-progress-pct").textContent = `${job.progress || 0}%`;
            $("upgrade-progress-fill").style.width = `${job.progress || 0}%`;
            if (job.status === "done") {
              clearInterval(pollUpgrade);
              if (btn) btn.disabled = false;
              if (buildBtn) buildBtn.disabled = false;
              showToast(job.message || "Update complete!");
              await loadServers();
              loadSettings();
              loadUpgradeVersions();
            } else if (job.status === "error") {
              clearInterval(pollUpgrade);
              if (btn) btn.disabled = false;
              if (buildBtn) buildBtn.disabled = false;
              showToast(job.message || "Update failed", "error");
            }
          } catch (err) {
            clearInterval(pollUpgrade);
            if (btn) btn.disabled = false;
            if (buildBtn) buildBtn.disabled = false;
            showToast(err.message, "error");
          }
        }, 1000);
      } catch (err) {
        if (btn) btn.disabled = false;
        if (buildBtn) buildBtn.disabled = false;
        showToast(err.message, "error");
      }
    };
    $("upgrade-server-btn")?.addEventListener("click", () => {
      const newVersion = $("upgrade-version-select")?.value;
      runServerUpgradeJob(
        newVersion,
        `Upgrade this server to ${newVersion}? If running, the server will be stopped during the upgrade.`
      );
    });
    $("upgrade-latest-build-btn")?.addEventListener("click", () => {
      const srv = state.servers.find((s) => s.id === state.selectedServerId);
      if (!srv) return;
      runServerUpgradeJob(
        srv.version,
        `Update ${srv.type} ${srv.version} to the latest available build? If running, the server will be stopped briefly.`
      );
    });

    // Import Existing Server (.zip) Modal
    $("open-import-server-modal-btn")?.addEventListener("click", () => {
      configureRamSlider("import-srv-ram", getDeviceRamBounds().defaultMb);
      $("import-srv-name").value = "";
      $("import-srv-file").value = "";
      $("import-srv-eula").checked = false;
      $("import-progress-box")?.classList.add("hidden");
      openDialog("import-server-modal");
    });
    $("close-import-server-modal")?.addEventListener("click", () => closeDialog("import-server-modal"));
    $("cancel-import-server-btn")?.addEventListener("click", () => closeDialog("import-server-modal"));
    $("import-srv-ram")?.addEventListener("input", (e) => {
      const disp = $("import-srv-ram-display");
      if (disp) disp.textContent = formatRamValue(e.target.value);
    });
    $("import-server-form")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      const file = $("import-srv-file").files?.[0];
      if (!file) {
        showToast("Please select a .zip archive", "error");
        return;
      }
      if (!$("import-srv-eula").checked) {
        showToast("You must accept the Minecraft EULA", "error");
        return;
      }
      const btn = $("import-srv-submit-btn");
      const progBox = $("import-progress-box");
      const progMsg = $("import-progress-msg");
      const progPct = $("import-progress-pct");
      const progFill = $("import-progress-fill");
      btn.disabled = true;
      btn.textContent = "Uploading & Extracting...";
      progBox?.classList.remove("hidden");
      if (progMsg) progMsg.textContent = "Uploading server archive...";
      if (progPct) progPct.textContent = "0%";
      if (progFill) progFill.style.width = "0%";

      try {
        const params = new URLSearchParams({
          name: $("import-srv-name").value.trim(),
          type: $("import-srv-type").value,
          version: $("import-srv-version").value.trim() || "Custom",
          port: $("import-srv-port").value,
          ramMb: $("import-srv-ram").value,
          eulaAccepted: "true"
        });
        const data = await new Promise((resolve, reject) => {
          const xhr = new XMLHttpRequest();
          xhr.open("POST", `/api/servers/import?${params.toString()}`, true);
          xhr.withCredentials = true;
          xhr.setRequestHeader("Content-Type", "application/octet-stream");
          xhr.upload.onprogress = (evt) => {
            if (evt.lengthComputable) {
              const pct = Math.min(95, Math.round((evt.loaded / evt.total) * 95));
              if (progPct) progPct.textContent = `${pct}%`;
              if (progFill) progFill.style.width = `${pct}%`;
              if (pct >= 95 && progMsg) progMsg.textContent = "Extracting archive on host...";
            }
          };
          xhr.onload = () => {
            let parsed = {};
            try { parsed = JSON.parse(xhr.responseText || "{}"); } catch (_) { /* Non-JSON upload response falls back to empty object */ }
            if (xhr.status >= 200 && xhr.status < 300) resolve(parsed);
            else reject(new Error(parsed.error || `Import failed (${xhr.status})`));
          };
          xhr.onerror = () => reject(new Error("Network error during upload"));
          xhr.send(file);
        });
        if (progPct) progPct.textContent = "100%";
        if (progFill) progFill.style.width = "100%";
        closeDialog("import-server-modal");
        showToast(`Imported '${data.name}' (${data.extractedCount || 0} files, ${data.jarFileName})`);
        await loadServers();
        if (data.serverId) selectServer(data.serverId);
      } catch (err) {
        showToast(err.message, "error");
      } finally {
        btn.disabled = false;
        btn.textContent = "Upload & Import";
      }
    });
    $("new-user-role")?.addEventListener("change", (e) => {
      const isOwner = e.target.value === "OWNER";
      $("new-user-restrict-wrap")?.classList.toggle("hidden", isOwner);
      if (isOwner) {
        if ($("new-user-restrict")) $("new-user-restrict").checked = false;
        $("new-user-servers-box")?.classList.add("hidden");
      }
    });
    $("create-version")?.addEventListener("change", (e) => {
      const selected = e.target.value;
      document.querySelectorAll("#create-quick-versions .quick-version-chip").forEach((c) => {
        c.classList.toggle("active", c.dataset.ver === selected);
      });
    });
    $("new-user-restrict")?.addEventListener("change", (e) => {
      $("new-user-servers-box").classList.toggle("hidden", !e.target.checked);
      if (e.target.checked) renderUserServerCheckboxes();
    });
    $("create-user-form")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      const restrict = $("new-user-restrict").checked;
      const allowedServerIds = restrict
        ? Array.from(document.querySelectorAll('input[name="new-user-srv"]:checked')).map((el) => el.value)
        : [];
      try {
        await apiFetch("/api/users", {
          method: "POST",
          body: JSON.stringify({
            username: $("new-user-name").value.trim(),
            password: $("new-user-pass").value,
            role: $("new-user-role").value,
            restrictServers: restrict,
            allowedServerIds
          })
        });
        $("new-user-name").value = "";
        $("new-user-pass").value = "";
        $("new-user-restrict").checked = false;
        $("new-user-servers-box").classList.add("hidden");
        showToast("User account created");
        await Promise.all([loadPanelUsers(), loadAuditLog()]);
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    // Change Own Password Modal
    $("open-password-modal-btn")?.addEventListener("click", () => {
      $("account-popover-menu")?.classList.add("hidden");
      $("current-user-pill")?.setAttribute("aria-expanded", "false");
      $("pw-current").value = "";
      $("pw-new").value = "";
      openDialog("password-modal");
    });
    $("close-password-modal-btn")?.addEventListener("click", () => closeDialog("password-modal"));
    $("cancel-password-modal-btn")?.addEventListener("click", () => closeDialog("password-modal"));
    $("change-password-form")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      try {
        await apiFetch("/api/me/password", {
          method: "POST",
          body: JSON.stringify({
            currentPassword: $("pw-current").value,
            newPassword: $("pw-new").value
          })
        });
        closeDialog("password-modal");
        showToast("Password updated successfully");
      } catch (err) {
        showToast(err.message, "error");
      }
    });
}

function bindEvents() {
  bindCoreEvents();
  bindContentEvents();
  bindManagementEvents();
}

async function loadUpdatePrefs() {
  try {
    const prefs = await apiFetch("/api/updates/prefs");
    const row = $("web-update-autocheck-row");
    const chk = $("web-update-autocheck");
    if (!row || !chk) return;
    if (prefs.isPlayStore) {
      row.classList.add("hidden");
      return;
    }
    row.classList.remove("hidden");
    chk.checked = !!prefs.autoCheckEnabled;
    chk.disabled = !hasPerm("MANAGE_HOST");
  } catch (err) {
    console.warn("Failed to load update preferences", err);
  }
}

async function checkAutoGitHubUpdate() {
  try {
    const prefs = await apiFetch("/api/updates/prefs");
    if (prefs.isPlayStore || !prefs.autoCheckEnabled) return;
    const res = await apiFetch("/api/updates/check");
    if (res.status !== "UPDATE_AVAILABLE") return;
    if (prefs.ignoredVersion && prefs.ignoredVersion === res.latestTag) return;
    state.pendingUpdateTag = res.latestTag || "";
    const verEl = $("gh-update-versions");
    if (verEl) {
      verEl.textContent = `v${res.currentVersion || ""} -> ${res.latestTag || ""}${res.releaseName ? ` (${res.releaseName})` : ""}`;
    }
    const notesEl = $("gh-update-notes");
    if (notesEl) {
      const notes = (res.releaseNotes || "").trim();
      notesEl.textContent = notes || "A new MineServe release is available on GitHub.";
    }
    const openBtn = $("gh-update-open-btn");
    if (openBtn && res.htmlUrl && /^https?:\/\//i.test(res.htmlUrl)) {
      openBtn.href = res.htmlUrl;
    }
    $("github-update-modal")?.showModal();
  } catch (err) {
    console.warn("Auto GitHub update check skipped", err);
  }
}

initTheme();
bindEvents();
checkAuth();
