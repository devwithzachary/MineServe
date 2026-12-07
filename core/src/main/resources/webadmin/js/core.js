"use strict";

const state = {
  servers: [],
  selectedServerId: null,
  activeTab: "console",
  subTabs: {
    content: "plugins",
    worldmap: "world",
    management: "settings"
  },
  currentPath: "",
  editingFile: null,
  cmdHistory: [],
  cmdHistoryIdx: -1,
  pollTimer: null,
  softwareTypes: [],
  perfHistory: {},
  systemInfo: null,
  cloudLinked: false,
  cloudSubdomains: [],
  whatsNewChecked: false,
  crashCheckedForError: {},
  themeMode: "dark",
  wasAuthenticated: false,
  playersData: null,
  playersFilter: "online",
  playersSearch: "",
  installedPlugins: [],
  pluginsFilter: "",
  cachedSettings: null
};

const $ = (id) => document.getElementById(id);

function getCssToken(name, fallback = "") {
  const val = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return val || fallback;
}

function resolveTheme(mode) {
  if (mode === "system") {
    return window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark";
  }
  return mode === "light" ? "light" : "dark";
}

function applyTheme(mode) {
  const normalized = mode === "light" || mode === "system" ? mode : "dark";
  state.themeMode = normalized;
  try { localStorage.setItem("mineserve_web_theme", normalized); } catch (_) { /* Ignore unavailable localStorage */ }
  document.documentElement.dataset.theme = resolveTheme(normalized);
  document.querySelectorAll("[data-theme-choice]").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.themeChoice === normalized);
  });
  if (getEffectiveTab() === "performance") {
    renderPerfChart();
  }
}

function initTheme() {
  let saved = "dark";
  try { saved = localStorage.getItem("mineserve_web_theme") || "dark"; } catch (_) { /* Ignore unavailable localStorage */ }
  applyTheme(saved);
  if (window.matchMedia) {
    const mq = window.matchMedia("(prefers-color-scheme: light)");
    const handler = () => {
      if (state.themeMode === "system") {
        document.documentElement.dataset.theme = resolveTheme("system");
        if (getEffectiveTab() === "performance") renderPerfChart();
      }
    };
    if (mq.addEventListener) mq.addEventListener("change", handler);
    else if (mq.addListener) mq.addListener(handler);
  }
}

function getEffectiveTab() {
  if (state.activeTab === "content") return state.subTabs.content || "plugins";
  if (state.activeTab === "worldmap") return state.subTabs.worldmap || "world";
  if (state.activeTab === "management") return state.subTabs.management || "settings";
  return state.activeTab;
}

function setActiveTab(tab, subTab = null) {
  state.activeTab = tab;
  if (subTab && (tab === "content" || tab === "worldmap" || tab === "management")) {
    state.subTabs[tab] = subTab;
  }
  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.tab === tab);
  });
  document.querySelectorAll(".tab-panel").forEach((panel) => {
    panel.classList.toggle("active", panel.id === `tab-${tab}`);
  });
  if (tab === "content" || tab === "worldmap" || tab === "management") {
    const activeSub = state.subTabs[tab];
    document.querySelectorAll(`.m3-segmented-btn[data-parent-tab="${tab}"]`).forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.subtab === activeSub);
    });
    const parentEl = $(`tab-${tab}`);
    if (parentEl) {
      parentEl.querySelectorAll(".subtab-panel").forEach((sp) => {
        sp.classList.toggle("active", sp.id === `subtab-${activeSub}`);
      });
    }
  }
  loadActiveTabData();
}

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function showToast(msg, type = "success") {
  const container = $("toast-container");
  const el = document.createElement("div");
  el.className = `toast ${type}`;
  el.textContent = msg;
  container.appendChild(el);
  setTimeout(() => el.remove(), 3400);
}

function openDialog(id) {
  const dlg = $(id);
  if (!dlg) return;
  if (typeof dlg.showModal === "function") {
    if (!dlg.open) dlg.showModal();
  } else {
    dlg.setAttribute("open", "");
  }
}

function closeDialog(id) {
  const dlg = $(id);
  if (!dlg) return;
  if (typeof dlg.close === "function") {
    if (dlg.open) dlg.close();
  } else {
    dlg.removeAttribute("open");
  }
}

function showConfirmDialog({ title = "Confirm Action", message = "", confirmText = "Confirm", destructive = false } = {}) {
  return new Promise((resolve) => {
    const dlg = $("m3-confirm-dialog");
    if (!dlg) { resolve(false); return; }
    $("m3-confirm-title").textContent = title;
    $("m3-confirm-message").textContent = message;
    const okBtn = $("m3-confirm-ok-btn");
    okBtn.textContent = confirmText;
    okBtn.className = destructive ? "btn btn-danger" : "btn btn-primary";

    let settled = false;
    const finish = (val) => {
      if (settled) return;
      settled = true;
      cleanup();
      closeDialog("m3-confirm-dialog");
      resolve(val);
    };
    const onOk = () => finish(true);
    const onCancel = () => finish(false);
    const onClose = () => finish(false);
    const cleanup = () => {
      okBtn.removeEventListener("click", onOk);
      $("m3-confirm-cancel-btn")?.removeEventListener("click", onCancel);
      $("m3-confirm-close-btn")?.removeEventListener("click", onClose);
      dlg.removeEventListener("cancel", onClose);
    };
    okBtn.addEventListener("click", onOk);
    $("m3-confirm-cancel-btn")?.addEventListener("click", onCancel);
    $("m3-confirm-close-btn")?.addEventListener("click", onClose);
    dlg.addEventListener("cancel", onClose);
    openDialog("m3-confirm-dialog");
  });
}

function showPromptDialog({ title = "Enter Value", message = "", placeholder = "", defaultValue = "", inputType = "text", confirmText = "Save" } = {}) {
  return new Promise((resolve) => {
    const dlg = $("m3-prompt-dialog");
    const form = $("m3-prompt-form");
    const input = $("m3-prompt-input");
    if (!dlg || !form || !input) { resolve(null); return; }
    $("m3-prompt-title").textContent = title;
    $("m3-prompt-message").textContent = message;
    $("m3-prompt-ok-btn").textContent = confirmText;
    input.type = inputType;
    input.placeholder = placeholder;
    input.value = defaultValue;

    let settled = false;
    const finish = (val) => {
      if (settled) return;
      settled = true;
      cleanup();
      closeDialog("m3-prompt-dialog");
      resolve(val);
    };
    const onSubmit = (e) => {
      e.preventDefault();
      finish(input.value);
    };
    const onCancel = () => finish(null);
    const cleanup = () => {
      form.removeEventListener("submit", onSubmit);
      $("m3-prompt-cancel-btn")?.removeEventListener("click", onCancel);
      $("m3-prompt-close-btn")?.removeEventListener("click", onCancel);
      dlg.removeEventListener("cancel", onCancel);
    };
    form.addEventListener("submit", onSubmit);
    $("m3-prompt-cancel-btn")?.addEventListener("click", onCancel);
    $("m3-prompt-close-btn")?.addEventListener("click", onCancel);
    dlg.addEventListener("cancel", onCancel);
    openDialog("m3-prompt-dialog");
    setTimeout(() => input.focus(), 40);
  });
}

async function apiFetch(url, options = {}) {
  const res = await fetch(url, {
    credentials: "same-origin",
    headers: {
      "Content-Type": "application/json",
      ...(options.headers || {})
    },
    ...options
  });
  const text = await res.text();
  let data = {};
  try { data = text ? JSON.parse(text) : {}; } catch (_) { /* Non-JSON error bodies fall back to empty payload */ }
  if (res.status === 401 && url !== "/api/login") {
    if (state.wasAuthenticated) {
      openDialog("session-expired-modal");
    } else {
      showLogin();
    }
    throw new Error(data.error || "Session expired");
  }
  if (!res.ok) {
    const err = new Error(data.error || `Request failed (${res.status})`);
    err.status = res.status;
    err.data = data;
    throw err;
  }
  return data;
}

function disconnectServerStream() {
  if (state.eventSource) {
    try { state.eventSource.close(); } catch (_) { /* Ignore close errors on torn-down EventSource */ }
    state.eventSource = null;
    state.sseConnected = false;
  }
}

function applyServerMetricsPayload(data) {
  if (!data || data.id !== state.selectedServerId) return;
  const idx = state.servers.findIndex((s) => s.id === data.id);
  if (idx >= 0) state.servers[idx] = { ...state.servers[idx], ...data };
  refreshSelectedServerHeader();
  renderServerList();

  const m = data.metrics || {};
  const isRunning = data.status === "RUNNING" || data.status === "STARTING";
  if (isRunning) {
    state.crashCheckedForError[data.id] = false;
  } else if (data.status === "ERROR" && !state.crashCheckedForError[data.id]) {
    state.crashCheckedForError[data.id] = true;
    if (typeof loadCrashReport === "function") loadCrashReport(false);
  }
  const cpu = isRunning ? Number(m.cpuPercentage || 0) : 0;
  const ramUsed = isRunning ? Number(m.ramUsedMb || 0) : 0;
  const ramMax = Number(m.ramMaxMb || data.allocatedRamMb || 1);
  const tpsNum = typeof m.tps === "number" ? m.tps : 20.0;
  const msptNum = typeof m.mspt === "number" ? m.mspt : 0.0;
  const onlinePlayers = Number(m.onlinePlayerCount || 0);
  if (Array.isArray(m.onlinePlayers)) {
    state.playersData = { ...(state.playersData || {}), onlinePlayers: m.onlinePlayers };
    if (getEffectiveTab() === "players" && typeof renderPlayersRoster === "function") {
      renderPlayersRoster();
    }
  }

  $("metric-cpu").textContent = `${cpu.toFixed(1)}%`;
  $("metric-ram").textContent = `${ramUsed} / ${data.allocatedRamMb || ramMax} MB`;
  const tps = tpsNum.toFixed(1);
  if (data.status === "RUNNING") {
    recordPerfSample(data.id, cpu, ramUsed, ramMax, tpsNum, msptNum);
  }
  const mspt = msptNum.toFixed(1);
  $("metric-tps").textContent = isRunning && typeof m.tps === "number" ? `${tps} / ${mspt}ms` : "-- / --";
  $("metric-players").textContent = `${onlinePlayers} Online`;

  const setBar = (id, pct, warnAt, errAt) => {
    const bar = $(id);
    if (!bar) return;
    const clamped = Math.max(0, Math.min(100, pct));
    bar.style.width = `${clamped}%`;
    bar.classList.toggle("error", clamped >= errAt);
    bar.classList.toggle("warning", clamped >= warnAt && clamped < errAt);
  };
  setBar("metric-cpu-bar", cpu, 70, 90);
  setBar("metric-ram-bar", ramMax > 0 ? (ramUsed / ramMax) * 100 : 0, 75, 92);
  setBar("metric-tps-bar", isRunning ? (msptNum / 50) * 100 : 0, 70, 95);
  setBar("metric-players-bar", Math.min(100, (onlinePlayers / 20) * 100), 85, 100);
}

function connectServerStream(serverId) {
  disconnectServerStream();
  if (!serverId || typeof EventSource === "undefined") return;
  try {
    const es = new EventSource(`/api/servers/${encodeURIComponent(serverId)}/stream`);
    state.eventSource = es;
    es.addEventListener("open", () => {
      state.sseConnected = true;
    });
    es.addEventListener("console", (evt) => {
      if (state.selectedServerId !== serverId) return;
      try {
        const data = JSON.parse(evt.data);
        updateConsoleOutput(data.lines || []);
      } catch (err) { console.warn("Malformed console SSE payload", err); }
    });
    es.addEventListener("status", (evt) => {
      if (state.selectedServerId !== serverId) return;
      try {
        const data = JSON.parse(evt.data);
        applyServerMetricsPayload(data);
      } catch (err) { console.warn("Malformed status SSE payload", err); }
    });
    es.onerror = () => {
      state.sseConnected = false;
    };
  } catch (_) {
    state.sseConnected = false;
  }
}

function showLogin() {
  disconnectServerStream();
  if (state.pollTimer) {
    clearInterval(state.pollTimer);
    state.pollTimer = null;
  }
  state.wasAuthenticated = false;
  state.whatsNewChecked = false;
  state.updateAutoChecked = false;
  state.cloudLinked = false;
  closeDialog("session-expired-modal");
  $("app-view").classList.add("hidden");
  $("login-view").classList.remove("hidden");
}

function showApp() {
  state.wasAuthenticated = true;
  $("login-view").classList.add("hidden");
  $("app-view").classList.remove("hidden");
  loadSystemInfo();
  loadServers();
  if (typeof loadConsoleMacros === "function") loadConsoleMacros();
  if (hasPerm("MANAGE_HOST")) {
    loadCloudAccount();
  }
  if (!state.whatsNewChecked) {
    state.whatsNewChecked = true;
    setTimeout(() => loadWhatsNewData(true, false), 900);
  }
  if (!state.updateAutoChecked) {
    state.updateAutoChecked = true;
    setTimeout(() => {
      if (typeof checkAutoGitHubUpdate === "function") checkAutoGitHubUpdate();
    }, 1500);
  }
  if (!state.pollTimer) {
    state.pollTimer = setInterval(pollActiveData, 2500);
  }
}

function hasPerm(perm) {
  const perms = state.currentUser?.permissions || [];
  return perms.includes(perm);
}

function applyUserPermissionsUi() {
  const u = state.currentUser;
  const pill = $("current-user-pill");
  if (pill && u) {
    pill.classList.remove("hidden");
    const uname = u.username || "admin";
    $("current-user-name").textContent = uname;
    if ($("current-user-avatar")) {
      $("current-user-avatar").textContent = uname.charAt(0).toUpperCase();
    }
    const roleEl = $("current-user-role");
    roleEl.textContent = u.roleLabel || u.role || "User";
    roleEl.className = `role-badge ${u.role || "VIEWER"}`;
  }
  const canManageHost = hasPerm("MANAGE_HOST");
  const canManageUsers = hasPerm("MANAGE_USERS");
  const canViewAudit = hasPerm("VIEW_AUDIT_LOG");
  const canControl = hasPerm("SERVER_CONTROL");
  const canConsoleWrite = hasPerm("SERVER_CONSOLE_WRITE");
  const canPlayers = hasPerm("SERVER_PLAYERS");
  const canBackups = hasPerm("SERVER_BACKUPS_CREATE");
  const canBackupsManage = hasPerm("SERVER_BACKUPS_MANAGE");
  const canFiles = hasPerm("SERVER_FILES_WRITE");
  const canSettings = hasPerm("SERVER_SETTINGS_WRITE");

  $("open-create-modal-btn")?.classList.toggle("hidden", !canManageHost);
  $("open-import-server-modal-btn")?.classList.toggle("hidden", !canManageHost);
  $("open-cloud-modal-btn")?.classList.toggle("hidden", !canManageHost || !!state.isPlayStore);
  $("empty-create-btn")?.classList.toggle("hidden", !canManageHost);
  $("open-host-tools-btn")?.classList.toggle("hidden", false);
  document.querySelectorAll('[data-host-tab="java"], [data-host-tab="diagnostics"], [data-host-tab="updates"]').forEach((btn) => {
    btn.classList.toggle("hidden", !canManageHost);
  });
  const isDesktop = !!(state.systemInfo && (state.systemInfo.isDesktopHost || ["linux", "macos", "windows"].includes(state.systemInfo.platform)));
  $("host-dirs-group")?.classList.toggle("hidden", !isDesktop || !canManageHost);
  $("host-headless-group")?.classList.toggle("hidden", !isDesktop || !canManageHost);
  $("safeguards-card")?.classList.toggle("hidden", isDesktop || !canManageHost);
  $("open-users-modal-btn")?.classList.toggle("hidden", !canManageUsers && !canViewAudit);
  $("btn-start")?.classList.toggle("hidden", !canControl);
  $("btn-restart")?.classList.toggle("hidden", !canControl);
  $("btn-stop")?.classList.toggle("hidden", !canControl);
  $("console-form")?.classList.toggle("hidden", !canConsoleWrite);
  $("console-quick-chips")?.classList.toggle("hidden", !canConsoleWrite);
  $("btn-open-network-tab")?.classList.toggle("hidden", !canSettings);
  $("apply-aikar-btn")?.classList.toggle("hidden", !canSettings);
  $("delete-server-btn")?.classList.toggle("hidden", !canManageHost);
  $("cloud-backups-refresh-btn")?.closest(".panel-card")?.classList.toggle("hidden", !canBackupsManage);

  const subTabPerms = {
    plugins: canSettings,
    files: canFiles,
    world: canSettings,
    livemap: true,
    settings: canSettings,
    backups: canBackups,
    automation: canSettings
  };
  document.querySelectorAll(".m3-segmented-btn[data-subtab]").forEach((btn) => {
    const st = btn.dataset.subtab;
    btn.classList.toggle("hidden", !subTabPerms[st]);
  });

  const tabPerms = {
    console: true,
    performance: true,
    players: canPlayers,
    content: subTabPerms.plugins || subTabPerms.files,
    worldmap: subTabPerms.world || subTabPerms.livemap,
    management: subTabPerms.settings || subTabPerms.backups || subTabPerms.automation
  };
  document.querySelectorAll(".tab-btn").forEach((btn) => {
    const tab = btn.dataset.tab;
    btn.classList.toggle("hidden", !tabPerms[tab]);
  });

  if (state.activeTab === "content" && !subTabPerms[state.subTabs.content]) {
    state.subTabs.content = subTabPerms.plugins ? "plugins" : "files";
  }
  if (state.activeTab === "worldmap" && !subTabPerms[state.subTabs.worldmap]) {
    state.subTabs.worldmap = subTabPerms.world ? "world" : "livemap";
  }
  if (state.activeTab === "management" && !subTabPerms[state.subTabs.management]) {
    state.subTabs.management = subTabPerms.settings ? "settings" : (subTabPerms.backups ? "backups" : "automation");
  }
  if (!tabPerms[state.activeTab]) {
    setActiveTab("console");
  }
}

async function checkAuth() {
  try {
    const me = await apiFetch("/api/me");
    state.currentUser = me;
    applyUserPermissionsUi();
    showApp();
  } catch (_) {
    state.currentUser = null;
    showLogin();
  }
}

function formatRamValue(mb) {
  const val = Number(mb) || 512;
  if (val >= 1024) {
    return `${(val / 1024).toFixed(1)} GB (${val} MB)`;
  }
  return `${val} MB`;
}

function formatRamShort(mb) {
  const val = Number(mb) || 512;
  if (val >= 1024) {
    const gb = Math.round((val / 1024) * 10) / 10;
    return `${gb % 1 === 0 ? gb.toFixed(0) : gb.toFixed(1)} GB`;
  }
  return `${val} MB`;
}

function getDeviceRamBounds() {
  return state.deviceRam || {
    totalMb: 4096,
    maxAllocatableMb: 3072,
    defaultMb: 2048,
    minMb: 512,
    stepMb: 256
  };
}

function configureRamSlider(prefix, targetMb) {
  const slider = $(prefix);
  const display = $(`${prefix}-display`);
  const minEl = $(`${prefix}-min`);
  const maxEl = $(`${prefix}-max`);
  const hintEl = $(`${prefix}-device-hint`);
  if (!slider) return;

  const bounds = getDeviceRamBounds();
  const step = bounds.stepMb || 256;
  const min = bounds.minMb || 512;
  const rawVal = Number(targetMb || slider.value || bounds.defaultMb);
  const snapped = Math.max(min, Math.round(rawVal / step) * step);
  const max = Math.max(bounds.maxAllocatableMb || 3072, snapped);

  slider.min = String(min);
  slider.max = String(max);
  slider.step = String(step);
  slider.value = String(snapped);

  if (display) display.textContent = formatRamValue(snapped);
  if (minEl) minEl.textContent = formatRamShort(min);
  if (maxEl) maxEl.textContent = `${formatRamShort(max)} max`;
  if (hintEl) {
    hintEl.textContent = bounds.totalMb
      ? `Device Total: ${formatRamShort(bounds.totalMb)}`
      : "Device-aware allocation";
  }
}

async function loadSystemInfo() {
  try {
    const info = await apiFetch("/api/system");
    state.systemInfo = info;
    state.isPlayStore = !!info.isPlayStore;
    if (info.version && $("sidebar-version-pill")) {
      $("sidebar-version-pill").textContent = `v${info.version}`;
    }
    $("system-info").textContent = (info.isDesktopHost || ["linux", "macos", "windows"].includes(info.platform))
      ? info.device
      : `${info.device} (Android ${info.android})`;
    if (info.serversDir && $("host-dir-servers")) $("host-dir-servers").value = info.serversDir;
    if (info.runtimesDir && $("host-dir-runtimes")) $("host-dir-runtimes").value = info.runtimesDir;
    applyUserPermissionsUi();
    syncCloudUnlinkedCallouts();
    if (info.maxAllocatableRamMb) {
      state.deviceRam = {
        totalMb: Number(info.deviceTotalRamMb) || 4096,
        maxAllocatableMb: Number(info.maxAllocatableRamMb) || 3072,
        defaultMb: Number(info.defaultRamMb) || 2048,
        minMb: Number(info.minRamMb) || 512,
        stepMb: Number(info.ramStepMb) || 256
      };
      configureRamSlider("create-ram", state.deviceRam.defaultMb);
      configureRamSlider("import-srv-ram", state.deviceRam.defaultMb);
      configureRamSlider("set-ram", parseInt($("set-ram")?.value, 10) || state.deviceRam.defaultMb);
    }
  } catch (_) {
    $("system-info").textContent = "Host connected";
  }
}

async function loadServers() {
  try {
    state.servers = await apiFetch("/api/servers");
    renderServerList();
    if (state.selectedServerId) {
      const exists = state.servers.some((s) => s.id === state.selectedServerId);
      if (!exists) {
        selectServer(null);
      } else {
        refreshSelectedServerHeader();
      }
    } else if (state.servers.length > 0) {
      selectServer(state.servers[0].id);
    }
  } catch (e) {
    console.error(e);
  }
}

function renderServerList() {
  const container = $("server-list");
  if (state.servers.length === 0) {
    container.innerHTML = `<div class="player-sub" style="padding: 8px;">No servers yet.</div>`;
    return;
  }
  container.innerHTML = state.servers.map((s) => `
    <div class="server-item ${s.id === state.selectedServerId ? "active" : ""}" data-id="${escapeHtml(s.id)}">
      <span class="dot ${escapeHtml(s.status)}"></span>
      <div class="server-item-text">
        <div class="server-item-name">${escapeHtml(s.name)}</div>
        <div class="server-item-sub">${escapeHtml(s.type)} ${escapeHtml(s.version)} :${s.port}</div>
      </div>
    </div>
  `).join("");

  container.querySelectorAll(".server-item").forEach((el) => {
    el.addEventListener("click", () => {
      selectServer(el.dataset.id);
      $("sidebar")?.classList.remove("open");
      $("sidebar-backdrop")?.classList.remove("open");
    });
  });
}

function refreshSelectedServerHeader() {
  const server = state.servers.find((s) => s.id === state.selectedServerId);
  if (!server) return;
  $("active-server-name").textContent = server.name;
  $("active-server-meta").textContent = `${server.type} ${server.version} / Port ${server.port} / ${server.allocatedRamMb} MB`;
  const badge = $("active-server-badge");
  badge.classList.remove("hidden");
  badge.textContent = server.status;
  badge.className = `status-badge ${server.status}`;

  const running = server.status === "RUNNING" || server.status === "STARTING";
  $("btn-start").disabled = running;
  $("btn-stop").disabled = server.status === "STOPPED";
  $("btn-restart").disabled = server.status === "STOPPED";
  renderConnectionStrip(server.network || {});
}

function copyTextToClipboard(text, label) {
  if (!text) return;
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(text).then(() => {
      showToast(`Copied ${label}: ${text}`);
    }).catch(() => {
      fallbackCopyText(text, label);
    });
  } else {
    fallbackCopyText(text, label);
  }
}

function fallbackCopyText(text, label) {
  const ta = document.createElement("textarea");
  ta.value = text;
  ta.style.position = "fixed";
  ta.style.opacity = "0";
  document.body.appendChild(ta);
  ta.select();
  try {
    document.execCommand("copy");
    showToast(`Copied ${label}: ${text}`);
  } catch (_) {
    showToast("Unable to copy to clipboard", "error");
  }
  document.body.removeChild(ta);
}

function renderConnectionStrip(net) {
  const strip = $("connection-strip");
  const badge = $("net-public-badge");
  const pubBtn = $("btn-copy-public-addr");
  const pubAddr = $("net-public-addr");
  const note = $("net-public-note");
  const copyErrBtn = $("btn-copy-tunnel-error");
  const localLabel = $("net-local-label");
  const localAddr = $("net-local-addr");
  const copyLocalBtn = $("btn-copy-local-addr");
  if (!badge || !pubBtn) return;

  strip?.classList.remove("hidden");

  const publicAddress = net.publicAddress || "";
  const tunnelStatus = net.tunnelStatus || "disconnected";
  const pfStatus = net.portForwardStatus || "idle";
  const activeMethod = net.activeMethod || net.tunnelProviderLabel || "";

  pubAddr.textContent = publicAddress;
  pubAddr.classList.toggle("hidden", !publicAddress);
  pubBtn.dataset.addr = publicAddress;

  if (copyErrBtn) {
    copyErrBtn.classList.toggle("hidden", tunnelStatus !== "error" || !!publicAddress);
    copyErrBtn.dataset.error = tunnelStatus === "error" && !publicAddress
      ? (net.tunnelMessage || "Tunnel connection failed")
      : "";
  }

  if (publicAddress) {
    pubBtn.className = "m3-chip m3-chip--tertiary net-chip-btn";
    badge.textContent = `${activeMethod || "Tunnel"}:`;
    if (net.tunnelAddress && net.directAddress && net.tunnelAddress !== net.directAddress) {
      note.textContent = `UPnP also mapped: ${net.directAddress}`;
    } else {
      note.textContent = "";
    }
  } else if (tunnelStatus === "connecting") {
    pubBtn.className = "m3-chip m3-chip--warning net-chip-btn";
    badge.textContent = `${net.tunnelProviderLabel || "Tunnel"}: Connecting`;
    note.textContent = net.tunnelMessage || "Establishing public tunnel...";
  } else if (pfStatus === "discovering") {
    pubBtn.className = "m3-chip m3-chip--warning net-chip-btn";
    badge.textContent = "UPnP / NAT-PMP: Mapping";
    note.textContent = net.portForwardMessage || "Mapping router port...";
  } else if (tunnelStatus === "error") {
    pubBtn.className = "m3-chip m3-chip--error net-chip-btn";
    badge.textContent = `${net.tunnelProviderLabel || "Tunnel"}: Error`;
    note.textContent = net.tunnelMessage || "Tunnel connection failed";
  } else if (pfStatus === "failed") {
    pubBtn.className = "m3-chip m3-chip--error net-chip-btn";
    badge.textContent = "Port Forward: Failed";
    note.textContent = net.portForwardMessage || "Router mapping failed";
  } else {
    pubBtn.className = "m3-chip m3-chip--neutral net-chip-btn";
    badge.textContent = "Tunnel Off";
    if (net.firewallWarning) {
      note.textContent = `Firewall warning: ${net.firewallWarning}`;
    } else {
      note.textContent = "";
    }
  }

  const lan = net.localAddress || "";
  if (localLabel) localLabel.classList.toggle("hidden", !lan);
  if (localAddr) {
    localAddr.textContent = lan;
    localAddr.classList.toggle("hidden", !lan);
  }
  if (copyLocalBtn) {
    copyLocalBtn.classList.toggle("hidden", !lan);
    copyLocalBtn.dataset.addr = lan;
  }
}

function selectServer(serverId) {
  state.selectedServerId = serverId;
  state.currentPath = "";
  closeFileEditor();
  const crashBanner = $("crash-diagnosis-banner");
  if (crashBanner) {
    crashBanner.classList.add("hidden");
    crashBanner.innerHTML = "";
  }
  renderServerList();

  if (!serverId) {
    disconnectServerStream();
    $("active-server-name").textContent = "Select a Server";
    $("active-server-meta").textContent = "";
    $("active-server-badge")?.classList.add("hidden");
    $("connection-strip")?.classList.add("hidden");
    $("server-controls").classList.add("hidden");
    $("server-workspace").classList.add("hidden");
    $("empty-state").classList.remove("hidden");
    return;
  }

  $("empty-state").classList.add("hidden");
  $("server-controls").classList.remove("hidden");
  $("server-workspace").classList.remove("hidden");
  refreshSelectedServerHeader();
  loadServerDetails();
  loadActiveTabData();
  connectServerStream(serverId);
}

async function loadServerDetails() {
  if (!state.selectedServerId) return;
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}`);
    applyServerMetricsPayload(data);
  } catch (err) { console.warn("WebUI background request failed", err); }
}

function loadActiveTabData() {
  if (!state.selectedServerId) return;
  const eff = getEffectiveTab();
  if (eff === "console") loadConsole();
  else if (eff === "performance") loadPerformance();
  else if (eff === "automation") { loadAutomation(); loadDiscordWebhook(); }
  else if (eff === "files") loadFiles(state.currentPath);
  else if (eff === "world") { loadWorld(); loadSettings(); }
  else if (eff === "livemap") loadLiveMap();
  else if (eff === "settings") { loadSettings(); loadUpgradeVersions(); loadNetwork(); loadProxySettings(); }
  else if (eff === "players") loadPlayers();
  else if (eff === "backups") loadBackups();
  else if (eff === "plugins") loadPlugins();
}

async function pollActiveData() {
  if (!state.selectedServerId) {
    await loadServers();
    return;
  }
  const eff = getEffectiveTab();
  if (!state.sseConnected) {
    await loadServerDetails();
    if (eff === "console") {
      await loadConsole();
    }
  }
  if (eff === "performance") {
    await loadPerformance();
  } else if (eff === "settings") {
    await loadNetwork(false);
  } else if (eff === "players") {
    await loadPlayers();
  } else if (eff === "world") {
    await loadPregenStatus();
  }
}

// Console
