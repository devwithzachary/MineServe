"use strict";

function formatSize(bytes) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

async function loadFiles(path = "") {
  if (!state.selectedServerId) return;
  state.currentPath = path;
  $("files-current-path").textContent = "/" + path;
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/files?path=${encodeURIComponent(path)}`);
    const list = $("files-list");
    const files = data.files || [];
    if (files.length === 0) {
      list.innerHTML = `<div class="player-sub" style="padding: 16px;">Empty directory - drag &amp; drop files here to upload</div>`;
      return;
    }
    const iconFolder = `<svg class="ms-icon ms-icon--sm ms-icon--primary" viewBox="0 0 24 24" fill="currentColor"><path d="M4 20q-.825 0-1.412-.587T2 18V6q0-.825.588-1.412T4 4h6l2 2h8q.825 0 1.413.588T22 8v10q0 .825-.587 1.413T20 20z"/></svg>`;
    const iconZip = `<svg class="ms-icon ms-icon--sm ms-icon--tertiary" viewBox="0 0 24 24" fill="currentColor"><path d="M14 14v-2h-2v2zm2-2v-2h-2v2zm-2-2V8h-2v2zm-10 10q-.825 0-1.412-.587T2 18V6q0-.825.588-1.412T4 4h6l2 2h8q.825 0 1.413.588T22 8v10q0 .825-.587 1.413T20 20z"/></svg>`;
    const iconFile = `<svg class="ms-icon ms-icon--sm" viewBox="0 0 24 24" fill="currentColor"><path d="M6 22q-.825 0-1.412-.587T4 20V4q0-.825.588-1.412T6 2h8l6 6v12q0 .825-.587 1.413T18 22zm7-13h5l-5-5z"/></svg>`;
    const iconDownload = `<svg class="ms-icon ms-icon--sm" viewBox="0 0 24 24" fill="currentColor"><path d="m12 16l-5-5l1.4-1.45l2.6 2.6V4h2v8.15l2.6-2.6L17 11zm-6 4q-.825 0-1.412-.587T4 18v-3h2v3h12v-3h2v3q0 .825-.587 1.413T18 20z"/></svg>`;
    const iconExtract = `<svg class="ms-icon ms-icon--sm" viewBox="0 0 24 24" fill="currentColor"><path d="M11 16V7.85l-2.6 2.6L7 9l5-5l5 5l-1.4 1.45l-2.6-2.6V16zm-5 4q-.825 0-1.412-.587T4 18v-3h2v3h12v-3h2v3q0 .825-.587 1.413T18 20z"/></svg>`;
    const iconCopy = `<svg class="ms-icon ms-icon--sm" viewBox="0 0 24 24" fill="currentColor"><path d="M9 18q-.825 0-1.412-.587T7 16V4q0-.825.588-1.412T9 2h9q.825 0 1.413.588T20 4v12q0 .825-.587 1.413T18 18zm0-2h9V4H9zm-4 6q-.825 0-1.412-.587T3 20V6h2v14h11v2z"/></svg>`;
    const iconEdit = `<svg class="ms-icon ms-icon--sm" viewBox="0 0 24 24" fill="currentColor"><path d="M3 21v-4.25L16.2 3.575q.3-.275.663-.425t.762-.15t.775.15t.65.45L20.425 5q.3.275.438.65T21 6.4q0 .4-.137.763t-.438.662L7.25 21zM17.6 7.8L19 6.4L17.6 5l-1.4 1.4z"/></svg>`;
    const iconDelete = `<svg class="ms-icon ms-icon--sm ms-icon--error" viewBox="0 0 24 24" fill="currentColor"><path d="M7 21q-.825 0-1.412-.587T5 19V6H4V4h5V3h6v1h5v2h-1v13q0 .825-.587 1.413T17 21zm2-4h2V8H9zm4 0h2V8h-2z"/></svg>`;

    list.innerHTML = files.map((f) => {
      const isZip = !f.isDirectory && f.name.toLowerCase().endsWith(".zip");
      return `
      <div class="file-row">
        <button class="file-name-btn" data-path="${escapeHtml(f.relativePath)}" data-dir="${f.isDirectory}" data-editable="${f.isEditable}">
          ${f.isDirectory ? iconFolder : (isZip ? iconZip : iconFile)}
          <span>${escapeHtml(f.name)}</span>
        </button>
        <div class="file-meta">
          <span>${f.isDirectory ? "Folder" : formatSize(f.sizeBytes)}</span>
          ${!f.isDirectory ? `<a class="btn-icon" href="/api/servers/${encodeURIComponent(state.selectedServerId)}/files/download?path=${encodeURIComponent(f.relativePath)}" download title="Download">${iconDownload}</a>` : ""}
          ${isZip ? `<button type="button" class="btn-icon file-unzip-btn" data-path="${escapeHtml(f.relativePath)}" title="Unzip Archive">${iconExtract}</button>` : ""}
          ${!f.isDirectory ? `<button type="button" class="btn-icon file-dup-btn" data-path="${escapeHtml(f.relativePath)}" title="Duplicate">${iconCopy}</button>` : ""}
          <button type="button" class="btn-icon file-rename-btn" data-path="${escapeHtml(f.relativePath)}" data-name="${escapeHtml(f.name)}" title="Rename">${iconEdit}</button>
          <button type="button" class="btn-icon file-del-btn" data-path="${escapeHtml(f.relativePath)}" title="Delete">${iconDelete}</button>
        </div>
      </div>
    `;
    }).join("");

    list.querySelectorAll(".file-name-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const rel = btn.dataset.path;
        if (btn.dataset.dir === "true") {
          loadFiles(rel);
        } else if (btn.dataset.editable === "true") {
          openFileEditor(rel);
        } else {
          showToast("Binary or large file cannot be edited in browser (use Download)", "error");
        }
      });
    });

    list.querySelectorAll(".file-dup-btn").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const rel = btn.dataset.path;
        try {
          const res = await apiFetch(`/api/servers/${state.selectedServerId}/files/duplicate`, {
            method: "POST",
            body: JSON.stringify({ path: rel })
          });
          showToast(res.fileName ? `Duplicated as ${res.fileName}` : "File duplicated");
          loadFiles(state.currentPath);
        } catch (e) {
          showToast(e.message, "error");
        }
      });
    });

    list.querySelectorAll(".file-rename-btn").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const rel = btn.dataset.path;
        const oldName = btn.dataset.name;
        const newName = await showPromptDialog({
          title: "Rename Item",
          message: `Rename "${oldName}" to:`,
          defaultValue: oldName,
          confirmText: "Rename"
        });
        if (!newName || newName.trim() === oldName) return;
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/files/rename`, {
            method: "POST",
            body: JSON.stringify({ path: rel, newName: newName.trim() })
          });
          showToast("Renamed");
          loadFiles(state.currentPath);
        } catch (e) {
          showToast(e.message, "error");
        }
      });
    });

    list.querySelectorAll(".file-unzip-btn").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const rel = btn.dataset.path;
        const ok = await showConfirmDialog({
          title: "Extract Archive",
          message: `Extract "${rel}" into the current folder?`,
          confirmText: "Extract"
        });
        if (!ok) return;
        try {
          const res = await apiFetch(`/api/servers/${state.selectedServerId}/files/unzip`, {
            method: "POST",
            body: JSON.stringify({ path: rel, deleteZipAfter: false })
          });
          showToast(`Extracted ${res.extractedCount || 0} file(s)`);
          loadFiles(state.currentPath);
        } catch (e) {
          showToast(e.message, "error");
        }
      });
    });

    list.querySelectorAll(".file-del-btn").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const rel = btn.dataset.path;
        const ok = await showConfirmDialog({
          title: "Delete File",
          message: `Permanently delete "${rel}"?`,
          confirmText: "Delete",
          destructive: true
        });
        if (!ok) return;
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/files/delete`, {
            method: "POST",
            body: JSON.stringify({ path: rel })
          });
          showToast("Deleted");
          if (state.editingFile === rel) {
            closeFileEditor();
          }
          loadFiles(state.currentPath);
        } catch (e) {
          showToast(e.message, "error");
        }
      });
    });
  } catch (e) {
    showToast(e.message, "error");
  }
}

async function openFileEditor(relPath) {
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/files/read?path=${encodeURIComponent(relPath)}`);
    state.editingFile = relPath;
    $("editor-filename").textContent = relPath;
    if (typeof setCodeEditorFile === "function") {
      setCodeEditorFile(relPath, data.content || "");
    } else {
      $("editor-textarea").value = data.content || "";
    }
    $("file-editor-pane").classList.remove("hidden");
    document.querySelector(".files-layout").classList.add("editing");
  } catch (e) {
    showToast(e.message, "error");
  }
}

function closeFileEditor() {
  state.editingFile = null;
  if (typeof toggleCodeEditorFind === "function") toggleCodeEditorFind(false);
  $("file-editor-pane")?.classList.add("hidden");
  document.querySelector(".files-layout")?.classList.remove("editing");
}

// Settings & Properties

async function loadBackups() {
  if (!state.selectedServerId) return;
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/backups`);
    const list = $("backups-list");
    const backups = data.backups || [];
    if (backups.length === 0) {
      list.innerHTML = `<div class="player-sub" style="padding:14px;">No backups yet.</div>`;
    } else {
      const canManageBackups = hasPerm("SERVER_BACKUPS_MANAGE");
      list.innerHTML = backups.map((b) => `
      <div class="m3-table-row">
        <div>
          <div class="mono"><strong>${escapeHtml(b.fileName)}</strong></div>
          <div class="player-sub mono">${b.isWorldOnly ? "World Only" : "Full Server"} | ${formatSize(b.sizeBytes)} | ${new Date(b.timestamp).toLocaleString()}</div>
        </div>
        <div class="player-actions">
          <a class="btn btn-secondary btn-sm" href="/api/servers/${state.selectedServerId}/backups/download?file=${encodeURIComponent(b.fileName)}" download>Download</a>
          ${canManageBackups ? `
            <button class="btn btn-secondary btn-sm backup-cloud-upload-btn" data-file="${escapeHtml(b.fileName)}">Cloud Sync</button>
            <button class="btn btn-ghost btn-sm backup-restore-btn" data-file="${escapeHtml(b.fileName)}">Restore</button>
            <button class="btn btn-danger btn-sm backup-del-btn" data-file="${escapeHtml(b.fileName)}">Delete</button>
          ` : ""}
        </div>
      </div>
    `).join("");

      list.querySelectorAll(".backup-cloud-upload-btn").forEach((b) => {
        b.addEventListener("click", async () => {
          b.disabled = true;
          b.textContent = "Uploading...";
          try {
            await apiFetch(`/api/servers/${state.selectedServerId}/backups/cloud/upload`, {
              method: "POST", body: JSON.stringify({ fileName: b.dataset.file })
            });
            showToast("Uploaded to MineServe Cloud");
            loadCloudBackups();
          } catch (err) {
            showToast(err.message, "error");
          } finally {
            b.disabled = false;
            b.textContent = "Cloud Sync";
          }
        });
      });

      list.querySelectorAll(".backup-restore-btn").forEach((b) => {
        b.addEventListener("click", async () => {
          const ok = await showConfirmDialog({
            title: "Restore Backup",
            message: `Restore "${b.dataset.file}"? Stop the server first.`,
            confirmText: "Restore"
          });
          if (!ok) return;
          try {
            await apiFetch(`/api/servers/${state.selectedServerId}/backups/restore`, {
              method: "POST", body: JSON.stringify({ fileName: b.dataset.file })
            });
            showToast("Backup restored");
          } catch (err) {
            showToast(err.message, "error");
          }
        });
      });
      list.querySelectorAll(".backup-del-btn").forEach((b) => {
        b.addEventListener("click", async () => {
          const ok = await showConfirmDialog({
            title: "Delete Backup",
            message: `Delete backup "${b.dataset.file}"?`,
            confirmText: "Delete",
            destructive: true
          });
          if (!ok) return;
          try {
            await apiFetch(`/api/servers/${state.selectedServerId}/backups/delete`, {
              method: "POST", body: JSON.stringify({ fileName: b.dataset.file })
            });
            showToast("Backup deleted");
            loadBackups();
          } catch (err) {
            showToast(err.message, "error");
          }
        });
      });
    }
  } catch (e) {
    showToast(e.message, "error");
  } finally {
    if (hasPerm("SERVER_BACKUPS_MANAGE")) {
      loadCloudBackups();
    }
  }
}

async function loadCloudBackups() {
  if (!state.selectedServerId || !hasPerm("SERVER_BACKUPS_MANAGE")) return;
  const list = $("cloud-backups-list");
  const statusEl = $("cloud-backups-status");
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/backups/cloud`);
    const items = data.backups || [];
    statusEl.textContent = "Remote encrypted snapshots stored in MineServe Cloud (R2).";
    if (items.length === 0) {
      list.innerHTML = `<div class="player-sub" style="padding:14px;">No cloud snapshots for this server yet.</div>`;
      return;
    }
    list.innerHTML = items.map((b) => `
      <div class="m3-table-row">
        <div>
          <div class="mono"><strong>${escapeHtml(b.fileName)}</strong></div>
          <div class="player-sub mono">${formatSize(b.sizeBytes)} | ${b.createdAtEpochMs ? new Date(b.createdAtEpochMs).toLocaleString() : b.status}</div>
        </div>
        <div class="player-actions">
          <button class="btn btn-secondary btn-sm cloud-restore-btn" data-id="${escapeHtml(b.backupId)}" data-file="${escapeHtml(b.fileName)}">Restore</button>
          <button class="btn btn-danger btn-sm cloud-del-btn" data-id="${escapeHtml(b.backupId)}">Delete</button>
        </div>
      </div>
    `).join("");

    list.querySelectorAll(".cloud-restore-btn").forEach((b) => {
      b.addEventListener("click", async () => {
        const ok = await showConfirmDialog({
          title: "Restore Cloud Snapshot",
          message: `Download and restore cloud snapshot "${b.dataset.file}"? Stop the server first.`,
          confirmText: "Restore"
        });
        if (!ok) return;
        b.disabled = true;
        b.textContent = "Restoring...";
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/backups/cloud/restore`, {
            method: "POST", body: JSON.stringify({ backupId: b.dataset.id, fileName: b.dataset.file })
          });
          showToast("Cloud snapshot restored");
        } catch (err) {
          showToast(err.message, "error");
        } finally {
          b.disabled = false;
          b.textContent = "Restore";
        }
      });
    });

    list.querySelectorAll(".cloud-del-btn").forEach((b) => {
      b.addEventListener("click", async () => {
        const ok = await showConfirmDialog({
          title: "Delete Cloud Snapshot",
          message: "Delete this cloud snapshot from MineServe Cloud?",
          confirmText: "Delete",
          destructive: true
        });
        if (!ok) return;
        try {
          await apiFetch(`/api/servers/${state.selectedServerId}/backups/cloud/delete`, {
            method: "POST", body: JSON.stringify({ backupId: b.dataset.id })
          });
          showToast("Cloud snapshot deleted");
          loadCloudBackups();
        } catch (err) {
          showToast(err.message, "error");
        }
      });
    });
  } catch (err) {
    statusEl.textContent = err.message || "Sign in to MineServe Cloud in the Android app to view remote snapshots.";
    list.innerHTML = `<div class="player-sub">MineServe Cloud snapshots unavailable.</div>`;
  }
}

// Plugins / Mods
function syncPluginImportVisibility() {
  const srv = (state.servers || []).find((s) => s.id === state.selectedServerId);
  const srvType = String(srv?.type || "").toUpperCase();
  const supportsMods = ["FABRIC", "FORGE", "NEOFORGE", "CUSTOM"].includes(srvType);
  const supportsAny = srvType !== "VANILLA" && srvType !== "BEDROCK_BDS";

  $("manual-imports-group")?.classList.toggle("hidden", !supportsAny);
  $("modpack-import-section")?.classList.toggle("hidden", !supportsMods);
  if ($("manual-imports-heading")) {
    $("manual-imports-heading").textContent = supportsMods ? "Manual & Modpack Imports" : "Manual Import";
  }
}

async function loadPlugins() {
  if (!state.selectedServerId) return;
  syncPluginImportVisibility();
  try {
    const data = await apiFetch(`/api/servers/${state.selectedServerId}/plugins`);
    state.installedPlugins = data.items || [];
    renderInstalledPlugins();
  } catch (e) {
    showToast(e.message, "error");
  }
}

function renderInstalledPlugins() {
  syncPluginImportVisibility();
  const list = $("plugins-installed-list");
  if (!list) return;
  const q = (state.pluginsFilter || "").trim().toLowerCase();
  const items = (state.installedPlugins || []).filter((p) => {
    if (!q) return true;
    return `${p.name} ${p.fileName}`.toLowerCase().includes(q);
  });
  if (items.length === 0) {
    list.innerHTML = `<div class="player-sub" style="padding:14px;">${q ? "No matching plugins or mods." : "No plugins or mods installed."}</div>`;
    return;
  }
  list.innerHTML = items.map((p) => `
    <div class="m3-table-row">
      <div style="min-width:0;flex:1;">
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
          <strong>${escapeHtml(p.name)}</strong>
          <span class="m3-chip ${p.enabled ? "m3-chip--primary" : "m3-chip--neutral"}">${p.enabled ? "Enabled" : "Disabled"}</span>
        </div>
        <div class="player-sub mono" style="margin-top:2px;word-break:break-all;">${escapeHtml(p.fileName)} | ${formatSize(p.sizeBytes)}</div>
      </div>
      <div class="player-actions">
        <button class="btn btn-secondary btn-sm plug-toggle-btn" data-file="${escapeHtml(p.fileName)}">${p.enabled ? "Disable" : "Enable"}</button>
        <button class="btn btn-danger btn-sm plug-del-btn" data-file="${escapeHtml(p.fileName)}">Delete</button>
      </div>
    </div>
  `).join("");

  list.querySelectorAll(".plug-toggle-btn").forEach((b) => {
    b.addEventListener("click", async () => {
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/plugins/toggle`, {
          method: "POST", body: JSON.stringify({ fileName: b.dataset.file })
        });
        loadPlugins();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
  });
  list.querySelectorAll(".plug-del-btn").forEach((b) => {
    b.addEventListener("click", async () => {
      const ok = await showConfirmDialog({
        title: "Delete Add-on",
        message: `Delete "${b.dataset.file}" from this server?`,
        confirmText: "Delete",
        destructive: true
      });
      if (!ok) return;
      try {
        await apiFetch(`/api/servers/${state.selectedServerId}/plugins/delete`, {
          method: "POST", body: JSON.stringify({ fileName: b.dataset.file })
        });
        loadPlugins();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
  });
}

const MODRINTH_ALLOWED_TAGS = new Set([
  "H1", "H2", "H3", "H4", "P", "BR", "STRONG", "B", "EM", "I", "U", "S", "DEL",
  "CODE", "PRE", "UL", "OL", "LI", "BLOCKQUOTE", "HR", "A", "IMG", "DETAILS",
  "SUMMARY", "CENTER", "DIV", "SPAN", "TABLE", "THEAD", "TBODY", "TR", "TH", "TD"
]);

function markdownToHtmlFragment(raw) {
  const codeBlocks = [];
  let text = String(raw || "").replace(/\r\n/g, "\n");
  text = text.replace(/```[^\n]*\n([\s\S]*?)```/g, (_, code) => {
    const idx = codeBlocks.length;
    codeBlocks.push(`<pre><code>${escapeHtml(code.trim())}</code></pre>`);
    return `\n\u0000CODE${idx}\u0000\n`;
  });
  text = text
    .replace(/\[!\[([^\]\n]*)\]\((https?:\/\/[^)\s]+)\)\]\((https?:\/\/[^)\s]+)\)/g, '<a href="$3"><img src="$2" alt="$1"></a>')
    .replace(/!\[([^\]\n]*)\]\((https?:\/\/[^)\s]+)\)/g, '<img src="$2" alt="$1">')
    .replace(/\[([^\]\n]+)\]\((https?:\/\/[^)\s]+)\)/g, '<a href="$2">$1</a>')
    .replace(/^####\s+(.+)$/gm, "<h4>$1</h4>")
    .replace(/^###\s+(.+)$/gm, "<h3>$1</h3>")
    .replace(/^##\s+(.+)$/gm, "<h2>$1</h2>")
    .replace(/^#\s+(.+)$/gm, "<h1>$1</h1>")
    .replace(/^(?:-{3,}|\*{3,})$/gm, "<hr>")
    .replace(/^>\s+(.+)$/gm, "<blockquote>$1</blockquote>")
    .replace(/^(?:[-*+]|\d+\.)\s+(.+)$/gm, "<li>$1</li>")
    .replace(/\*\*([^*\n]+)\*\*/g, "<strong>$1</strong>")
    .replace(/\*([^*\n]+)\*/g, "<em>$1</em>")
    .replace(/`([^`\n]+)`/g, "<code>$1</code>");
  return text.replace(/\u0000CODE(\d+)\u0000/g, (_, idx) => codeBlocks[Number(idx)] || "");
}

function sanitizeRichNode(node, doc) {
  if (node.nodeType === Node.TEXT_NODE) {
    return doc.createTextNode(node.textContent || "");
  }
  if (node.nodeType !== Node.ELEMENT_NODE) return null;
  const tag = node.tagName.toUpperCase();
  if (tag === "SCRIPT" || tag === "STYLE") return null;
  if (!MODRINTH_ALLOWED_TAGS.has(tag)) {
    const frag = doc.createDocumentFragment();
    node.childNodes.forEach((child) => {
      const clean = sanitizeRichNode(child, doc);
      if (clean) frag.appendChild(clean);
    });
    return frag;
  }
  const el = doc.createElement(tag.toLowerCase());
  if (tag === "A") {
    const href = (node.getAttribute("href") || "").trim();
    if (/^https?:\/\//i.test(href)) {
      el.setAttribute("href", href);
      el.setAttribute("target", "_blank");
      el.setAttribute("rel", "noopener noreferrer");
    }
  } else if (tag === "IMG") {
    const src = (node.getAttribute("src") || "").trim();
    if (!/^https?:\/\//i.test(src)) return null;
    el.setAttribute("src", src);
    el.setAttribute("alt", node.getAttribute("alt") || "");
    el.setAttribute("loading", "lazy");
  }
  node.childNodes.forEach((child) => {
    const clean = sanitizeRichNode(child, doc);
    if (clean) el.appendChild(clean);
  });
  return el;
}

function renderModrinthRichBody(rawBody, container) {
  container.textContent = "";
  const html = markdownToHtmlFragment(rawBody);
  const parsed = new DOMParser().parseFromString(html, "text/html");
  parsed.body.childNodes.forEach((child) => {
    const clean = sanitizeRichNode(child, document);
    if (clean) container.appendChild(clean);
  });
}

async function openModrinthDetailsModal(result) {
  if (!state.selectedServerId || !result || !result.id) return;
  state.activeModrinthProject = result;

  $("md-proj-title").textContent = result.name || "Project Details";
  const initialMeta = [];
  if (result.author) initialMeta.push(`By ${result.author}`);
  if (result.downloads > 0) initialMeta.push(`${Number(result.downloads).toLocaleString()} downloads`);
  $("md-proj-meta").textContent = initialMeta.join(" | ");

  const iconEl = $("md-proj-icon");
  if (result.iconUrl && /^https:\/\//i.test(result.iconUrl)) {
    iconEl.src = result.iconUrl;
    iconEl.classList.remove("hidden");
  } else {
    iconEl.removeAttribute("src");
    iconEl.classList.add("hidden");
  }

  const installBtn = $("md-install-btn");
  installBtn.disabled = false;
  installBtn.textContent = "Install";

  $("md-loading").classList.remove("hidden");
  $("md-content").classList.add("hidden");
  $("modrinth-details-modal")?.showModal();

  try {
    const details = await apiFetch(
      `/api/servers/${state.selectedServerId}/plugins/details?projectId=${encodeURIComponent(result.id)}`
    );
    if (state.activeModrinthProject?.id !== result.id) return;

    $("md-proj-title").textContent = details.title || result.name || "Project Details";
    const meta = [];
    if (result.author) meta.push(`By ${result.author}`);
    const dl = details.downloads || result.downloads || 0;
    if (dl > 0) meta.push(`${Number(dl).toLocaleString()} downloads`);
    if (details.followers > 0) meta.push(`${Number(details.followers).toLocaleString()} followers`);
    $("md-proj-meta").textContent = meta.join(" | ");

    const chipsEl = $("md-chips");
    const tags = [...(details.loaders || []), ...(details.categories || [])].slice(0, 8);
    chipsEl.innerHTML = tags
      .map((tag) => `<span class="m3-chip m3-chip--neutral">${escapeHtml(tag)}</span>`)
      .join("");

    const versionsEl = $("md-versions");
    const gameVersions = Array.isArray(details.gameVersions) ? details.gameVersions.slice(-8).reverse() : [];
    if (gameVersions.length > 0) {
      versionsEl.textContent = `Versions: ${gameVersions.join(", ")}`;
      versionsEl.classList.remove("hidden");
    } else {
      versionsEl.classList.add("hidden");
    }

    $("md-description").textContent = details.description || result.description || "";

    const bodyEl = $("md-body");
    const rawBody = (details.body || "").trim();
    if (rawBody) {
      renderModrinthRichBody(rawBody, bodyEl);
      bodyEl.classList.remove("hidden");
    } else {
      bodyEl.textContent = "";
      bodyEl.classList.add("hidden");
    }

    const linksEl = $("md-links");
    linksEl.textContent = "";
    const linkSpecs = [
      ["Modrinth", details.projectUrl],
      ["Source", details.sourceUrl],
      ["Wiki", details.wikiUrl],
      ["Issues", details.issuesUrl]
    ];
    linkSpecs.forEach(([label, url]) => {
      if (typeof url === "string" && /^https?:\/\//i.test(url)) {
        const a = document.createElement("a");
        a.className = "btn btn-ghost btn-sm";
        a.href = url;
        a.target = "_blank";
        a.rel = "noopener noreferrer";
        a.textContent = label;
        linksEl.appendChild(a);
      }
    });
  } catch (err) {
    if (state.activeModrinthProject?.id !== result.id) return;
    $("md-chips").textContent = "";
    $("md-versions").classList.add("hidden");
    $("md-description").textContent = result.description || err.message || "Failed to load project details.";
    $("md-body").classList.add("hidden");
    $("md-links").textContent = "";
  } finally {
    if (state.activeModrinthProject?.id === result.id) {
      $("md-loading").classList.add("hidden");
      $("md-content").classList.remove("hidden");
    }
  }
}

// Create Server 2-Step Wizard Modal
