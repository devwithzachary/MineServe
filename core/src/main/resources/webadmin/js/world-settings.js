"use strict";

async function loadSettings() {
  if (!state.selectedServerId) return;
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/settings`);
    state.cachedSettings = data;
    const srv = data.server || {};
    const props = data.properties || {};

    $("set-name").value = srv.name || "";
    configureRamSlider("set-ram", srv.allocatedRamMb || getDeviceRamBounds().defaultMb);
    $("set-java").value = String(srv.javaVersion || 21);
    $("set-port").value = props.serverPort || srv.port || 25565;
    $("set-jvm-args").value = srv.jvmArgs || "";
    $("set-autostart").checked = !!srv.autoStart;
    $("set-eula").checked = !!srv.eulaAccepted;

    $("prop-motd").value = props.motd || "";
    $("prop-max-players").value = props.maxPlayers ?? 20;
    $("prop-gamemode").value = props.gamemode || "survival";
    $("prop-difficulty").value = props.difficulty || "normal";
    $("prop-view-distance").value = props.viewDistance ?? 10;
    $("prop-sim-distance").value = props.simulationDistance ?? 8;
    $("prop-level-name").value = props.levelName || "world";
    $("prop-level-seed").value = props.levelSeed || "";

    $("prop-pvp").checked = !!props.pvp;
    $("prop-hardcore").checked = !!props.hardcore;
    $("prop-online-mode").checked = !!props.onlineMode;
    $("prop-whitelist").checked = !!props.whiteList;
    $("prop-enforce-whitelist").checked = !!props.enforceWhitelist;
    $("prop-cmd-block").checked = !!props.enableCommandBlock;
    $("prop-spawn-monsters").checked = !!props.spawnMonsters;
    $("prop-spawn-animals").checked = !!props.spawnAnimals;
    $("prop-spawn-npcs").checked = !!props.spawnNpcs;
    $("prop-allow-flight").checked = !!props.allowFlight;
    $("prop-allow-nether").checked = !!props.allowNether;
    $("prop-force-gamemode").checked = !!props.forceGamemode;

    if ($("world-seed-input")) $("world-seed-input").value = props.levelSeed || "";
    if ($("world-difficulty")) $("world-difficulty").value = props.difficulty || "normal";
    if ($("world-gamemode")) $("world-gamemode").value = props.gamemode || "survival";
    if ($("world-allow-nether")) $("world-allow-nether").checked = !!props.allowNether;
    if ($("world-spawn-monsters")) $("world-spawn-monsters").checked = !!props.spawnMonsters;
  } catch (e) {
    showToast(e.message, "error");
  }
}

// Players

async function loadAutomation() {
  if (!state.selectedServerId) return;
  try {
    const a = await apiFetch(`/api/servers/${state.selectedServerId}/automation`);
    $("auto-idle-sleep").checked = !!a.idleSleepEnabled;
    $("auto-idle-mins").value = a.idleSleepTimeoutMinutes || 10;
    $("auto-wake-ping").checked = !!a.autoWakeOnPing;

    const list = $("automation-tasks-list");
    const tasks = a.scheduledTasks || [];
    if (tasks.length === 0) {
      list.innerHTML = `<div class="player-sub" style="padding:14px;">No scheduled tasks configured.</div>`;
      return;
    }
    list.innerHTML = tasks.map((t) => `
      <div class="m3-table-row">
        <div>
          <div><strong>${escapeHtml(t.name)}</strong> <span class="m3-chip m3-chip--neutral">${escapeHtml(t.taskTypeDisplay)}</span></div>
          <div class="player-sub mono" style="margin-top:2px;">${escapeHtml(t.frequencyDescription)}</div>
        </div>
        <div class="player-actions">
          <button class="btn btn-secondary btn-sm task-toggle-btn" data-id="${escapeHtml(t.id)}">${t.enabled ? "Disable" : "Enable"}</button>
          <button class="btn btn-danger btn-sm task-del-btn" data-id="${escapeHtml(t.id)}">Delete</button>
        </div>
      </div>
    `).join("");

    list.querySelectorAll(".task-toggle-btn").forEach((b) => {
      b.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/automation/tasks/toggle`, {
            method: "POST", body: JSON.stringify({ taskId: b.dataset.id })
          });
          loadAutomation();
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });
    list.querySelectorAll(".task-del-btn").forEach((b) => {
      b.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/automation/tasks/delete`, {
            method: "POST", body: JSON.stringify({ taskId: b.dataset.id })
          });
          loadAutomation();
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });
  } catch (e) {
    showToast(e.message, "error");
  }
}

// World
async function loadWorld() {
  if (!state.selectedServerId) return;
  try {
    const w = await apiFetch(`/api/servers/${state.selectedServerId}/world`);
    $("world-level-name").textContent = w.levelName || "world";
    $("world-totals").textContent = `Total Size: ${formatSize(w.totalSizeBytes || 0)} · Estimated Chunks: ${w.totalEstimatedChunks || 0}`;
    const list = $("world-dimensions-list");
    list.innerHTML = (w.dimensions || []).map((d) => `
      <div class="m3-card" style="background:var(--md-sys-color-surface-container-low);display:flex;flex-direction:column;justify-content:space-between;gap:10px;">
        <div>
          <div style="font-size:15px;font-weight:700;">${escapeHtml(d.displayName)}</div>
          <div class="dimension-size">${d.exists ? formatSize(d.sizeBytes) : "0 B"}</div>
          <div class="player-sub mono">${d.exists ? `${d.regionFileCount} regions | ${d.estimatedChunks} chunks` : "Not generated yet"}</div>
        </div>
        <button class="btn btn-danger btn-sm btn-full dim-reset-btn" data-dim="${escapeHtml(d.type)}" ${d.exists ? "" : "disabled"}>Reset ${escapeHtml(d.displayName)}</button>
      </div>
    `).join("");

    list.querySelectorAll(".dim-reset-btn").forEach((b) => {
      b.addEventListener("click", async () => {
        const ok = await showConfirmDialog({
          title: "Reset Dimension",
          message: `Reset ${b.dataset.dim}? A world backup will be created automatically first.`,
          confirmText: "Reset Dimension",
          destructive: true
        });
        if (!ok) return;
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/world/reset`, {
            method: "POST", body: JSON.stringify({ dimension: b.dataset.dim, createBackup: true })
          });
          showToast("Dimension reset complete");
          loadWorld();
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });
  } catch (e) {
    showToast(e.message, "error");
  }
  loadPregenStatus();
  loadRegions();
}

async function loadPregenStatus() {
  if (!state.selectedServerId) return;
  try {
    const p = await apiFetch(`/api/servers/${state.selectedServerId}/world/pregen`);
    $("pregen-status-text").textContent = p.isRunning ? `${p.statusMessage} (${p.percent}%)` : (p.statusMessage || "Idle");
    $("pregen-start-btn").classList.toggle("hidden", !!p.isRunning);
    $("pregen-stop-btn").classList.toggle("hidden", !p.isRunning);
  } catch (err) { console.warn("WebUI background request failed", err); }
}

async function loadRegions() {
  if (!state.selectedServerId) return;
  const list = $("regions-list");
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/world/regions`);
    const regions = data.regions || [];
    if (regions.length === 0) {
      list.innerHTML = `<div class="player-sub" style="padding:14px;">No .mca region files found.</div>`;
      return;
    }
    list.innerHTML = regions.map((r) => `
      <div class="m3-table-row">
        <div>
          <div class="mono"><strong>${escapeHtml(r.fileName)}</strong></div>
          <div class="player-sub mono">${escapeHtml(r.dimensionName)} | ${r.chunkCount}/1024 chunks | ${formatSize(r.sizeBytes)}</div>
        </div>
        <button class="btn btn-danger btn-sm region-del-btn" data-dim="${escapeHtml(r.dimension)}" data-file="${escapeHtml(r.fileName)}">Delete</button>
      </div>
    `).join("");
    list.querySelectorAll(".region-del-btn").forEach((b) => {
      b.addEventListener("click", async () => {
        const ok = await showConfirmDialog({
          title: "Delete Region File",
          message: `Delete ${b.dataset.file}? Stop the server first.`,
          confirmText: "Delete",
          destructive: true
        });
        if (!ok) return;
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/world/regions/delete`, {
            method: "POST", body: JSON.stringify({ dimension: b.dataset.dim, fileName: b.dataset.file })
          });
          showToast(`Deleted ${b.dataset.file}`);
          loadWorld();
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });
  } catch (err) {
    list.innerHTML = `<div class="player-sub">${escapeHtml(err.message)}</div>`;
  }
}

// Live Map
async function loadLiveMap() {
  if (!state.selectedServerId) return;
  try {
    const m = await apiFetch(`/api/servers/${state.selectedServerId}/livemap`);
    const frame = $("livemap-frame");
    const installBtn = $("livemap-install-btn");
    const openBtn = $("livemap-open-btn");
    const uninstallBtn = $("livemap-uninstall-btn");
    const portRow = $("livemap-port-row");
    const portInput = $("livemap-port-input");
    const conflictBanner = $("livemap-conflict-banner");

    const canEditMap = hasPerm("SERVER_SETTINGS_WRITE");
    installBtn.classList.toggle("hidden", !canEditMap || m.installed || !m.supportsPluginsOrMods);
    uninstallBtn.classList.toggle("hidden", !canEditMap || !m.installed);
    portRow.classList.toggle("hidden", !canEditMap || !m.installed);
    if (m.installed && document.activeElement !== portInput) {
      portInput.value = m.port;
    }

    const showMap = m.installed && m.isServerRunning && !m.portConflict;
    openBtn.classList.toggle("hidden", !showMap);
    $("livemap-render-bar")?.classList.toggle("hidden", !canEditMap || !showMap);
    const emptyBox = $("livemap-empty-state");
    const emptyDesc = $("livemap-empty-desc");

    if (!m.installed) {
      const msg = m.supportsPluginsOrMods
        ? "Squaremap is not installed on this server."
        : "This server software does not support Squaremap.";
      $("livemap-status-text").textContent = msg;
      if (emptyDesc) emptyDesc.textContent = msg;
      emptyBox?.classList.remove("hidden");
      conflictBanner.classList.add("hidden");
      frame.classList.add("hidden");
      frame.src = "about:blank";
    } else if (m.portConflict) {
      const suggested = m.suggestedPort || 8081;
      $("livemap-status-text").textContent = `Port conflict: Squaremap is on port ${m.port}, which is used by Web Admin.`;
      emptyBox?.classList.add("hidden");
      conflictBanner.innerHTML = `
        <span>Squaremap cannot run on port ${m.port} while the Web Admin panel is using it. Switch Squaremap to port ${suggested} and restart the Minecraft server.</span>
        <button type="button" id="livemap-fix-port-btn" class="btn btn-primary btn-sm">Switch to Port ${suggested}</button>
      `;
      conflictBanner.classList.remove("hidden");
      $("livemap-fix-port-btn").addEventListener("click", async () => {
        await saveLiveMapPort(suggested);
      });
      frame.classList.add("hidden");
      frame.src = "about:blank";
    } else if (!m.isServerRunning) {
      conflictBanner.classList.add("hidden");
      const msg = `${m.pluginName} is installed (port ${m.port}). Start the server to view the live map.`;
      $("livemap-status-text").textContent = msg;
      if (emptyDesc) emptyDesc.textContent = msg;
      emptyBox?.classList.remove("hidden");
      frame.classList.add("hidden");
      frame.src = "about:blank";
    } else {
      conflictBanner.classList.add("hidden");
      emptyBox?.classList.add("hidden");
      const mapUrl = `${window.location.protocol}//${window.location.hostname}:${m.port}`;
      $("livemap-status-text").textContent = `${m.pluginName} active at ${mapUrl}`;
      openBtn.onclick = () => window.open(mapUrl, "_blank", "noopener");
      if (frame.src !== mapUrl) frame.src = mapUrl;
      frame.classList.remove("hidden");
    }
  } catch (e) {
    showToast(e.message, "error");
  }
}

async function saveLiveMapPort(port) {
  if (!state.selectedServerId) return;
  try {
    await apiFetch(`/api/servers/${state.selectedServerId}/livemap/port`, {
      method: "POST",
      body: JSON.stringify({ port: Number(port) })
    });
    showToast(`Squaremap port set to ${port}. Restart the server to apply.`);
    loadLiveMap();
  } catch (err) {
    showToast(err.message, "error");
  }
}

async function triggerLiveMapRender(action) {
  if (!state.selectedServerId) return;
  const dimension = $("livemap-render-dimension")?.value || "OVERWORLD";
  if (action === "start") {
    const ok = await showConfirmDialog({
      title: "Render Full World Map?",
      message: "Rendering all generated chunks increases CPU usage while Squaremap builds the map tiles.",
      confirmText: "Start Render"
    });
    if (!ok) return;
  }
  try {
    const res = await apiFetch(`/api/servers/${state.selectedServerId}/livemap/render`, {
      method: "POST",
      body: JSON.stringify({ action, dimension })
    });
    if (action === "cancel") {
      showToast(`Cancelled active map render for ${res.world || dimension}.`);
    } else {
      showToast(`Started full map render for ${res.world || dimension}.`);
    }
  } catch (err) {
    showToast(err.message, "error");
  }
}

// Network (Tunnels & Port Forwarding)
function syncCloudUnlinkedCallouts() {
  if (state.isPlayStore) {
    $("tunnel-cloud-unlinked-callout")?.classList.add("hidden");
    $("backups-cloud-unlinked-callout")?.classList.add("hidden");
    $("open-cloud-modal-btn")?.classList.add("hidden");
    return;
  }
  const isCloudProvider = $("net-tunnel-provider")?.value === "MINESERVE_CLOUD";
  $("tunnel-cloud-unlinked-callout")?.classList.toggle("hidden", !isCloudProvider || !!state.cloudLinked);
  $("backups-cloud-unlinked-callout")?.classList.toggle("hidden", !!state.cloudLinked);
}

function formatCloudRegionLabel(region) {
  switch (region) {
    case "us-east": return "US East";
    case "eu-west": return "EU West";
    case "eu-central": return "EU Central";
    case "ap-southeast": return "Asia Pacific";
    default: return region || "US East";
  }
}

function renderCloudClaimedSubdomains() {
  const wrap = $("tunnel-cloud-claimed-wrap");
  const list = $("tunnel-cloud-claimed-list");
  if (!wrap || !list) return;
  const isCloud = $("net-tunnel-provider")?.value === "MINESERVE_CLOUD";
  const subs = state.cloudSubdomains || [];
  const shouldShow = isCloud && !!state.cloudLinked && subs.length > 0;
  wrap.classList.toggle("hidden", !shouldShow);
  if (!shouldShow) {
    list.innerHTML = "";
    return;
  }
  const currentSub = ($("net-cloud-subdomain")?.value || "").trim().toLowerCase();
  const currentDomain = $("net-cloud-domain")?.value || "play.mineserve.app";
  list.innerHTML = "";
  subs.forEach((item) => {
    const btn = document.createElement("button");
    btn.type = "button";
    const isSelected = currentSub === item.subdomain && currentDomain === item.domain;
    btn.className = `m3-chip ${isSelected ? "m3-chip--tertiary" : "m3-chip--neutral"}`;
    btn.textContent = `${item.hostname} (${formatCloudRegionLabel(item.region)})`;
    btn.addEventListener("click", () => {
      if ($("net-cloud-subdomain")) $("net-cloud-subdomain").value = item.subdomain;
      if ($("net-cloud-region")) $("net-cloud-region").value = item.region || "us-east";
      if ($("net-cloud-domain")) $("net-cloud-domain").value = item.domain || "play.mineserve.app";
      renderCloudClaimedSubdomains();
    });
    list.appendChild(btn);
  });
}

function updateTunnelProviderFields() {
  const provider = $("net-tunnel-provider").value;
  document.querySelectorAll("[data-tunnel-provider]").forEach((el) => {
    el.classList.toggle("hidden", el.dataset.tunnelProvider !== provider);
  });
  syncCloudUnlinkedCallouts();
  renderCloudClaimedSubdomains();
}

async function loadNetwork(syncForm = true) {
  if (!state.selectedServerId) return;
  try {
    const n = await apiFetch(`/api/servers/${state.selectedServerId}/network`);
    const tc = n.tunnelConfig || {};
    const ts = n.tunnelState || {};
    if (syncForm) {
      const subs = state.cloudSubdomains || [];
      const firstSub = (tc.provider === "MINESERVE_CLOUD" && !tc.cloudSubdomain && subs.length > 0) ? subs[0] : null;
      $("net-tunnel-provider").value = tc.provider || "BORE";
      $("net-bore-host").value = tc.customRelayHost || "bore.pub";
      $("net-bore-port").value = tc.customRelayPort || 7835;
      $("net-cloud-subdomain").value = tc.cloudSubdomain || (firstSub ? firstSub.subdomain : "");
      $("net-cloud-region").value = firstSub ? firstSub.region : (tc.cloudRegion || "us-east");
      $("net-cloud-domain").value = firstSub ? firstSub.domain : (tc.cloudDomain || "play.mineserve.app");
      $("net-tunnel-autostart").checked = !!tc.autoStart;
      updateTunnelProviderFields();
    } else {
      renderCloudClaimedSubdomains();
    }

    const copyErrBtn = $("tunnel-copy-error-btn");
    if (ts.status === "connected") {
      $("tunnel-status-text").textContent = ts.panelUrl
        ? `Connected: ${ts.fullAddress} | Panel: ${ts.panelUrl}`
        : `Connected: ${ts.fullAddress}`;
      if (copyErrBtn) { copyErrBtn.classList.add("hidden"); copyErrBtn.dataset.error = ""; }
    } else if (ts.status === "connecting") {
      $("tunnel-status-text").textContent = ts.claimUrl ? `Connecting (Claim: ${ts.claimUrl})` : (ts.message || "Connecting...");
      if (copyErrBtn) { copyErrBtn.classList.add("hidden"); copyErrBtn.dataset.error = ""; }
    } else if (ts.status === "error") {
      const errMsg = ts.errorMessage || "Tunnel connection failed";
      $("tunnel-status-text").textContent = `Error: ${errMsg}`;
      if (copyErrBtn) { copyErrBtn.classList.remove("hidden"); copyErrBtn.dataset.error = errMsg; }
    } else {
      $("tunnel-status-text").textContent = "Disconnected";
      if (copyErrBtn) { copyErrBtn.classList.add("hidden"); copyErrBtn.dataset.error = ""; }
    }

    const pc = n.portForwardConfig || {};
    const ps = n.portForwardState || {};
    if (syncForm) {
      $("net-pf-protocol").value = pc.protocol || "BOTH";
      $("net-pf-lease").value = pc.leaseDurationSeconds || 0;
      $("net-pf-auto").checked = !!pc.autoForward;
    }

    if (ps.status === "mapped") {
      $("pf-status-text").textContent = `Mapped: ${ps.directAddress} (${ps.gatewayName})`;
    } else if (ps.status === "discovering") {
      $("pf-status-text").textContent = ps.message || "Discovering router...";
    } else if (ps.status === "failed") {
      $("pf-status-text").textContent = `Failed: ${ps.reason}`;
    } else {
      $("pf-status-text").textContent = n.localIp ? `Idle (Local IP: ${n.localIp})` : "Idle";
    }
  } catch (err) { console.warn("WebUI background request failed", err); }
}

// Backups
async function loadDiscordWebhook() {
  if (!state.selectedServerId) return;
  try {
    const d = await apiFetch(`/api/servers/${state.selectedServerId}/discord`);
    $("discord-enabled").checked = !!d.enabled;
    $("discord-url").value = d.webhookUrl || "";
    $("discord-start").checked = d.notifyServerStart !== false;
    $("discord-stop").checked = d.notifyServerStop !== false;
    $("discord-crash").checked = d.notifyServerCrash !== false;
    $("discord-join").checked = d.notifyPlayerJoin !== false;
    $("discord-leave").checked = d.notifyPlayerLeave !== false;
    $("discord-backup").checked = d.notifyBackupComplete !== false;
    $("discord-skins").checked = d.includePlayerSkins !== false;
  } catch (err) { console.warn("WebUI background request failed", err); }
}

async function loadProxySettings() {
  if (!state.selectedServerId) return;
  try {
    const p = await apiFetch(`/api/servers/${state.selectedServerId}/proxy`);
    const body = $("proxy-card-body");
    if (p.isProxy) {
      $("proxy-card-title").textContent = "Proxy Network & Linked Servers";
      $("proxy-card-desc").textContent = `Link backend servers to ${p.proxyType}. Applying writes velocity.toml / config.yml.`;
      const list = p.candidates || [];
      const rows = list.length === 0
        ? `<div class="player-sub" style="margin-bottom:10px;">No backend servers found on this device.</div>`
        : list.map((c) => `
            <label class="checkbox-label" style="display:flex;margin-bottom:6px;">
              <input type="checkbox" class="proxy-route-chk" value="${escapeHtml(c.id)}" ${c.linked ? "checked" : ""}>
              <span>${escapeHtml(c.name)} (${escapeHtml(c.type)} · 127.0.0.1:${c.port} · alias: ${escapeHtml(c.alias)})</span>
            </label>
          `).join("");
      body.innerHTML = `
        <label class="checkbox-label" style="margin-bottom:10px;"><input type="checkbox" id="proxy-online-mode" ${p.onlineMode ? "checked" : ""}><span>Proxy Online Mode (Mojang Auth)</span></label>
        <div style="margin-bottom:10px;">${rows}</div>
        <div class="player-actions">
          <button type="button" id="proxy-apply-btn" class="btn btn-primary btn-sm">Apply Proxy Config</button>
          <button type="button" id="proxy-bind-btn" class="btn btn-secondary btn-sm">Apply &amp; Bind Backends to 127.0.0.1</button>
        </div>
      `;
      const saveProxy = async (bindLoopback) => {
        const linkedServerIds = Array.from(body.querySelectorAll(".proxy-route-chk:checked")).map((el) => el.value);
        await apiFetch(`/api/servers/${state.selectedServerId}/proxy`, {
          method: "POST",
          body: JSON.stringify({
            onlineMode: $("proxy-online-mode").checked,
            linkedServerIds,
            bindBackendsLoopback: bindLoopback
          })
        });
        showToast(bindLoopback ? "Proxy config applied and backends bound to 127.0.0.1" : "Proxy config applied");
      };
      $("proxy-apply-btn").addEventListener("click", () => saveProxy(false).catch((e) => showToast(e.message, "error")));
      $("proxy-bind-btn").addEventListener("click", () => saveProxy(true).catch((e) => showToast(e.message, "error")));
    } else {
      $("proxy-card-title").textContent = "Internal Loopback Binding (Proxy Backend)";
      $("proxy-card-desc").textContent = "Bind server-ip to 127.0.0.1 and set online-mode=false so only Velocity or BungeeCord can reach this server.";
      body.innerHTML = `
        <label class="checkbox-label" style="margin-bottom:10px;"><input type="checkbox" id="backend-loopback-chk" ${p.loopbackOnly ? "checked" : ""}><span>Bind strictly to 127.0.0.1 (Proxy Backend Mode)</span></label>
        <button type="button" id="backend-loopback-save" class="btn btn-primary btn-sm">Save Loopback Mode</button>
      `;
      $("backend-loopback-save").addEventListener("click", async () => {
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/proxy`, {
            method: "POST",
            body: JSON.stringify({ loopbackOnly: $("backend-loopback-chk").checked })
          });
          showToast("Loopback binding updated");
        } catch (e) {
          showToast(e.message, "error");
        }
      });
    }
  } catch (err) { console.warn("WebUI background request failed", err); }
}

async function openShareModal() {
  if (!state.selectedServerId) return;
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/share`);
    state.shareData = data;
    state.shareTab = data.public && data.public.available ? "public" : "lan";
    renderShareModal();
    $("share-server-modal")?.showModal();
  } catch (err) {
    showToast(err.message || "Failed to load share info", "error");
  }
}

function renderShareModal() {
  const data = state.shareData;
  if (!data) return;
  const tab = state.shareTab || "lan";
  const isPublic = tab === "public";

  $("share-server-subtitle").textContent = `${data.serverName || "Server"} - ${data.serverType || ""} ${data.version || ""}`.trim();
  $("share-tab-public").classList.toggle("active", isPublic);
  $("share-tab-lan").classList.toggle("active", !isPublic);

  const endpoint = isPublic ? (data.public || {}) : (data.lan || {});
  const activeBox = $("share-active-content");
  const offlineBox = $("share-offline-content");

  if (!endpoint.available) {
    activeBox.classList.add("hidden");
    offlineBox.classList.remove("hidden");
    $("share-offline-msg").textContent = endpoint.message || (isPublic
      ? "Public Online Link is currently offline. Start a tunnel in Network & Public Access."
      : "Local LAN IP is unavailable on this host.");
    const claimEl = $("share-claim-link");
    if (isPublic && endpoint.claimUrl && /^https?:\/\//i.test(endpoint.claimUrl)) {
      claimEl.href = endpoint.claimUrl;
      claimEl.classList.remove("hidden");
    } else {
      claimEl.removeAttribute("href");
      claimEl.classList.add("hidden");
    }
    return;
  }

  offlineBox.classList.add("hidden");
  activeBox.classList.remove("hidden");
  $("share-public-warning").classList.toggle("hidden", !isPublic);

  const qrWrap = $("share-qr-wrap");
  const qrBox = $("share-qr-box");
  const supportsBedrock = data.supportsBedrock === true || !!data.isBedrockOnly || !!data.isCrossPlay;
  const bedrockAvailable = supportsBedrock && endpoint.bedrockAvailable !== false && (endpoint.bedrockPort || 0) > 0;
  const bedrockPort = bedrockAvailable ? (endpoint.bedrockPort || endpoint.port || "") : "";
  const qrSvg = bedrockAvailable && typeof endpoint.qrSvg === "string" ? endpoint.qrSvg.trim() : "";
  if (qrSvg.startsWith("<svg ") && qrSvg.endsWith("</svg>")) {
    qrWrap?.classList.remove("hidden");
    qrBox.innerHTML = qrSvg;
  } else if (data.isCrossPlay && !bedrockAvailable) {
    qrWrap?.classList.remove("hidden");
    qrBox.textContent = "Bedrock relay requires Pro";
  } else {
    qrWrap?.classList.add("hidden");
    qrBox.innerHTML = "";
  }

  $("share-java-row")?.classList.toggle("hidden", !!data.isBedrockOnly);
  $("share-bedrock-row")?.classList.toggle("hidden", !bedrockAvailable);
  $("share-bedrock-link-row")?.classList.toggle("hidden", !bedrockAvailable);
  $("share-bedrock-note")?.classList.toggle("hidden", bedrockAvailable || !data.isCrossPlay);

  $("share-java-addr").textContent = endpoint.address || "";
  $("share-bedrock-host-port").textContent = bedrockAvailable ? `${endpoint.host || ""} / ${bedrockPort}` : "";
  $("share-bedrock-link").textContent = bedrockAvailable ? (endpoint.bedrockLink || "") : "";

  const openBtn = $("share-open-bedrock-btn");
  if (bedrockAvailable && endpoint.bedrockLink && endpoint.bedrockLink.startsWith("minecraft://")) {
    openBtn.href = endpoint.bedrockLink;
    openBtn.classList.remove("hidden");
  } else {
    openBtn.removeAttribute("href");
    openBtn.classList.add("hidden");
  }
}

