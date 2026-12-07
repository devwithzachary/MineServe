"use strict";

function updateConsoleOutput(lines) {
  const out = $("console-output");
  if (!out) return;
  const countEl = $("console-line-count");
  if (countEl) {
    countEl.textContent = `Live Server Console (${lines.length} lines)`;
  }
  let nextText = lines.join("\n");
  if (!nextText.trim()) {
    const srv = state.servers.find((s) => s.id === state.selectedServerId);
    if (srv && srv.status === "STOPPED") {
      nextText = "Server is ready. Click Start above to launch it.";
    }
  }
  if (out.textContent === nextText) return;
  const prevTop = out.scrollTop;
  const wasAtBottom = out.scrollHeight - out.scrollTop - out.clientHeight < 40;
  out.textContent = nextText;
  if (wasAtBottom) {
    out.scrollTop = out.scrollHeight;
  } else {
    out.scrollTop = prevTop;
  }
}

async function loadConsole() {
  if (!state.selectedServerId) return;
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/console?limit=2000`);
    updateConsoleOutput(data.lines || []);
  } catch (err) { console.warn("WebUI background request failed", err); }
}

const CONSOLE_ROOT_COMMANDS = [
  "/ban", "/ban-ip", "/clear", "/clone", "/deop", "/difficulty", "/effect",
  "/enchant", "/gamemode", "/give", "/help", "/kick", "/kill", "/list",
  "/op", "/pardon", "/reload", "/save-all", "/save-off", "/save-on", "/say",
  "/seed", "/setblock", "/stop", "/teleport", "/tell", "/tellraw", "/time",
  "/tp", "/tps", "/weather", "/whitelist", "/worldborder"
];

const CONSOLE_SUBCOMMANDS = [
  ["/time set ", ["day", "night", "noon", "midnight", "0", "6000", "12000", "18000"]],
  ["/time ", ["set ", "add ", "query "]],
  ["/weather ", ["clear", "rain", "thunder"]],
  ["/gamemode ", ["survival", "creative", "adventure", "spectator"]],
  ["/difficulty ", ["peaceful", "easy", "normal", "hard"]],
  ["/whitelist ", ["on", "off", "list", "add ", "remove ", "reload"]],
  ["/effect give ", ["speed", "slowness", "haste", "strength", "instant_health", "jump_boost", "regeneration", "night_vision"]],
  ["/effect ", ["give ", "clear "]],
  ["/save-all ", ["flush"]]
];

const CONSOLE_PLAYER_PREFIXES = [
  "/whitelist remove ", "/whitelist add ",
  "/gamemode survival ", "/gamemode creative ", "/gamemode adventure ", "/gamemode spectator ",
  "/teleport ", "/pardon ", "/deop ", "/kick ", "/give ", "/tell ",
  "/clear ", "/kill ", "/ban ", "/op ", "/tp "
];

function getConsoleCommandSuggestions(input) {
  const trimmed = String(input || "").trimStart();
  if (!trimmed.startsWith("/")) return [];
  const lower = trimmed.toLowerCase();
  const onlinePlayers = Array.isArray(state.playersData?.onlinePlayers) ? state.playersData.onlinePlayers : [];

  if (onlinePlayers.length > 0) {
    for (const prefix of CONSOLE_PLAYER_PREFIXES) {
      if (lower.startsWith(prefix)) {
        const arg = trimmed.slice(prefix.length);
        if (!arg.includes(" ")) {
          const argLower = arg.toLowerCase();
          return onlinePlayers.filter((p) => String(p).toLowerCase().startsWith(argLower));
        }
      }
    }
  }

  for (const [prefix, subList] of CONSOLE_SUBCOMMANDS) {
    if (lower.startsWith(prefix)) {
      const arg = trimmed.slice(prefix.length);
      if (!arg.trim()) return subList;
      const argLower = arg.toLowerCase();
      return subList.filter((s) => s.toLowerCase().startsWith(argLower));
    }
  }

  return CONSOLE_ROOT_COMMANDS.filter((cmd) => cmd.startsWith(lower));
}

function applyConsoleCommandSuggestion(input, suggestion) {
  const trimmed = String(input || "").trimStart();
  const lower = trimmed.toLowerCase();
  for (const prefix of CONSOLE_PLAYER_PREFIXES) {
    if (lower.startsWith(prefix) && !trimmed.slice(prefix.length).includes(" ")) {
      return `${prefix}${suggestion} `;
    }
  }
  for (const [prefix] of CONSOLE_SUBCOMMANDS) {
    if (lower.startsWith(prefix)) {
      return `${prefix}${suggestion}`;
    }
  }
  return suggestion.endsWith(" ") ? suggestion : `${suggestion} `;
}

function renderConsoleAutocomplete() {
  const bar = $("console-autocomplete");
  const inputEl = $("console-input");
  if (!bar || !inputEl) return;
  const suggestions = getConsoleCommandSuggestions(inputEl.value);
  state.consoleSuggestions = suggestions;
  if (suggestions.length === 0) {
    bar.classList.add("hidden");
    bar.textContent = "";
    return;
  }
  bar.textContent = "";
  suggestions.forEach((item) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "console-suggest-chip";
    btn.textContent = item;
    btn.addEventListener("click", () => {
      inputEl.value = applyConsoleCommandSuggestion(inputEl.value, item);
      inputEl.focus();
      renderConsoleAutocomplete();
    });
    bar.appendChild(btn);
  });
  bar.classList.remove("hidden");
}

async function loadConsoleMacros() {
  try {
    const data = await apiFetch("/api/macros");
    state.consoleMacros = Array.isArray(data.macros) ? data.macros : [];
    renderConsoleMacros();
  } catch (err) {
    console.warn("Failed to load console macros", err);
  }
}

function renderConsoleMacros() {
  const bar = $("console-quick-chips");
  if (!bar) return;
  bar.textContent = "";

  const tuneBtn = document.createElement("button");
  tuneBtn.type = "button";
  tuneBtn.className = "console-quick-chip console-quick-chip--primary";
  tuneBtn.textContent = "Macros";
  tuneBtn.addEventListener("click", openMacroEditorModal);
  bar.appendChild(tuneBtn);

  const macros = Array.isArray(state.consoleMacros) ? state.consoleMacros : [];
  macros.forEach((macro) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "console-quick-chip";
    btn.textContent = macro.label;
    btn.title = macro.command;
    btn.addEventListener("click", async () => {
      if (!state.selectedServerId) return;
      if (macro.autoExecute) {
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/console`, {
            method: "POST",
            body: JSON.stringify({ command: macro.command })
          });
          showToast(`Sent: ${macro.command}`);
          setTimeout(loadConsole, 200);
        } catch (err) {
          showToast(err.message, "error");
        }
      } else {
        const input = $("console-input");
        if (input) {
          input.value = macro.command;
          input.focus();
          renderConsoleAutocomplete();
        }
      }
    });
    bar.appendChild(btn);
  });
}

async function saveConsoleMacros(macros) {
  const data = await apiFetch("/api/macros", {
    method: "POST",
    body: JSON.stringify({ macros })
  });
  state.consoleMacros = Array.isArray(data.macros) ? data.macros : [];
  renderConsoleMacros();
  renderMacroEditorList();
}

function renderMacroEditorList() {
  const list = $("macro-editor-list");
  if (!list) return;
  const macros = Array.isArray(state.consoleMacros) ? state.consoleMacros : [];
  list.textContent = "";
  if (macros.length === 0) {
    const empty = document.createElement("div");
    empty.className = "player-sub";
    empty.textContent = "No macros configured. Add one below or click Reset.";
    list.appendChild(empty);
    return;
  }
  macros.forEach((macro) => {
    const row = document.createElement("div");
    row.className = "macro-editor-row";

    const info = document.createElement("div");
    info.style.minWidth = "0";
    info.style.flex = "1";

    const title = document.createElement("strong");
    title.textContent = macro.label;
    info.appendChild(title);

    const sub = document.createElement("div");
    sub.className = "player-sub mono";
    sub.textContent = `${macro.command} (${macro.autoExecute ? "auto-run" : "fill input"})`;
    info.appendChild(sub);

    const delBtn = document.createElement("button");
    delBtn.type = "button";
    delBtn.className = "btn btn-danger btn-sm";
    delBtn.textContent = "Delete";
    delBtn.addEventListener("click", async () => {
      try {
        await saveConsoleMacros(macros.filter((m) => m.id !== macro.id));
        showToast(`Deleted macro "${macro.label}"`);
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    row.appendChild(info);
    row.appendChild(delBtn);
    list.appendChild(row);
  });
}

function openMacroEditorModal() {
  renderMacroEditorList();
  $("macro-editor-modal")?.showModal();
}

async function loadCrashReport(explicitClick = false) {
  const banner = $("crash-diagnosis-banner");
  if (!state.selectedServerId || !banner) return;
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/crash`);
    if (!data.hasCrash || !data.report) {
      banner.classList.add("hidden");
      banner.innerHTML = "";
      if (explicitClick) showToast("No crash detected in server logs");
      return;
    }
    const r = data.report;
    const fixes = Array.isArray(r.suggestedFixes) ? r.suggestedFixes : [];
    banner.innerHTML = `
      <div class="crash-banner-header">
        <div>
          <strong>Crash Diagnosis: ${escapeHtml(r.title)}</strong>
          <span class="mono" style="font-size:11.5px;opacity:0.85;margin-left:8px;">(${escapeHtml(r.sourceFile || "Console Log")})</span>
        </div>
        <button type="button" id="btn-dismiss-crash" class="btn btn-ghost btn-sm">Dismiss</button>
      </div>
      <div class="crash-banner-summary">${escapeHtml(r.summary)}</div>
      ${r.logSnippet ? `<pre class="crash-banner-snippet">${escapeHtml(r.logSnippet)}</pre>` : ""}
      ${fixes.length > 0 ? `<div class="crash-banner-actions">${fixes.map((fix, idx) => `<button type="button" class="btn btn-secondary btn-sm crash-fix-btn" data-fix-idx="${idx}">${escapeHtml(fix.label)}</button>`).join("")}</div>` : ""}
    `;
    banner.classList.remove("hidden");
    $("btn-dismiss-crash")?.addEventListener("click", async () => {
      banner.classList.add("hidden");
      try { await apiFetch(`/api/servers/${state.selectedServerId}/crash/dismiss`, { method: "POST" }); } catch (_) { /* Ignore dismiss failure */ }
    });
    banner.querySelectorAll(".crash-fix-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const fix = fixes[Number(btn.dataset.fixIdx)];
        if (fix) applyCrashFix(fix);
      });
    });
  } catch (e) {
    if (explicitClick) showToast(e.message, "error");
  }
}

async function applyCrashFix(fix) {
  if (!state.selectedServerId) return;
  if (fix.actionType === "OPEN_FILE_EDITOR") {
    setActiveTab("content");
    setSubTab("content", "files");
    openFileEditor(fix.payload || "");
    return;
  }
  try {
    const res = await apiFetch(`/api/servers/${state.selectedServerId}/crash/fix`, {
      method: "POST",
      body: JSON.stringify({ actionType: fix.actionType, payload: fix.payload || "" })
    });
    showToast(res.message || "Quick fix applied");
    const banner = $("crash-diagnosis-banner");
    if (banner) banner.classList.add("hidden");
    await loadServerDetails();
  } catch (e) {
    showToast(e.message, "error");
  }
}

// Files

async function loadPlayers() {
  if (!state.selectedServerId) return;
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/players`);
    state.playersData = data;
    renderPlayersRoster();
  } catch (err) { console.warn("WebUI background request failed", err); }
}

function renderPlayersRoster() {
  const table = $("players-roster-table");
  const data = state.playersData || {};
  const online = data.onlinePlayers || [];
  const ops = data.ops || [];
  const whitelist = data.whitelist || [];
  const banned = data.bannedPlayers || [];
  const bannedIps = data.bannedIps || [];

  if ($("players-count-online")) $("players-count-online").textContent = String(online.length);
  if ($("players-count-ops")) $("players-count-ops").textContent = String(ops.length);
  if ($("players-count-whitelist")) $("players-count-whitelist").textContent = String(whitelist.length);
  if ($("players-count-banned")) $("players-count-banned").textContent = String(banned.length);
  if ($("players-count-bannedips")) $("players-count-bannedips").textContent = String(bannedIps.length);

  if (!table) return;
  const filter = state.playersFilter || "online";
  const q = (state.playersSearch || "").trim().toLowerCase();
  const opSet = new Set(ops.map((o) => String(o.name || "").toLowerCase()));

  let rows = [];
  if (filter === "online") {
    rows = online.map((name) => ({
      title: name,
      sub: opSet.has(String(name).toLowerCase()) ? "Online - Operator" : "Online Player",
      isOp: opSet.has(String(name).toLowerCase()),
      kind: "online"
    }));
  } else if (filter === "ops") {
    rows = ops.map((op) => ({
      title: op.name,
      sub: `OP Level ${op.level || 4}${op.uuid ? ` | ${op.uuid}` : ""}`,
      uuid: op.uuid || "",
      isOp: true,
      kind: "ops"
    }));
  } else if (filter === "whitelist") {
    rows = whitelist.map((w) => ({
      title: w.name,
      sub: w.uuid || "Whitelisted",
      uuid: w.uuid || "",
      isOp: opSet.has(String(w.name || "").toLowerCase()),
      kind: "whitelist"
    }));
  } else if (filter === "banned") {
    rows = banned.map((b) => ({
      title: b.name,
      sub: `${b.reason || "Banned"}${b.uuid ? ` | ${b.uuid}` : ""}`,
      uuid: b.uuid || "",
      isOp: false,
      kind: "banned"
    }));
  } else if (filter === "bannedIps") {
    rows = bannedIps.map((b) => ({
      title: b.ip,
      sub: b.reason || "Banned IP",
      isOp: false,
      kind: "bannedIps"
    }));
  }

  if (q) {
    rows = rows.filter((r) => `${r.title} ${r.sub}`.toLowerCase().includes(q));
  }

  if (rows.length === 0) {
    table.innerHTML = `<div class="empty-state" style="padding:28px 16px;"><h3>No Matching Entries</h3><p style="margin-bottom:0;">Players in this category will appear here.</p></div>`;
    return;
  }

  table.innerHTML = rows.map((r) => {
    const initial = escapeHtml(String(r.title || "?").charAt(0).toUpperCase());
    let actionsHtml = "";
    if (r.kind === "online") {
      actionsHtml = `
        <button type="button" class="btn btn-secondary btn-sm roster-manage-btn" data-name="${escapeHtml(r.title)}">Manage</button>
        ${r.isOp
          ? `<button type="button" class="btn btn-secondary btn-sm roster-deop-btn" data-name="${escapeHtml(r.title)}">De-OP</button>`
          : `<button type="button" class="btn btn-secondary btn-sm roster-op-btn" data-name="${escapeHtml(r.title)}">OP</button>`}
        <button type="button" class="btn btn-ghost btn-sm roster-kick-btn" data-name="${escapeHtml(r.title)}">Kick</button>
        <button type="button" class="btn btn-danger btn-sm roster-ban-btn" data-name="${escapeHtml(r.title)}">Ban</button>
      `;
    } else if (r.kind === "ops") {
      actionsHtml = `<button type="button" class="btn btn-ghost btn-sm roster-deop-btn" data-name="${escapeHtml(r.title)}">De-OP</button>`;
    } else if (r.kind === "whitelist") {
      actionsHtml = `<button type="button" class="btn btn-ghost btn-sm roster-wl-rm-btn" data-name="${escapeHtml(r.title)}">Remove</button>`;
    } else if (r.kind === "banned") {
      actionsHtml = `<button type="button" class="btn btn-secondary btn-sm roster-pardon-btn" data-name="${escapeHtml(r.title)}">Pardon</button>`;
    } else if (r.kind === "bannedIps") {
      actionsHtml = `<button type="button" class="btn btn-secondary btn-sm roster-pardonip-btn" data-ip="${escapeHtml(r.title)}">Pardon IP</button>`;
    }
    const avatarId = String(r.title || r.uuid || "").trim();
    const avatarHtml = r.kind !== "bannedIps" && avatarId
      ? `<img class="player-avatar-img" src="https://minotar.net/helm/${encodeURIComponent(avatarId)}/64.png" data-fallback="https://mc-heads.net/avatar/${encodeURIComponent(avatarId)}/64" loading="lazy" alt="">`
      : "";
    return `
      <div class="m3-table-row">
        <div style="display:flex;align-items:center;gap:12px;min-width:0;flex:1;">
          <span class="player-avatar-badge ${r.isOp ? "player-avatar-badge--op" : ""}">${initial}${avatarHtml}</span>
          <div style="min-width:0;">
            <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <strong class="${r.kind === "bannedIps" ? "mono" : ""}">${escapeHtml(r.title)}</strong>
              ${r.isOp ? `<span class="m3-chip m3-chip--warning">OP</span>` : ""}
            </div>
            <div class="player-sub mono" style="word-break:break-all;">${escapeHtml(r.sub)}</div>
          </div>
        </div>
        <div class="player-actions">${actionsHtml}</div>
      </div>
    `;
  }).join("");

  table.querySelectorAll(".player-avatar-img").forEach((img) => {
    img.addEventListener("error", () => {
      if (!img.dataset.fallbackTried && img.dataset.fallback) {
        img.dataset.fallbackTried = "1";
        img.src = img.dataset.fallback;
      } else {
        img.remove();
      }
    });
  });

  table.querySelectorAll(".roster-manage-btn").forEach((b) => {
    b.addEventListener("click", () => openPlayerActionModal(b.dataset.name));
  });
  table.querySelectorAll(".roster-op-btn").forEach((b) => {
    b.addEventListener("click", () => playerListAction("ops", { action: "add", name: b.dataset.name, level: 4 }));
  });
  table.querySelectorAll(".roster-deop-btn").forEach((b) => {
    b.addEventListener("click", async () => {
      const ok = await showConfirmDialog({ title: "Remove Operator", message: `Remove OP status from ${b.dataset.name}?`, confirmText: "De-OP" });
      if (ok) playerListAction("ops", { action: "remove", name: b.dataset.name });
    });
  });
  table.querySelectorAll(".roster-wl-rm-btn").forEach((b) => {
    b.addEventListener("click", () => playerListAction("whitelist", { action: "remove", name: b.dataset.name }));
  });
  table.querySelectorAll(".roster-kick-btn").forEach((b) => {
    b.addEventListener("click", async () => {
      const ok = await showConfirmDialog({ title: "Kick Player", message: `Kick ${b.dataset.name} from the server?`, confirmText: "Kick", destructive: true });
      if (ok) playerListAction("kick", { name: b.dataset.name, reason: "Kicked via Web Admin" });
    });
  });
  table.querySelectorAll(".roster-ban-btn").forEach((b) => {
    b.addEventListener("click", async () => {
      const ok = await showConfirmDialog({ title: "Ban Player", message: `Permanently ban ${b.dataset.name} from this server?`, confirmText: "Ban", destructive: true });
      if (ok) playerListAction("ban", { action: "add", name: b.dataset.name, reason: "Banned via Web Admin" });
    });
  });
  table.querySelectorAll(".roster-pardon-btn").forEach((b) => {
    b.addEventListener("click", () => playerListAction("ban", { action: "remove", name: b.dataset.name }));
  });
  table.querySelectorAll(".roster-pardonip-btn").forEach((b) => {
    b.addEventListener("click", () => playerListAction("ban-ip", { action: "remove", ip: b.dataset.ip }));
  });
}

function openPlayerActionModal(playerName) {
  if (!playerName) return;
  state.managingPlayer = playerName;
  const titleEl = $("player-action-title");
  if (titleEl) titleEl.textContent = `Manage ${playerName}`;
  const tpSelect = $("pa-tp-player");
  if (tpSelect) {
    const others = (state.playersData?.onlinePlayers || []).filter((p) => p.toLowerCase() !== playerName.toLowerCase());
    tpSelect.innerHTML = `<option value="">Select target player...</option>` +
      others.map((p) => `<option value="${escapeHtml(p)}">${escapeHtml(p)}</option>`).join("");
  }
  if ($("pa-mod-reason")) $("pa-mod-reason").value = "";
  openDialog("player-action-modal");
}

async function playerListAction(endpoint, payload) {
  if (!state.selectedServerId) return;
  try {
    await apiFetch(`/api/servers/${state.selectedServerId}/players/${endpoint}`, {
      method: "POST",
      body: JSON.stringify(payload)
    });
    showToast("Player list updated");
    await loadPlayers();
  } catch (e) {
    showToast(e.message, "error");
  }
}

// Performance
function formatUptime(sec) {
  const h = Math.floor(sec / 3600);
  const m = Math.floor((sec % 3600) / 60);
  const s = sec % 60;
  return h > 0 ? `${h}h ${m}m` : (m > 0 ? `${m}m ${s}s` : `${s}s`);
}

function recordPerfSample(serverId, cpu, ramUsed, ramMax, tps, mspt) {
  if (!serverId) return;
  if (!state.perfHistory[serverId]) state.perfHistory[serverId] = [];
  const hist = state.perfHistory[serverId];
  const now = Date.now();
  if (hist.length > 0 && now - hist[hist.length - 1].ts < 1800) return;
  const ramPct = ramMax > 0 ? Math.min(100, Math.max(0, (ramUsed / ramMax) * 100)) : 0;
  hist.push({
    ts: now,
    cpu: Math.min(100, Math.max(0, cpu)),
    ramPct,
    ramUsed,
    ramMax,
    tps: Math.min(20, Math.max(0, tps)),
    mspt: Math.max(0, mspt)
  });
  if (hist.length > 60) hist.shift();
}

function drawPerfCanvas(canvas, hist, emptyMsg, seriesList) {
  if (!canvas) return;
  const rect = canvas.parentElement.getBoundingClientRect();
  const width = Math.max(280, Math.floor(rect.width || 520));
  const height = Math.max(180, Math.floor(rect.height || 220));
  const dpr = window.devicePixelRatio || 1;
  canvas.width = width * dpr;
  canvas.height = height * dpr;

  const ctx = canvas.getContext("2d");
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  ctx.clearRect(0, 0, width, height);

  const padL = 38;
  const padR = 14;
  const padT = 14;
  const padB = 24;
  const plotW = width - padL - padR;
  const plotH = height - padT - padB;

  const gridColor = getCssToken("--ms-chart-grid");
  const mutedColor = getCssToken("--md-sys-color-on-surface-variant");
  const monoFont = getCssToken("--md-sys-typescale-font-mono");
  const sansFont = getCssToken("--md-sys-typescale-font-sans");

  ctx.font = `11px ${monoFont}`;
  ctx.textAlign = "right";
  ctx.textBaseline = "middle";
  for (let pct = 0; pct <= 100; pct += 25) {
    const y = padT + plotH - (pct / 100) * plotH;
    ctx.strokeStyle = gridColor;
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(padL, y);
    ctx.lineTo(padL + plotW, y);
    ctx.stroke();

    ctx.fillStyle = mutedColor;
    ctx.fillText(`${pct}%`, padL - 6, y);
  }

  if (hist.length === 0) {
    ctx.fillStyle = mutedColor;
    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    ctx.font = `13px ${sansFont}`;
    ctx.fillText(emptyMsg, width / 2, height / 2);
    return;
  }

  const drawSeries = (values, color, fillAlpha) => {
    if (values.length < 1) return;
    ctx.save();
    ctx.beginPath();
    values.forEach((v, i) => {
      const x = hist.length === 1 ? padL + plotW : padL + (i / (hist.length - 1)) * plotW;
      const y = padT + plotH - (Math.min(100, Math.max(0, v)) / 100) * plotH;
      if (i === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    });
    ctx.strokeStyle = color;
    ctx.lineWidth = 2;
    ctx.stroke();

    if (fillAlpha && values.length > 1) {
      const lastX = padL + plotW;
      ctx.lineTo(lastX, padT + plotH);
      ctx.lineTo(padL, padT + plotH);
      ctx.closePath();
      ctx.fillStyle = fillAlpha;
      ctx.fill();
    }
    ctx.restore();
  };

  seriesList.forEach((s) => drawSeries(s.values, s.color, s.fill));

  const fmtTime = (ts) => new Date(ts).toLocaleTimeString([], { hour12: false, minute: "2-digit", second: "2-digit" });
  const latest = hist[hist.length - 1];
  ctx.fillStyle = mutedColor;
  ctx.font = `11px ${monoFont}`;
  ctx.textBaseline = "top";
  ctx.textAlign = "left";
  ctx.fillText(fmtTime(hist[0].ts), padL, padT + plotH + 6);
  ctx.textAlign = "right";
  ctx.fillText(fmtTime(latest.ts), padL + plotW, padT + plotH + 6);
}

function renderPerfChart() {
  if (!state.selectedServerId) return;
  const hist = state.perfHistory[state.selectedServerId] || [];
  const summaryEl = $("perf-chart-summary");
  const memSummaryEl = $("perf-mem-summary");

  const primaryColor = getCssToken("--md-sys-color-primary");
  const primaryFill = getCssToken("--ms-chart-primary-fill");
  const tertiaryColor = getCssToken("--md-sys-color-tertiary");
  const tertiaryFill = getCssToken("--ms-chart-tertiary-fill");
  const warningColor = getCssToken("--md-sys-color-warning");

  if (hist.length === 0) {
    if (summaryEl) summaryEl.textContent = "Waiting for running server samples...";
    if (memSummaryEl) memSummaryEl.textContent = "Waiting for running server samples...";
  } else {
    const latest = hist[hist.length - 1];
    if (summaryEl) {
      summaryEl.textContent = `${hist.length} samples | CPU ${latest.cpu.toFixed(1)}% | TPS ${latest.tps.toFixed(1)} | MSPT ${latest.mspt.toFixed(1)} ms`;
    }
    if (memSummaryEl) {
      memSummaryEl.textContent = `${latest.ramUsed} / ${latest.ramMax} MB (${latest.ramPct.toFixed(0)}%)`;
    }
  }

  drawPerfCanvas($("perf-chart-cpu-canvas"), hist, "Start the server to record CPU and TPS.", [
    { values: hist.map((h) => h.cpu), color: primaryColor, fill: primaryFill },
    { values: hist.map((h) => (h.tps / 20) * 100), color: warningColor, fill: null }
  ]);

  drawPerfCanvas($("perf-chart-mem-canvas"), hist, "Start the server to record Memory usage.", [
    { values: hist.map((h) => h.ramPct), color: tertiaryColor, fill: tertiaryFill }
  ]);
}

async function loadPerformance() {
  if (!state.selectedServerId) return;
  try {
    const p = await apiFetch(`/api/servers/${state.selectedServerId}/performance`);
    const cpu = Number(p.cpuPercentage || 0);
    const ramUsed = Number(p.ramUsedMb || 0);
    const ramMax = Number(p.ramMaxMb || p.allocatedRamMb || 1);
    const tps = Number(p.tps ?? 20);
    const mspt = Number(p.mspt ?? 0);

    $("perf-cpu").textContent = `${Math.round(cpu)}%`;
    $("perf-ram").textContent = `${ramUsed} / ${ramMax} MB`;
    $("perf-tps").textContent = tps.toFixed(1);
    $("perf-mspt").textContent = `${mspt.toFixed(1)} ms`;
    $("perf-uptime").textContent = formatUptime(p.uptimeSeconds || 0);
    $("perf-disk").textContent = formatSize(p.serverStorageBytes || 0);
    $("perf-free-disk").textContent = `${((p.freeDeviceStorageBytes || 0) / (1024 * 1024 * 1024)).toFixed(1)} GB`;
    $("perf-aikar-status").textContent = p.aikarApplied
      ? "Aikar's G1GC flags are active on this server."
      : "Using default JVM flags. Apply Aikar's preset for lower GC pauses.";

    if (p.status === "RUNNING") {
      recordPerfSample(state.selectedServerId, cpu, ramUsed, ramMax, tps, mspt);
    }
    renderPerfChart();
  } catch (err) { console.warn("WebUI background request failed", err); }
}

// Automation
