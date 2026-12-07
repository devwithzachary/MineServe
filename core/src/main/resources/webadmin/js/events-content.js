"use strict";

function bindContentEvents() {
    // Performance, Automation, World, Live Map, Network, Backups, Plugins
    $("apply-aikar-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/performance/aikar`, { method: "POST" });
        showToast("Aikar's G1GC flags applied");
        loadPerformance();
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    $("automation-power-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/automation`, {
          method: "POST",
          body: JSON.stringify({
            idleSleepEnabled: $("auto-idle-sleep").checked,
            idleSleepTimeoutMinutes: parseInt($("auto-idle-mins").value, 10) || 10,
            autoWakeOnPing: $("auto-wake-ping").checked
          })
        });
        showToast("Automation settings saved");
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    const updateTaskFormFields = () => {
      const freq = $("task-freq")?.value || "INTERVAL";
      const taskType = $("task-type")?.value || "WORLD_BACKUP";
      const isTimeBased = freq === "DAILY_TIME" || freq === "EVERY_X_DAYS" || freq === "WEEKLY_DAYS";
      $("task-interval")?.classList.toggle("hidden", freq !== "INTERVAL");
      $("task-time")?.classList.toggle("hidden", !isTimeBased);
      $("task-day-interval")?.classList.toggle("hidden", freq !== "EVERY_X_DAYS");
      $("task-days-wrap")?.classList.toggle("hidden", freq !== "WEEKLY_DAYS");
      $("task-cron")?.classList.toggle("hidden", freq !== "CUSTOM_CRON");
      $("task-retention")?.classList.toggle("hidden", taskType !== "WORLD_BACKUP" && taskType !== "FULL_BACKUP");
      $("task-cmd")?.classList.toggle("hidden", taskType !== "BROADCAST_MESSAGE" && taskType !== "CUSTOM_COMMAND");
    };
    $("task-freq")?.addEventListener("change", updateTaskFormFields);
    $("task-type")?.addEventListener("change", updateTaskFormFields);
    updateTaskFormFields();

    $("automation-task-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.selectedServerId) return;
      const freq = $("task-freq").value;
      const timeParts = ($("task-time")?.value || "04:00").split(":");
      const dailyHour = parseInt(timeParts[0], 10);
      const dailyMinute = parseInt(timeParts[1], 10);
      const daysOfWeek = Array.from(document.querySelectorAll('input[name="task-dow"]:checked'))
        .map((el) => parseInt(el.value, 10))
        .filter((n) => !Number.isNaN(n));
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/automation/tasks/add`, {
          method: "POST",
          body: JSON.stringify({
            name: $("task-name").value.trim(),
            taskType: $("task-type").value,
            frequency: freq,
            intervalMinutes: parseInt($("task-interval").value, 10) || 360,
            dailyHour: Number.isNaN(dailyHour) ? 4 : dailyHour,
            dailyMinute: Number.isNaN(dailyMinute) ? 0 : dailyMinute,
            dayInterval: parseInt($("task-day-interval")?.value, 10) || 2,
            daysOfWeek,
            cronExpression: ($("task-cron")?.value || "").trim(),
            backupRetentionCount: parseInt($("task-retention")?.value, 10) || 5,
            command: $("task-cmd").value.trim()
          })
        });
        $("task-name").value = "";
        $("task-cmd").value = "";
        if ($("task-cron")) $("task-cron").value = "";
        showToast("Scheduled task added");
        loadAutomation();
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    $("perf-clear-chart-btn").addEventListener("click", () => {
      if (!state.selectedServerId) return;
      state.perfHistory[state.selectedServerId] = [];
      renderPerfChart();
    });

    $("world-export-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      const btn = $("world-export-btn");
      btn.disabled = true;
      btn.textContent = "Exporting...";
      try {
        const res = await fetch(`/api/servers/${state.selectedServerId}/world/export`, {
          credentials: "same-origin"
        });
        if (!res.ok) {
          const errJson = await res.json().catch(() => ({}));
          throw new Error(errJson.error || `Export failed (${res.status})`);
        }
        const blob = await res.blob();
        const url = URL.createObjectURL(blob);
        const a = document.createElement("a");
        a.href = url;
        a.download = `${state.selectedServerId}-world.zip`;
        document.body.appendChild(a);
        a.click();
        a.remove();
        URL.revokeObjectURL(url);
        showToast("World exported!");
      } catch (err) {
        showToast(err.message, "error");
      } finally {
        btn.disabled = false;
        btn.textContent = "Export World (.zip)";
      }
    });

    $("world-import-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.selectedServerId) return;
      const fileInput = $("world-import-file");
      const file = fileInput.files && fileInput.files[0];
      if (!file) return;
      const createBackup = $("world-import-backup").checked;
      const btn = $("world-import-btn");
      btn.disabled = true;
      btn.textContent = "Importing...";
      try {
        const res = await fetch(`/api/servers/${state.selectedServerId}/world/import?createBackup=${createBackup}`, {
          method: "POST",
          credentials: "same-origin",
          headers: { "Content-Type": "application/octet-stream" },
          body: file
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.error || `Import failed (${res.status})`);
        showToast(data.message || "World imported successfully!");
        fileInput.value = "";
        loadWorld();
      } catch (err) {
        showToast(err.message, "error");
      } finally {
        btn.disabled = false;
        btn.textContent = "Import World";
      }
    });

    $("optimize-world-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      const threshold = $("prune-threshold").value;
      const pruneNether = $("prune-nether").checked;
      const pruneEnd = $("prune-end").checked;
      const createBackup = $("prune-backup").checked;
      const ok = await showConfirmDialog({
        title: "Run Chunk Pruner",
        message: "Delete uninhabited chunks using the selected threshold? Stop the server first.",
        confirmText: "Run Pruner",
        destructive: true
      });
      if (!ok) return;
      const btn = $("optimize-world-btn");
      btn.disabled = true;
      btn.textContent = "Pruning...";
      try {
        const res = await apiFetch(`/api/servers/${state.selectedServerId}/world/optimize`, {
          method: "POST",
          body: JSON.stringify({ threshold, pruneNether, pruneEnd, createBackup })
        });
        const summary = `Scanned ${res.regionsScanned} regions (${res.scannedChunks || 0} chunks), pruned ${res.chunksPruned} chunks, freed ${formatSize(res.bytesSaved || 0)} (${res.percentFreed || 0}%).`;
        $("prune-last-result").textContent = summary;
        showToast(`Pruned ${res.chunksPruned} chunks (${formatSize(res.bytesSaved || 0)} freed)`);
        loadWorld();
      } catch (err) {
        showToast(err.message, "error");
      } finally {
        btn.disabled = false;
        btn.textContent = "Run Chunk Pruner";
      }
    });

    $("livemap-port-save-btn").addEventListener("click", async () => {
      const p = parseInt($("livemap-port-input").value, 10);
      await saveLiveMapPort(p);
    });

    $("livemap-fullrender-btn")?.addEventListener("click", () => {
      triggerLiveMapRender("start");
    });

    $("livemap-cancelrender-btn")?.addEventListener("click", () => {
      triggerLiveMapRender("cancel");
    });

    $("livemap-install-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      showToast("Installing Squaremap...");
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/livemap/install`, { method: "POST" });
        showToast("Squaremap installed! Restart server to activate.");
        loadLiveMap();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("livemap-uninstall-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      const ok = await showConfirmDialog({
        title: "Uninstall Squaremap",
        message: "Remove Squaremap plugin/mod from this server?",
        confirmText: "Uninstall",
        destructive: true
      });
      if (!ok) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/livemap/uninstall`, { method: "POST" });
        showToast("Squaremap removed");
        loadLiveMap();
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    const sendTunnelAction = async (action) => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/network/tunnel`, {
          method: "POST",
          body: JSON.stringify({
            action,
            provider: $("net-tunnel-provider").value,
            autoStart: $("net-tunnel-autostart").checked,
            customRelayHost: $("net-bore-host").value.trim(),
            customRelayPort: parseInt($("net-bore-port").value, 10) || 7835,
            playitSecret: $("net-playit-secret").value.trim(),
            cloudSubdomain: $("net-cloud-subdomain").value.trim().toLowerCase(),
            cloudRegion: $("net-cloud-region").value,
            cloudDomain: $("net-cloud-domain").value
          })
        });
        showToast(action === "start" ? "Tunnel starting..." : (action === "stop" ? "Tunnel stopped" : "Tunnel settings saved"));
        setTimeout(loadNetwork, 400);
      } catch (err) {
        showToast(err.message, "error");
      }
    };
    $("net-tunnel-provider").addEventListener("change", () => {
      updateTunnelProviderFields();
      if ($("net-tunnel-provider").value === "MINESERVE_CLOUD" && state.cloudLinked) {
        if ($("net-cloud-subdomain").value.trim() === "" && (state.cloudSubdomains || []).length > 0) {
          const first = state.cloudSubdomains[0];
          $("net-cloud-subdomain").value = first.subdomain;
          $("net-cloud-region").value = first.region || "us-east";
          $("net-cloud-domain").value = first.domain || "play.mineserve.app";
          renderCloudClaimedSubdomains();
        }
        loadCloudAccount(true).then(() => {
          if ($("net-tunnel-provider").value === "MINESERVE_CLOUD" &&
              $("net-cloud-subdomain").value.trim() === "" &&
              (state.cloudSubdomains || []).length > 0) {
            const first = state.cloudSubdomains[0];
            $("net-cloud-subdomain").value = first.subdomain;
            $("net-cloud-region").value = first.region || "us-east";
            $("net-cloud-domain").value = first.domain || "play.mineserve.app";
            renderCloudClaimedSubdomains();
          }
        });
      }
    });
    $("net-cloud-subdomain")?.addEventListener("input", renderCloudClaimedSubdomains);
    $("net-cloud-domain")?.addEventListener("change", renderCloudClaimedSubdomains);
    $("tunnel-start-btn").addEventListener("click", () => sendTunnelAction("start"));
    $("tunnel-stop-btn").addEventListener("click", () => sendTunnelAction("stop"));
    $("tunnel-save-btn").addEventListener("click", () => sendTunnelAction("save"));
    $("tunnel-copy-error-btn")?.addEventListener("click", () => {
      const errMsg = $("tunnel-copy-error-btn")?.dataset?.error || "";
      copyTextToClipboard(errMsg, "tunnel error");
    });

    const sendPfAction = async (action) => {
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/network/portforward`, {
          method: "POST",
          body: JSON.stringify({
            action,
            protocol: $("net-pf-protocol").value,
            leaseDurationSeconds: parseInt($("net-pf-lease").value, 10) || 0,
            autoForward: $("net-pf-auto").checked
          })
        });
        showToast(action === "start" ? "Mapping router port..." : (action === "stop" ? "Port released" : "Port forwarding settings saved"));
        setTimeout(loadNetwork, 400);
      } catch (err) {
        showToast(err.message, "error");
      }
    };
    $("pf-start-btn").addEventListener("click", () => sendPfAction("start"));
    $("pf-stop-btn").addEventListener("click", () => sendPfAction("stop"));
    $("pf-save-btn").addEventListener("click", () => sendPfAction("save"));

    $("discord-webhook-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.selectedServerId) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/discord`, {
          method: "POST",
          body: JSON.stringify({
            enabled: $("discord-enabled").checked,
            webhookUrl: $("discord-url").value.trim(),
            notifyServerStart: $("discord-start").checked,
            notifyServerStop: $("discord-stop").checked,
            notifyServerCrash: $("discord-crash").checked,
            notifyPlayerJoin: $("discord-join").checked,
            notifyPlayerLeave: $("discord-leave").checked,
            notifyBackupComplete: $("discord-backup").checked,
            includePlayerSkins: $("discord-skins").checked
          })
        });
        showToast("Discord webhook settings saved");
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    $("discord-test-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      const btn = $("discord-test-btn");
      btn.disabled = true;
      btn.textContent = "Sending...";
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/discord/test`, {
          method: "POST",
          body: JSON.stringify({ webhookUrl: $("discord-url").value.trim() })
        });
        showToast("Test message sent to Discord!");
      } catch (err) {
        showToast(err.message, "error");
      } finally {
        btn.disabled = false;
        btn.textContent = "Test Webhook";
      }
    });

    $("backup-world-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      showToast("Creating world backup...");
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/backups/create`, {
          method: "POST", body: JSON.stringify({ isWorldOnly: true })
        });
        showToast("World backup created");
        loadBackups();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
    $("backup-full-btn").addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      showToast("Creating full server backup...");
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/backups/create`, {
          method: "POST", body: JSON.stringify({ isWorldOnly: false })
        });
        showToast("Full backup created");
        loadBackups();
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    const uploadPluginJarFile = async (file, force = false) => {
      const qs = `name=${encodeURIComponent(file.name)}${force ? "&force=true" : ""}`;
      const res = await fetch(`/api/servers/${state.selectedServerId}/plugins/upload?${qs}`, {
        method: "POST",
        credentials: "same-origin",
        headers: { "Content-Type": "application/octet-stream" },
        body: file
      });
      const data = await res.json().catch(() => ({}));
      if (res.status === 409 && data && data.validationWarning) {
        if (!data.allowOverride) {
          throw new Error(data.error || "Incompatible file cannot be uploaded.");
        }
        const ok = await showConfirmDialog({
          title: data.hasBlockingError ? "Incompatible File Detected" : "Content Upload Warning",
          message: data.error || "This file may not be compatible with the selected server.",
          confirmText: "Upload Anyway",
          destructive: !!data.hasBlockingError
        });
        if (!ok) return null;
        return uploadPluginJarFile(file, true);
      }
      if (!res.ok) throw new Error(data.error || `Upload failed (${res.status})`);
      return data;
    };

    $("plugin-upload-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.selectedServerId) return;
      const input = $("plugin-upload-file");
      const file = input.files && input.files[0];
      if (!file) return;
      const btn = $("plugin-upload-btn");
      btn.disabled = true;
      btn.textContent = "Uploading...";
      try {
        const data = await uploadPluginJarFile(file, false);
        if (!data) return;
        const targetFolder = data.folder ? ` to ${data.folder}/` : "";
        showToast(`Uploaded ${data.fileName || file.name}${targetFolder}`);
        input.value = "";
        loadPlugins();
      } catch (err) {
        showToast(err.message, "error");
      } finally {
        btn.disabled = false;
        btn.textContent = "Upload .jar";
      }
    });

    const uploadModpackFile = async (serverId, file, force = false) => {
      const qs = `name=${encodeURIComponent(file.name)}${force ? "&force=true" : ""}`;
      const res = await fetch(`/api/servers/${serverId}/modpack/import?${qs}`, {
        method: "POST",
        credentials: "same-origin",
        headers: { "Content-Type": "application/octet-stream" },
        body: file
      });
      const startData = await res.json().catch(() => ({}));
      if (res.status === 409 && startData && startData.validationWarning) {
        if (!startData.allowOverride) {
          throw new Error(startData.error || "Incompatible modpack cannot be imported.");
        }
        const ok = await showConfirmDialog({
          title: startData.hasBlockingError ? "Incompatible Modpack Detected" : "Modpack Import Warning",
          message: startData.error || "This modpack may not match the selected server.",
          confirmText: "Import Anyway",
          destructive: !!startData.hasBlockingError
        });
        if (!ok) return null;
        return uploadModpackFile(serverId, file, true);
      }
      if (!res.ok) throw new Error(startData.error || `Import failed (${res.status})`);
      return startData;
    };

    $("modpack-import-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.selectedServerId) return;
      const input = $("modpack-import-file");
      const file = input.files && input.files[0];
      if (!file) return;
      const btn = $("modpack-import-btn");
      const statusEl = $("modpack-import-status");
      btn.disabled = true;
      btn.textContent = "Uploading...";
      statusEl.textContent = "Uploading .mrpack archive...";
      try {
        const serverId = state.selectedServerId;
        const startData = await uploadModpackFile(serverId, file, false);
        if (!startData) {
          statusEl.textContent = "";
          btn.disabled = false;
          btn.textContent = "Import .mrpack";
          return;
        }
        if (!startData.jobId) throw new Error(startData.error || "Modpack import is not available for this server.");

        const jobId = startData.jobId;
        btn.textContent = "Importing...";
        const pollJob = async () => {
          try {
            const job = await apiFetch(`/api/servers/${serverId}/modpack/jobs/${jobId}`);
            statusEl.textContent = `${job.message || "Importing..."} ${job.currentFile ? "(" + job.currentFile + ")" : ""} - ${job.progressPercent || 0}%`;
            if (job.status === "DONE") {
              showToast(job.message || "Modpack imported!");
              input.value = "";
              loadPlugins();
              btn.disabled = false;
              btn.textContent = "Import .mrpack";
            } else if (job.status === "ERROR") {
              showToast(job.error || "Modpack import failed", "error");
              btn.disabled = false;
              btn.textContent = "Import .mrpack";
            } else {
              setTimeout(pollJob, 1000);
            }
          } catch (err) {
            statusEl.textContent = err.message;
            showToast(err.message, "error");
            btn.disabled = false;
            btn.textContent = "Import .mrpack";
          }
        };
        setTimeout(pollJob, 800);
      } catch (err) {
        statusEl.textContent = err.message;
        showToast(err.message, "error");
        btn.disabled = false;
        btn.textContent = "Import .mrpack";
      }
    });

    $("modrinth-search-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.selectedServerId) return;
      const q = $("modrinth-query").value.trim();
      if (!q) return;
      const list = $("modrinth-results-list");
      list.innerHTML = `<div class="player-sub">Searching Modrinth...</div>`;
      try {
        const res = await apiFetch(`/api/servers/${state.selectedServerId}/plugins/search?q=${encodeURIComponent(q)}`);
        const results = res.results || [];
        state.modrinthResults = results;
        if (results.length === 0) {
          list.innerHTML = `<div class="player-sub">No results found.</div>`;
          return;
        }
        list.innerHTML = results.map((r) => `
          <div class="marketplace-card">
            <div style="min-width:0;flex:1;">
              <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
                <strong>${escapeHtml(r.name)}</strong>
                <span class="m3-chip m3-chip--neutral">by ${escapeHtml(r.author)}</span>
              </div>
              <div class="player-sub" style="margin-top:4px;line-height:1.45;">${escapeHtml(r.description)}</div>
            </div>
            <div class="player-actions">
              <button type="button" class="btn btn-ghost btn-sm modrinth-details-btn" data-id="${escapeHtml(r.id)}">Details</button>
              <button type="button" class="btn btn-secondary btn-sm modrinth-install-btn" data-id="${escapeHtml(r.id)}">Install</button>
            </div>
          </div>
        `).join("");
        list.querySelectorAll(".modrinth-details-btn").forEach((b) => {
          b.addEventListener("click", () => {
            const hit = (state.modrinthResults || []).find((item) => item.id === b.dataset.id);
            if (hit) openModrinthDetailsModal(hit);
          });
        });
        list.querySelectorAll(".modrinth-install-btn").forEach((b) => {
          b.addEventListener("click", async () => {
            b.disabled = true;
            b.textContent = "...";
            try {
              const ins = await apiFetch(`/api/servers/${state.selectedServerId}/plugins/install`, {
                method: "POST", body: JSON.stringify({ projectId: b.dataset.id })
              });
              showToast(`Installed ${ins.fileName}`);
              b.textContent = "Installed";
              loadPlugins();
            } catch (err) {
              showToast(err.message, "error");
              b.disabled = false;
              b.textContent = "Install";
            }
          });
        });
      } catch (err) {
        list.innerHTML = `<div class="player-sub">${escapeHtml(err.message)}</div>`;
      }
    });

    $("md-modal-close-btn")?.addEventListener("click", () => $("modrinth-details-modal")?.close());
    $("md-close-footer-btn")?.addEventListener("click", () => $("modrinth-details-modal")?.close());
    $("md-install-btn")?.addEventListener("click", async () => {
      const proj = state.activeModrinthProject;
      if (!proj || !state.selectedServerId) return;
      const btn = $("md-install-btn");
      btn.disabled = true;
      btn.textContent = "Installing...";
      try {
        const ins = await apiFetch(`/api/servers/${state.selectedServerId}/plugins/install`, {
          method: "POST",
          body: JSON.stringify({ projectId: proj.id })
        });
        showToast(`Installed ${ins.fileName}`);
        btn.textContent = "Installed";
        loadPlugins();
      } catch (err) {
        showToast(err.message, "error");
        btn.disabled = false;
        btn.textContent = "Install";
      }
    });
}
