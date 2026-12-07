"use strict";

function bindCoreEvents() {
    if (typeof bindCodeEditorEvents === "function") bindCodeEditorEvents();
    $("login-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      $("login-error").classList.add("hidden");
      $("login-btn").disabled = true;
      try {
        const loginRes = await apiFetch("/api/login", {
          method: "POST",
          body: JSON.stringify({
            username: $("login-user").value.trim(),
            password: $("login-pass").value
          })
        });
        $("login-pass").value = "";
        if (loginRes.user) {
          state.currentUser = { ...loginRes.user, permissions: loginRes.permissions || [] };
          applyUserPermissionsUi();
          showApp();
        } else {
          await checkAuth();
        }
      } catch (err) {
        $("login-error").textContent = err.message;
        $("login-error").classList.remove("hidden");
      } finally {
        $("login-btn").disabled = false;
      }
    });

    const closeAccountPopover = () => {
      $("account-popover-menu")?.classList.add("hidden");
      $("current-user-pill")?.setAttribute("aria-expanded", "false");
    };

    $("current-user-pill")?.addEventListener("click", (e) => {
      e.stopPropagation();
      const menu = $("account-popover-menu");
      if (!menu) return;
      const isHidden = menu.classList.toggle("hidden");
      $("current-user-pill")?.setAttribute("aria-expanded", isHidden ? "false" : "true");
    });

    document.addEventListener("click", (e) => {
      const wrap = document.querySelector(".account-profile-wrap");
      if (wrap && !wrap.contains(e.target)) {
        closeAccountPopover();
      }
    });

    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape") closeAccountPopover();
    });

    document.querySelectorAll("[data-theme-choice]").forEach((btn) => {
      btn.addEventListener("click", () => {
        applyTheme(btn.dataset.themeChoice);
      });
    });

    $("logout-btn").addEventListener("click", async () => {
      closeAccountPopover();
      try { await apiFetch("/api/logout", { method: "POST" }); } catch (_) { /* Clear local session even if server logout fails */ }
      showLogin();
    });

    const openDrawer = () => {
      $("sidebar")?.classList.add("open");
      $("sidebar-backdrop")?.classList.add("open");
    };
    const closeDrawer = () => {
      $("sidebar")?.classList.remove("open");
      $("sidebar-backdrop")?.classList.remove("open");
    };
    $("mobile-menu-btn")?.addEventListener("click", openDrawer);
    $("mobile-close-sidebar")?.addEventListener("click", closeDrawer);
    $("sidebar-backdrop")?.addEventListener("click", closeDrawer);

    document.querySelectorAll(".tab-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        setActiveTab(btn.dataset.tab);
      });
    });

    document.querySelectorAll(".m3-segmented-btn[data-subtab]").forEach((btn) => {
      btn.addEventListener("click", () => {
        setActiveTab(btn.dataset.parentTab, btn.dataset.subtab);
      });
    });

    $("macro-modal-close-btn")?.addEventListener("click", () => $("macro-editor-modal")?.close());
    $("macro-reset-btn")?.addEventListener("click", async () => {
      const ok = await showConfirmDialog({
        title: "Reset Console Macros",
        message: "Restore the default console macros?",
        confirmText: "Reset"
      });
      if (!ok) return;
      try {
        const data = await apiFetch("/api/macros/reset", { method: "POST" });
        state.consoleMacros = Array.isArray(data.macros) ? data.macros : [];
        renderConsoleMacros();
        renderMacroEditorList();
        showToast("Macros reset to defaults");
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("macro-add-form")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      const label = $("macro-label-input").value.trim();
      const command = $("macro-cmd-input").value.trimStart();
      const autoExecute = $("macro-auto-chk").checked;
      if (!label || !command) return;
      const existing = Array.isArray(state.consoleMacros) ? state.consoleMacros : [];
      try {
        await saveConsoleMacros([...existing, { id: "", label, command, autoExecute }]);
        $("macro-label-input").value = "";
        $("macro-cmd-input").value = "";
        $("macro-auto-chk").checked = true;
        showToast(`Added macro "${label}"`);
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    // Server lifecycle controls
    const requestStartSelectedServer = async (payload = {}) => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/start`, {
          method: "POST",
          body: JSON.stringify(payload)
        });
        showToast(payload.newPort ? `Updated port to ${payload.newPort} and started server` : "Start requested");
        await loadServers();
        loadServerDetails();
      } catch (err) {
        if (err.status === 409 && err.data && err.data.portConflict) {
          const suggested = String(err.data.suggestedPort || "");
          const currentPort = Number(err.data.port || 0);
          const input = await showPromptDialog({
            title: `Port ${currentPort} Already in Use`,
            message: `${err.data.error} Enter a free port below to change and start, or keep ${currentPort} to force start anyway.`,
            placeholder: suggested,
            defaultValue: suggested,
            inputType: "number",
            confirmText: "Change Port & Start"
          });
          if (input === null) return;
          const parsed = parseInt(String(input).trim(), 10);
          if (!Number.isInteger(parsed) || parsed < 1 || parsed > 65535) {
            showToast("Enter a valid port between 1 and 65535", "error");
            return;
          }
          if (parsed === currentPort) {
            const forceOk = await showConfirmDialog({
              title: "Start Anyway?",
              message: `Port ${currentPort} appears busy. Attempt to start anyway?`,
              confirmText: "Start Anyway",
              destructive: true
            });
            if (forceOk) await requestStartSelectedServer({ force: true });
            return;
          }
          await requestStartSelectedServer({ newPort: parsed });
          return;
        }
        showToast(err.message, "error");
      }
    };

    $("btn-start").addEventListener("click", () => requestStartSelectedServer({}));
    $("btn-stop").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/stop`, { method: "POST" });
        showToast("Stop requested");
        loadServerDetails();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("btn-restart").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/restart`, { method: "POST" });
        showToast("Restart requested");
        loadServerDetails();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("btn-copy-public-addr")?.addEventListener("click", () => {
      const addr = $("btn-copy-public-addr")?.dataset?.addr || "";
      if (addr) {
        copyTextToClipboard(addr, "public address");
      } else {
        setActiveTab("management", "settings");
      }
    });
    $("btn-copy-local-addr")?.addEventListener("click", () => {
      const addr = $("btn-copy-local-addr")?.dataset?.addr || "";
      copyTextToClipboard(addr, "LAN address");
    });
    $("btn-copy-tunnel-error")?.addEventListener("click", () => {
      const errMsg = $("btn-copy-tunnel-error")?.dataset?.error || "";
      copyTextToClipboard(errMsg, "tunnel error");
    });
    $("btn-open-network-tab")?.addEventListener("click", () => {
      setActiveTab("management", "settings");
    });
    $("btn-share-server")?.addEventListener("click", openShareModal);
    $("share-modal-close-btn")?.addEventListener("click", () => $("share-server-modal")?.close());
    $("share-tab-public")?.addEventListener("click", () => {
      state.shareTab = "public";
      renderShareModal();
    });
    $("share-tab-lan")?.addEventListener("click", () => {
      state.shareTab = "lan";
      renderShareModal();
    });
    $("share-copy-java-btn")?.addEventListener("click", () => {
      const endpoint = state.shareTab === "public" ? state.shareData?.public : state.shareData?.lan;
      if (endpoint?.address) copyTextToClipboard(endpoint.address, "server address");
    });
    $("share-copy-bedrock-btn")?.addEventListener("click", () => {
      const endpoint = state.shareTab === "public" ? state.shareData?.public : state.shareData?.lan;
      if (endpoint?.bedrockLink) copyTextToClipboard(endpoint.bedrockLink, "Bedrock link");
    });
    $("share-copy-invite-btn")?.addEventListener("click", () => {
      const endpoint = state.shareTab === "public" ? state.shareData?.public : state.shareData?.lan;
      if (endpoint?.inviteText) copyTextToClipboard(endpoint.inviteText, "server invite");
    });
    $("share-open-network-btn")?.addEventListener("click", () => {
      $("share-server-modal")?.close();
      setActiveTab("management", "settings");
    });
    $("set-ram")?.addEventListener("input", (e) => {
      const disp = $("set-ram-display");
      if (disp) disp.textContent = formatRamValue(e.target.value);
    });
    $("create-ram")?.addEventListener("input", (e) => {
      const disp = $("create-ram-display");
      if (disp) disp.textContent = formatRamValue(e.target.value);
    });

    // Console
    $("console-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const input = $("console-input");
      const cmd = input.value.trim();
      if (!cmd || !state.selectedServerId) return;
      state.cmdHistory.unshift(cmd);
      if (state.cmdHistory.length > 50) state.cmdHistory.pop();
      state.cmdHistoryIdx = -1;
      input.value = "";
      renderConsoleAutocomplete();
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/console`, {
          method: "POST",
          body: JSON.stringify({ command: cmd })
        });
        setTimeout(loadConsole, 200);
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    $("console-input").addEventListener("input", renderConsoleAutocomplete);
    $("console-input").addEventListener("keydown", (e) => {
      if (e.key === "Tab" && Array.isArray(state.consoleSuggestions) && state.consoleSuggestions.length > 0) {
        e.preventDefault();
        e.target.value = applyConsoleCommandSuggestion(e.target.value, state.consoleSuggestions[0]);
        renderConsoleAutocomplete();
      } else if (e.key === "Escape") {
        state.consoleSuggestions = [];
        const bar = $("console-autocomplete");
        if (bar) {
          bar.classList.add("hidden");
          bar.textContent = "";
        }
      } else if (e.key === "ArrowUp" && state.cmdHistory.length > 0) {
        e.preventDefault();
        state.cmdHistoryIdx = Math.min(state.cmdHistoryIdx + 1, state.cmdHistory.length - 1);
        e.target.value = state.cmdHistory[state.cmdHistoryIdx];
        renderConsoleAutocomplete();
      } else if (e.key === "ArrowDown") {
        e.preventDefault();
        state.cmdHistoryIdx = Math.max(state.cmdHistoryIdx - 1, -1);
        e.target.value = state.cmdHistoryIdx >= 0 ? state.cmdHistory[state.cmdHistoryIdx] : "";
        renderConsoleAutocomplete();
      }
    });

    // Files
    $("files-up-btn").addEventListener("click", () => {
      if (!state.currentPath) return;
      const parts = state.currentPath.split("/").filter(Boolean);
      parts.pop();
      loadFiles(parts.join("/"));
    });
    $("files-refresh-btn").addEventListener("click", () => loadFiles(state.currentPath));
    $("editor-close-btn").addEventListener("click", closeFileEditor);
    $("editor-save-btn").addEventListener("click", async () => {
      if (!state.selectedServerId || !state.editingFile) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/files/write`, {
          method: "POST",
          body: JSON.stringify({ path: state.editingFile, content: $("editor-textarea").value })
        });
        showToast("File saved");
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    // Settings
    $("settings-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/settings`, {
          method: "POST",
          body: JSON.stringify({
            server: {
              name: $("set-name").value.trim(),
              allocatedRamMb: parseInt($("set-ram").value, 10) || 2048,
              javaVersion: parseInt($("set-java").value, 10) || 21,
              port: parseInt($("set-port").value, 10) || 25565,
              jvmArgs: $("set-jvm-args").value.trim(),
              autoStart: $("set-autostart").checked,
              eulaAccepted: $("set-eula").checked
            },
            properties: {
              motd: $("prop-motd").value,
              serverPort: parseInt($("set-port").value, 10) || 25565,
              maxPlayers: parseInt($("prop-max-players").value, 10) || 20,
              gamemode: $("prop-gamemode").value,
              difficulty: $("prop-difficulty").value,
              viewDistance: parseInt($("prop-view-distance").value, 10) || 10,
              simulationDistance: parseInt($("prop-sim-distance").value, 10) || 8,
              levelName: $("prop-level-name").value.trim() || "world",
              levelSeed: $("prop-level-seed").value,
              pvp: $("prop-pvp").checked,
              hardcore: $("prop-hardcore").checked,
              onlineMode: $("prop-online-mode").checked,
              whiteList: $("prop-whitelist").checked,
              enforceWhitelist: $("prop-enforce-whitelist").checked,
              enableCommandBlock: $("prop-cmd-block").checked,
              spawnMonsters: $("prop-spawn-monsters").checked,
              spawnAnimals: $("prop-spawn-animals").checked,
              spawnNpcs: $("prop-spawn-npcs").checked,
              allowFlight: $("prop-allow-flight").checked,
              allowNether: $("prop-allow-nether").checked,
              forceGamemode: $("prop-force-gamemode").checked
            }
          })
        });
        showToast("Settings saved");
        await loadServers();
        await loadServerDetails();
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    $("delete-server-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      const srv = state.servers.find((s) => s.id === state.selectedServerId);
      const ok = await showConfirmDialog({
        title: "Delete Server",
        message: `Delete server "${srv?.name || state.selectedServerId}"? This removes all world data permanently.`,
        confirmText: "Delete Server",
        destructive: true
      });
      if (!ok) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/delete`, { method: "POST" });
        showToast("Server deleted");
        selectServer(null);
        await loadServers();
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    // Password visibility toggles
    document.querySelectorAll(".password-toggle-btn[data-toggle-password]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const input = $(btn.dataset.togglePassword);
        if (!input) return;
        const show = input.type === "password";
        input.type = show ? "text" : "password";
        btn.setAttribute("aria-label", show ? "Hide password" : "Show password");
      });
    });

    // Native <dialog> backdrop click-to-close (except session-expired-modal)
    document.querySelectorAll("dialog.m3-dialog-native").forEach((dlg) => {
      if (dlg.id === "session-expired-modal") return;
      dlg.addEventListener("click", (e) => {
        if (e.target === dlg) dlg.close();
      });
    });

    $("session-expired-signin-btn")?.addEventListener("click", () => {
      showLogin();
    });

    // Players Unified Filter & Quick Actions
    document.querySelectorAll("#player-filter-chips [data-player-filter]").forEach((chip) => {
      chip.addEventListener("click", () => {
        state.playersFilter = chip.dataset.playerFilter || "online";
        document.querySelectorAll("#player-filter-chips [data-player-filter]").forEach((c) => {
          c.classList.toggle("active", c === chip);
        });
        renderPlayersRoster();
      });
    });

    $("players-roster-search")?.addEventListener("input", (e) => {
      state.playersSearch = e.target.value || "";
      renderPlayersRoster();
    });

    document.querySelectorAll("[data-player-quick]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const target = ($("player-quick-target")?.value || "").trim();
        if (!target) {
          showToast("Enter a player username or IP address first", "error");
          return;
        }
        const act = btn.dataset.playerQuick;
        if (act === "op") await playerListAction("ops", { action: "add", name: target, level: 4 });
        else if (act === "deop") await playerListAction("ops", { action: "remove", name: target });
        else if (act === "whitelist") await playerListAction("whitelist", { action: "add", name: target });
        else if (act === "kick") {
          const ok = await showConfirmDialog({ title: "Kick Player", message: `Kick ${target} from the server?`, confirmText: "Kick", destructive: true });
          if (ok) await playerListAction("kick", { name: target, reason: "Kicked via Web Admin" });
        } else if (act === "ban") {
          const ok = await showConfirmDialog({ title: "Ban Player", message: `Permanently ban ${target}?`, confirmText: "Ban", destructive: true });
          if (ok) await playerListAction("ban", { action: "add", name: target, reason: "Banned via Web Admin" });
        } else if (act === "pardon") {
          await playerListAction("ban", { action: "remove", name: target });
        } else if (act === "banip") {
          const ok = await showConfirmDialog({ title: "Ban IP Address", message: `Ban IP address ${target}?`, confirmText: "Ban IP", destructive: true });
          if (ok) await playerListAction("ban-ip", { action: "add", ip: target, reason: "Banned IP via Web Admin" });
        }
        $("player-quick-target").value = "";
      });
    });

    $("close-player-action-modal")?.addEventListener("click", () => closeDialog("player-action-modal"));
    document.querySelectorAll("[data-gm]").forEach((btn) => {
      btn.addEventListener("click", () => {
        if (state.managingPlayer) playerListAction("gamemode", { name: state.managingPlayer, mode: btn.dataset.gm });
      });
    });
    $("pa-tp-player-btn")?.addEventListener("click", () => {
      const target = ($("pa-tp-player")?.value || "").trim();
      if (!target) { showToast("Select a target player", "error"); return; }
      if (state.managingPlayer) playerListAction("teleport", { name: state.managingPlayer, target });
    });
    $("pa-tp-coords-btn")?.addEventListener("click", () => {
      const x = ($("pa-tp-x")?.value || "").trim();
      const y = ($("pa-tp-y")?.value || "").trim();
      const z = ($("pa-tp-z")?.value || "").trim();
      if (state.managingPlayer) playerListAction("teleport", { name: state.managingPlayer, x, y, z });
    });
    document.querySelectorAll("[data-give-item]").forEach((btn) => {
      btn.addEventListener("click", () => {
        if ($("pa-give-item")) $("pa-give-item").value = btn.dataset.giveItem || "minecraft:diamond";
      });
    });
    $("pa-give-btn")?.addEventListener("click", () => {
      const item = ($("pa-give-item")?.value || "").trim();
      const amount = parseInt($("pa-give-amount")?.value || "1", 10);
      if (state.managingPlayer && item) playerListAction("give", { name: state.managingPlayer, item, amount });
    });
    document.querySelectorAll("[data-ban-reason]").forEach((btn) => {
      btn.addEventListener("click", () => {
        if ($("pa-mod-reason")) $("pa-mod-reason").value = btn.dataset.banReason || "";
      });
    });
    $("pa-kick-btn")?.addEventListener("click", async () => {
      if (!state.managingPlayer) return;
      const reason = ($("pa-mod-reason")?.value || "").trim() || "Kicked via Web Admin";
      await playerListAction("kick", { name: state.managingPlayer, reason });
      closeDialog("player-action-modal");
    });
    $("pa-ban-btn")?.addEventListener("click", async () => {
      if (!state.managingPlayer) return;
      const reason = ($("pa-mod-reason")?.value || "").trim() || "Banned via Web Admin";
      await playerListAction("ban", { action: "add", name: state.managingPlayer, reason });
      closeDialog("player-action-modal");
    });

    $("plugins-filter-input")?.addEventListener("input", (e) => {
      state.pluginsFilter = e.target.value || "";
      renderInstalledPlugins();
    });

    $("world-seed-copy-btn")?.addEventListener("click", () => {
      const seed = ($("world-seed-input")?.value || "").trim();
      if (!seed) {
        showToast("World seed is random (empty)", "error");
        return;
      }
      copyTextToClipboard(seed, "world seed");
    });

    $("world-rules-save-btn")?.addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      try {
        if ($("prop-level-seed")) $("prop-level-seed").value = $("world-seed-input")?.value || "";
        if ($("prop-difficulty")) $("prop-difficulty").value = $("world-difficulty")?.value || "normal";
        if ($("prop-gamemode")) $("prop-gamemode").value = $("world-gamemode")?.value || "survival";
        if ($("prop-allow-nether")) $("prop-allow-nether").checked = !!$("world-allow-nether")?.checked;
        if ($("prop-spawn-monsters")) $("prop-spawn-monsters").checked = !!$("world-spawn-monsters")?.checked;
        $("settings-form")?.requestSubmit();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
}
