"use strict";

function setCreateStep(step) {
  const isStep2 = step === 2;
  $("create-step-1")?.classList.toggle("hidden", isStep2);
  $("create-step-2")?.classList.toggle("hidden", !isStep2);
  $("create-step-ind-1")?.classList.toggle("active", !isStep2);
  $("create-step-ind-2")?.classList.toggle("active", isStep2);
}

function renderSoftwareCards(selectedType) {
  const grid = $("create-software-grid");
  if (!grid) return;
  grid.innerHTML = (state.softwareTypes || []).map((t) => `
    <button type="button" class="software-tile ${t.name === selectedType ? "active" : ""}" data-sw-type="${escapeHtml(t.name)}">
      <span class="software-tile-title">${escapeHtml(t.displayName)}</span>
      <span class="software-tile-desc">${escapeHtml(t.description || t.category || "Server Software")}</span>
    </button>
  `).join("");
  grid.querySelectorAll(".software-tile").forEach((tile) => {
    tile.addEventListener("click", () => {
      const type = tile.dataset.swType;
      $("create-type").value = type;
      grid.querySelectorAll(".software-tile").forEach((el) => el.classList.toggle("active", el === tile));
      loadVersionsForType(type);
    });
  });
}

async function openCreateModal() {
  $("create-error").classList.add("hidden");
  $("create-progress-box").classList.add("hidden");
  $("submit-create-btn").disabled = false;
  $("create-eula").checked = false;
  setCreateStep(1);

  const usedPorts = new Set(state.servers.map((s) => s.port));
  let nextPort = 25565;
  while (usedPorts.has(nextPort)) nextPort++;
  $("create-port").value = nextPort;

  openDialog("create-modal");

  if (state.softwareTypes.length === 0) {
    try {
      const data = await apiFetch("/api/software/types");
      state.softwareTypes = data.types || [];
      $("create-type").innerHTML = state.softwareTypes.map((t) =>
        `<option value="${escapeHtml(t.name)}"${t.unsupportedOnHost ? " disabled" : ""}>${escapeHtml(t.displayName)}${t.unsupportedOnHost ? " (Unavailable on this host)" : ""}</option>`
      ).join("");
    } catch (e) {
      $("create-error").textContent = e.message;
      $("create-error").classList.remove("hidden");
    }
  }
  const currentType = $("create-type").value || state.softwareTypes[0]?.name || "PAPER";
  $("create-type").value = currentType;
  renderSoftwareCards(currentType);
  await loadVersionsForType(currentType);
}

async function loadVersionsForType(type) {
  const sel = $("create-version");
  const quick = $("create-quick-versions");
  sel.innerHTML = `<option value="">Loading versions...</option>`;
  if (quick) quick.innerHTML = "";
  sel.disabled = true;
  try {
    const data = await apiFetch(`/api/software/versions?type=${encodeURIComponent(type)}`);
    const versions = data.versions || [];
    sel.innerHTML = versions.map((v) => `<option value="${escapeHtml(v)}">${escapeHtml(v)}</option>`).join("");
    if (quick && versions.length > 0) {
      const top = versions.slice(0, 5);
      quick.innerHTML = top.map((v, idx) =>
        `<button type="button" class="quick-version-chip ${idx === 0 ? "active" : ""}" data-ver="${escapeHtml(v)}">${escapeHtml(v)}</button>`
      ).join("");
      quick.querySelectorAll(".quick-version-chip").forEach((chip) => {
        chip.addEventListener("click", () => {
          sel.value = chip.dataset.ver;
          quick.querySelectorAll(".quick-version-chip").forEach((c) => c.classList.toggle("active", c === chip));
        });
      });
    }
  } catch (e) {
    sel.innerHTML = `<option value="1.21.4">1.21.4</option>`;
  } finally {
    sel.disabled = false;
  }
}

async function pollCreationJob(jobId) {
  while (true) {
    await new Promise((r) => setTimeout(r, 700));
    const job = await apiFetch(`/api/servers/jobs/${encodeURIComponent(jobId)}`);
    $("create-progress-msg").textContent = job.message || "Working...";
    $("create-progress-pct").textContent = `${job.progress || 0}%`;
    $("create-progress-fill").style.width = `${job.progress || 0}%`;

    if (job.status === "done") {
      closeDialog("create-modal");
      showToast("Server created! Click the green Start button above to launch it.");
      await loadServers();
      if (job.serverId) selectServer(job.serverId);
      const startBtn = $("btn-start");
      if (startBtn) {
        startBtn.classList.remove("btn-pulse-highlight");
        void startBtn.offsetWidth;
        startBtn.classList.add("btn-pulse-highlight");
        setTimeout(() => startBtn.classList.remove("btn-pulse-highlight"), 6000);
      }
      return;
    }
    if (job.status === "error") {
      throw new Error(job.message || "Server creation failed");
    }
  }
}

async function loadCloudAccount(forceRefresh = false) {
  try {
    const c = forceRefresh
      ? await apiFetch("/api/cloud/refresh", { method: "POST" })
      : await apiFetch("/api/cloud/status");
    if (typeof c.isPlayStore === "boolean") {
      state.isPlayStore = c.isPlayStore;
      applyUserPermissionsUi();
    }
    state.cloudLinked = !!c.isLinked;
    const normalizedSubs = [];
    const seenSubs = new Set();
    (c.subdomainDetails || []).forEach((d) => {
      const sub = String(d?.subdomain || "").trim().toLowerCase();
      if (!sub || seenSubs.has(sub)) return;
      seenSubs.add(sub);
      const domain = String(d?.domain || "play.mineserve.app").trim() || "play.mineserve.app";
      const region = String(d?.region || "us-east").trim() || "us-east";
      normalizedSubs.push({
        subdomain: sub,
        domain,
        region,
        hostname: d?.hostname || `${sub}.${domain}`
      });
    });
    (c.activeSubdomains || []).forEach((raw) => {
      const sub = String(raw || "").trim().toLowerCase();
      if (!sub || seenSubs.has(sub)) return;
      seenSubs.add(sub);
      normalizedSubs.push({
        subdomain: sub,
        domain: "play.mineserve.app",
        region: "us-east",
        hostname: `${sub}.play.mineserve.app`
      });
    });
    state.cloudSubdomains = c.isLinked ? normalizedSubs : [];

    const signinBox = $("cloud-signin-box");
    const logoutBtn = $("cloud-logout-btn");
    const badge = $("cloud-tier-badge");
    const sidebarBadge = $("sidebar-cloud-badge");
    if (c.isLinked) {
      const usedMb = ((c.storageUsedBytes || 0) / (1024 * 1024)).toFixed(1);
      const quotaGb = ((c.storageQuotaBytes || 0) / (1024 * 1024 * 1024)).toFixed(0);
      const hostList = state.cloudSubdomains.map((s) => s.hostname).join(", ") || "none";
      $("cloud-status-summary").textContent = `Signed in as ${c.email || "user"} · Tier: ${c.tier} · Cloud Storage: ${usedMb} MB / ${quotaGb} GB · Active Subdomains: ${hostList}`;
      if (badge) badge.textContent = `${c.tier || "FREE"} PLAN`;
      if (sidebarBadge) {
        sidebarBadge.textContent = String(c.tier || "FREE").toUpperCase();
        sidebarBadge.classList.remove("hidden");
      }
      signinBox?.classList.add("hidden");
      logoutBtn?.classList.remove("hidden");
    } else {
      $("cloud-status-summary").textContent = "Your host runs Minecraft servers 100% free forever (with Bore, Playit.gg, UPnP, and local/WebDAV backups). MineServe Cloud is an optional add-on that adds custom *.play.mineserve.app addresses, remote browser Web Admin from anywhere, and encrypted Cloudflare R2 backups.";
      if (badge) badge.textContent = "OPTIONAL ADD-ON";
      sidebarBadge?.classList.add("hidden");
      signinBox?.classList.remove("hidden");
      logoutBtn?.classList.add("hidden");
    }
    syncCloudUnlinkedCallouts();
    if (typeof renderCloudClaimedSubdomains === "function") {
      renderCloudClaimedSubdomains();
    }
  } catch (err) {
    $("cloud-status-summary").textContent = err.message || "Unable to load cloud status.";
  }
}

function renderWhatsNewModal(data) {
  if (!data) return;
  if ($("whatsnew-title")) $("whatsnew-title").textContent = data.headline || "What's New in MineServe";
  if ($("whatsnew-version-badge")) $("whatsnew-version-badge").textContent = data.displayVersion || "v1.8";
  if ($("whatsnew-subtitle")) $("whatsnew-subtitle").textContent = data.subtitle || "";
  if ($("open-whatsnew-from-settings-btn")) {
    $("open-whatsnew-from-settings-btn").textContent = `What's New in ${data.displayVersion || "v1.8"}`;
  }
  const showEnabled = data.showOnUpdateEnabled !== false;
  if ($("settings-whatsnew-autoshow")) $("settings-whatsnew-autoshow").checked = showEnabled;
  if ($("whatsnew-never-show-chk")) $("whatsnew-never-show-chk").checked = !showEnabled;

  const listEl = $("whatsnew-features-list");
  if (listEl) {
    const features = data.features || [];
    listEl.innerHTML = features.map((f) => `
        <div class="m3-card" style="background:var(--md-sys-color-surface-container-low);padding:14px;">
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:6px;">
            <span class="status-badge RUNNING">${escapeHtml(f.badge || "NEW")}</span>
            <strong style="font-size:15px;color:var(--md-sys-color-on-surface);">${escapeHtml(f.title || "")}</strong>
          </div>
          <div class="player-sub" style="line-height:1.55;margin-bottom:10px;">${escapeHtml(f.summary || "")}</div>
          <div class="m3-card" style="background:var(--md-sys-color-surface-container);padding:10px 12px;">
            <div style="font-size:11px;font-weight:700;color:var(--md-sys-color-primary);text-transform:uppercase;margin-bottom:6px;">Where to find it</div>
            <ol style="margin:0;padding-left:18px;font-size:12px;color:var(--md-sys-color-on-surface);line-height:1.6;">
              ${(f.stepsToFind || []).map((s) => `<li>${escapeHtml(s)}</li>`).join("")}
            </ol>
          </div>
        </div>
      `).join("");
  }
}

async function loadWhatsNewData(openModalIfAutoOrForced = false, forceOpen = false) {
  try {
    const data = await apiFetch("/api/whats-new");
    renderWhatsNewModal(data);
    if (forceOpen || (openModalIfAutoOrForced && data.shouldAutoShow)) {
      openDialog("whatsnew-modal");
      // Immediately mark seen on the host so neither Desktop/Android nor Web UI auto-pops it again
      await apiFetch("/api/whats-new", {
        method: "POST",
        body: JSON.stringify({ markSeen: true })
      });
    }
  } catch (err) { console.warn("WebUI background request failed", err); }
}

// Event Listeners

function renderUserServerCheckboxes() {
  const box = $("new-user-servers-box");
  if (!box) return;
  if (!state.servers.length) {
    box.innerHTML = `<div class="player-sub">No servers created yet.</div>`;
    return;
  }
  box.innerHTML = state.servers.map((s) => `
    <label class="checkbox-label">
      <input type="checkbox" name="new-user-srv" value="${escapeHtml(s.id)}">
      <span>${escapeHtml(s.name)}</span>
    </label>
  `).join("");
}

async function loadPanelUsers() {
  const list = $("users-list");
  if (!list) return;
  try {
    const data = await apiFetch("/api/users");
    const users = data.users || [];
    list.innerHTML = users.map((u) => {
      const scope = u.restrictServers
        ? `Scoped (${(u.allowedServerIds || []).length} server(s))`
        : "All servers";
      const lastLogin = u.lastLoginAt ? new Date(u.lastLoginAt).toLocaleString() : "Never";
      return `
        <div class="m3-table-row">
          <div>
            <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <strong>${escapeHtml(u.username)}</strong>
              <span class="role-badge ${escapeHtml(u.role)}">${escapeHtml(u.roleLabel || u.role)}</span>
              ${!u.enabled ? `<span class="status-badge ERROR">DISABLED</span>` : ""}
            </div>
            <div class="player-sub mono">${escapeHtml(scope)} | Last login: ${escapeHtml(lastLogin)}</div>
          </div>
          <div class="player-actions">
            <button class="btn btn-secondary btn-sm" data-user-toggle="${escapeHtml(u.id)}" data-enabled="${u.enabled ? "1" : "0"}">${u.enabled ? "Disable" : "Enable"}</button>
            <button class="btn btn-secondary btn-sm" data-user-reset="${escapeHtml(u.id)}" data-username="${escapeHtml(u.username)}">Reset PW</button>
            <button class="btn btn-danger btn-sm" data-user-del="${escapeHtml(u.id)}" data-username="${escapeHtml(u.username)}">Delete</button>
          </div>
        </div>
      `;
    }).join("");

    list.querySelectorAll("[data-user-toggle]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.dataset.userToggle;
        const currentlyEnabled = btn.dataset.enabled === "1";
        try {
          await apiFetch(`/api/users/${id}`, {
            method: "PUT",
            body: JSON.stringify({ enabled: !currentlyEnabled })
          });
          showToast(currentlyEnabled ? "User disabled" : "User enabled");
          await Promise.all([loadPanelUsers(), loadActiveSessions(), loadAuditLog()]);
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });

    list.querySelectorAll("[data-user-reset]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.dataset.userReset;
        const uname = btn.dataset.username;
        const newPw = await showPromptDialog({
          title: "Reset User Password",
          message: `Enter a new password for ${uname} (min 6 chars):`,
          inputType: "password",
          placeholder: "New password",
          confirmText: "Reset Password"
        });
        if (!newPw) return;
        try {
          await apiFetch(`/api/users/${id}`, {
            method: "PUT",
            body: JSON.stringify({ password: newPw })
          });
          showToast(`Password reset for ${uname}`);
          loadAuditLog();
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });

    list.querySelectorAll("[data-user-del]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.dataset.userDel;
        const uname = btn.dataset.username;
        const ok = await showConfirmDialog({
          title: "Delete User Account",
          message: `Delete user '${uname}'? Active sessions for this user will be invalidated.`,
          confirmText: "Delete User",
          destructive: true
        });
        if (!ok) return;
        try {
          await apiFetch(`/api/users/${id}`, { method: "DELETE" });
          showToast(`Deleted user ${uname}`);
          await Promise.all([loadPanelUsers(), loadActiveSessions(), loadAuditLog()]);
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });
  } catch (err) {
    list.innerHTML = `<div class="player-sub">${escapeHtml(err.message)}</div>`;
  }
}

async function loadActiveSessions() {
  const list = $("sessions-list");
  if (!list) return;
  try {
    const data = await apiFetch("/api/sessions");
    const sessions = data.sessions || [];
    if (!sessions.length) {
      list.innerHTML = `<div class="player-sub">No active sessions.</div>`;
      return;
    }
    list.innerHTML = sessions.map((s) => `
      <div class="m3-table-row">
        <div>
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
            <strong>${escapeHtml(s.username)}</strong>
            <span class="role-badge ${escapeHtml(s.role)}">${escapeHtml(s.role)}</span>
            ${s.isCurrent ? `<span class="status-badge RUNNING">THIS SESSION</span>` : ""}
          </div>
          <div class="player-sub mono">IP: ${escapeHtml(s.clientIp || "unknown")} | Signed in ${escapeHtml(new Date(s.createdAt).toLocaleString())}</div>
        </div>
        <div class="player-actions">
          <button class="btn btn-danger btn-sm" data-revoke-session="${escapeHtml(s.id)}">Revoke</button>
        </div>
      </div>
    `).join("");

    list.querySelectorAll("[data-revoke-session]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        try {
          await apiFetch(`/api/sessions/${btn.dataset.revokeSession}`, { method: "DELETE" });
          showToast("Session revoked");
          await Promise.all([loadActiveSessions(), loadAuditLog()]);
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });
  } catch (err) {
    list.innerHTML = `<div class="player-sub">${escapeHtml(err.message)}</div>`;
  }
}

function auditCategoryFor(action) {
  const a = String(action || "").toUpperCase();
  if (a.includes("LOGIN") || a.includes("LOGOUT") || a.includes("PASSWORD")) return "AUTH";
  if (a.startsWith("SERVER_")) return "SERVER";
  if (a === "CONSOLE_CMD") return "CONSOLE";
  if (a.startsWith("FILE_") || a.startsWith("DIR_") || a.includes("UPLOAD") || a.includes("IMPORT")) return "FILES";
  if (a.startsWith("PLAYER")) return "PLAYERS";
  if (a.startsWith("USER_") || a.startsWith("SESSION_")) return "USERS";
  return "SETTINGS";
}

function getFilteredAuditEntries() {
  const all = state.auditEntries || [];
  const q = ($("audit-search-input")?.value || "").trim().toLowerCase();
  const cat = $("audit-category-filter")?.value || "ALL";
  const usr = $("audit-user-filter")?.value || "ALL";
  return all.filter((e) => {
    if (cat !== "ALL" && auditCategoryFor(e.action) !== cat) return false;
    if (usr !== "ALL" && e.username !== usr) return false;
    if (q) {
      const hay = `${e.username} ${e.role} ${e.action} ${e.target} ${e.details} ${e.clientIp}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });
}

function renderFilteredAuditLog() {
  const tbody = $("audit-table-body");
  const summary = $("audit-summary-line");
  if (!tbody) return;
  const filtered = getFilteredAuditEntries();
  const total = (state.auditEntries || []).length;
  if (summary) {
    summary.textContent = `Showing ${filtered.length} of ${total} audit event(s)`;
  }
  if (!filtered.length) {
    tbody.innerHTML = `<tr><td colspan="6" class="player-sub" style="text-align:center;padding:24px;">No matching audit events found.</td></tr>`;
    return;
  }
  tbody.innerHTML = filtered.map((e) => `
    <tr>
      <td class="mono" style="white-space:nowrap;font-size:12px;">${escapeHtml(new Date(e.timestamp).toLocaleString())}</td>
      <td style="white-space:nowrap;">
        <strong>${escapeHtml(e.username)}</strong>
        <span class="role-badge ${escapeHtml(e.role || "VIEWER")}" style="margin-left:4px;">${escapeHtml(e.role || "")}</span>
      </td>
      <td style="white-space:nowrap;"><span class="role-badge">${escapeHtml(e.action)}</span></td>
      <td>${escapeHtml(e.target || "-")}</td>
      <td class="mono" style="font-size:12px;word-break:break-word;">${escapeHtml(e.details || "")}</td>
      <td class="mono" style="white-space:nowrap;font-size:12px;">${escapeHtml(e.clientIp || "")}</td>
    </tr>
  `).join("");
}

function exportAuditCsv() {
  const rows = getFilteredAuditEntries();
  const csvEscape = (v) => `"${String(v ?? "").replace(/"/g, '""')}"`;
  const header = ["Timestamp", "Username", "Role", "Action", "Target", "Details", "IP"].join(",");
  const lines = rows.map((e) => [
    new Date(e.timestamp).toISOString(),
    e.username,
    e.role,
    e.action,
    e.target,
    e.details,
    e.clientIp
  ].map(csvEscape).join(","));
  const blob = new Blob([[header, ...lines].join("\n")], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = `mineserve-audit-log-${Date.now()}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}

async function loadJavaRuntimes() {
  const list = $("java-runtimes-list");
  const statusEl = $("java-manager-status");
  if (!list) return;
  try {
    const data = await apiFetch("/api/java");
    const runtimes = data.runtimes || [];
    const installing = data.installingVersion;
    if (data.error) {
      statusEl.textContent = `Error: ${data.error}`;
    } else if (installing) {
      statusEl.textContent = `Installing Java ${installing}: ${data.statusMessage || "Working..."}`;
    } else if (data.statusMessage) {
      statusEl.textContent = data.statusMessage;
    } else {
      statusEl.textContent = "Manage OpenJDK runtimes installed on this host.";
    }

    list.innerHTML = runtimes.map((r) => `
      <div class="m3-table-row">
        <div>
          <strong>OpenJDK ${r.version}</strong>
          <span class="status-badge ${r.installed ? "RUNNING" : ""}" style="margin-left:8px;">
            ${r.installed ? "INSTALLED" : (installing === r.version ? "INSTALLING..." : "NOT INSTALLED")}
          </span>
        </div>
        <div class="player-actions">
          ${!r.installed ? `<button type="button" class="btn btn-primary btn-sm" data-install-java="${r.version}" ${installing ? "disabled" : ""}>Install Java ${r.version}</button>` : ""}
        </div>
      </div>
    `).join("");

    list.querySelectorAll("[data-install-java]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const ver = parseInt(btn.dataset.installJava, 10);
        try {
          await apiFetch("/api/java/install", {
            method: "POST",
            body: JSON.stringify({ version: ver })
          });
          showToast(`Started installing OpenJDK ${ver}`);
          loadJavaRuntimes();
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });

    if (installing && $("host-tools-modal")?.open) {
      setTimeout(() => {
        if ($("host-tools-modal")?.open) loadJavaRuntimes();
      }, 2500);
    }
  } catch (err) {
    if (statusEl) statusEl.textContent = err.message;
  }
}

async function loadUpgradeVersions() {
  const sel = $("upgrade-version-select");
  const lbl = $("upgrade-current-label");
  const buildStatusEl = $("upgrade-build-status");
  const srv = state.servers.find((s) => s.id === state.selectedServerId);
  if (!sel || !srv) return;
  if (lbl) lbl.textContent = `Current: ${srv.type} ${srv.version}`;
  if (buildStatusEl) buildStatusEl.textContent = "Checking latest server build...";
  sel.innerHTML = `<option value="">Loading versions...</option>`;

  apiFetch(`/api/servers/${state.selectedServerId}/build-status`).then((b) => {
    if (!buildStatusEl) return;
    const cur = b.currentBuild ? `Build #${b.currentBuild}` : "Unknown build";
    if (b.latestBuild) {
      if (b.updateAvailable) {
        buildStatusEl.textContent = `Installed: ${cur} · Latest build available: #${b.latestBuild} (click "Update Latest Build" to update without changing Minecraft version)`;
      } else {
        buildStatusEl.textContent = `Installed: ${cur} · You are on the latest build (#${b.latestBuild}) for ${b.currentVersion}.`;
      }
    } else {
      buildStatusEl.textContent = `Upgrade ${b.currentVersion} to another version or reinstall the latest build in place.`;
    }
  }).catch(() => {
    if (buildStatusEl) buildStatusEl.textContent = "Upgrade Minecraft version or update to the latest server build in place.";
  });

  try {
    const data = await apiFetch(`/api/software/versions?type=${encodeURIComponent(srv.type)}`);
    const versions = data.versions || [];
    if (!versions.length) {
      sel.innerHTML = `<option value="">No versions available</option>`;
      return;
    }
    sel.innerHTML = versions.map((v) => `<option value="${escapeHtml(v)}" ${v === srv.version ? "selected" : ""}>${escapeHtml(v)}${v === srv.version ? " (Current)" : ""}</option>`).join("");
  } catch (_) {
    sel.innerHTML = `<option value="">Unable to fetch versions</option>`;
  }
}

async function loadAuditLog() {
  const tbody = $("audit-table-body");
  if (!tbody) return;
  const limit = parseInt($("audit-limit-select")?.value, 10) || 250;
  try {
    const data = await apiFetch(`/api/audit?limit=${limit}`);
    state.auditEntries = data.entries || [];
    const userSel = $("audit-user-filter");
    if (userSel) {
      const prev = userSel.value || "ALL";
      const users = Array.from(new Set(state.auditEntries.map((e) => e.username).filter(Boolean))).sort();
      userSel.innerHTML = `<option value="ALL">All Users</option>` + users.map((u) => `<option value="${escapeHtml(u)}">${escapeHtml(u)}</option>`).join("");
      userSel.value = users.includes(prev) ? prev : "ALL";
    }
    renderFilteredAuditLog();
  } catch (err) {
    tbody.innerHTML = `<tr><td colspan="6" class="player-sub" style="text-align:center;padding:24px;">${escapeHtml(err.message)}</td></tr>`;
  }
}

