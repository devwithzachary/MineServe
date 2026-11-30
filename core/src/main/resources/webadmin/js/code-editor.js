"use strict";

const codeEditorState = {
  ext: "",
  matches: [],
  activeMatch: 0
};

function getCodeLanguageLabel(ext) {
  switch (String(ext || "").toLowerCase()) {
    case "yml":
    case "yaml":
      return "YAML";
    case "json":
    case "mcmeta":
      return "JSON";
    case "properties":
    case "cfg":
    case "conf":
    case "ini":
      return "PROPERTIES";
    case "toml":
      return "TOML";
    default:
      return "TEXT";
  }
}

function findCodeMatches(text, query) {
  if (!query || !text) return [];
  const lowerText = text.toLowerCase();
  const lowerQuery = query.toLowerCase();
  const out = [];
  let idx = lowerText.indexOf(lowerQuery);
  while (idx >= 0) {
    out.push([idx, idx + query.length]);
    idx = lowerText.indexOf(lowerQuery, idx + query.length);
  }
  return out;
}

function wrapSyntaxToken(cls, raw) {
  return `<span class="${cls}">${escapeHtml(raw)}</span>`;
}

function highlightCodeValue(valRaw) {
  const lower = valRaw.toLowerCase();
  if (lower === "true" || lower === "false" || /^-?\d+(\.\d+)?$/.test(valRaw)) {
    return wrapSyntaxToken("syn-num", valRaw);
  }
  return wrapSyntaxToken("syn-str", valRaw);
}

function highlightYamlLine(line) {
  const trimmed = line.trimStart();
  if (trimmed.startsWith("#")) {
    return wrapSyntaxToken("syn-com", line);
  }
  const hashIdx = line.indexOf("#");
  const active = hashIdx >= 0 ? line.slice(0, hashIdx) : line;
  const commentPart = hashIdx >= 0 ? wrapSyntaxToken("syn-com", line.slice(hashIdx)) : "";
  const colonIdx = active.indexOf(":");
  if (colonIdx >= 0) {
    const leadMatch = active.slice(0, colonIdx).match(/^(\s*(?:-\s*)?)(.*)$/);
    const prefix = leadMatch ? escapeHtml(leadMatch[1]) : "";
    const keyPart = leadMatch && leadMatch[2] ? wrapSyntaxToken("syn-key", leadMatch[2]) : "";
    const rest = active.slice(colonIdx + 1);
    const valMatch = rest.match(/^(\s*)(.*?)(\s*)$/);
    let valPart = escapeHtml(rest);
    if (valMatch && valMatch[2]) {
      valPart = `${escapeHtml(valMatch[1])}${highlightCodeValue(valMatch[2])}${escapeHtml(valMatch[3])}`;
    }
    return `${prefix}${keyPart}${wrapSyntaxToken("syn-del", ":")}${valPart}${commentPart}`;
  }
  if (trimmed.startsWith("-")) {
    const bulletIdx = active.indexOf("-");
    return `${escapeHtml(active.slice(0, bulletIdx))}${wrapSyntaxToken("syn-del", "-")}${escapeHtml(active.slice(bulletIdx + 1))}${commentPart}`;
  }
  return `${escapeHtml(active)}${commentPart}`;
}

function highlightKeyEqualsLine(line, allowColon) {
  const eqIdx = allowColon
    ? line.search(/[=:]/)
    : line.indexOf("=");
  if (eqIdx < 0) return escapeHtml(line);
  const keyRaw = line.slice(0, eqIdx);
  const sep = line[eqIdx];
  const rest = line.slice(eqIdx + 1);
  const valMatch = rest.match(/^(\s*)(.*?)(\s*)$/);
  const valPart = valMatch && valMatch[2]
    ? `${escapeHtml(valMatch[1])}${highlightCodeValue(valMatch[2])}${escapeHtml(valMatch[3])}`
    : escapeHtml(rest);
  return `${wrapSyntaxToken("syn-key", keyRaw)}${wrapSyntaxToken("syn-del", sep)}${valPart}`;
}

function highlightJsonText(text) {
  const tokenRe = /"([^"\\]|\\.)*"|\b(?:true|false|null)\b|-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?|[{}\[\],:]/g;
  let out = "";
  let last = 0;
  let match;
  while ((match = tokenRe.exec(text)) !== null) {
    out += escapeHtml(text.slice(last, match.index));
    const tok = match[0];
    if (tok.startsWith("\"")) {
      const after = text.slice(match.index + tok.length);
      if (/^\s*:/.test(after)) {
        out += wrapSyntaxToken("syn-key", tok);
      } else {
        out += wrapSyntaxToken("syn-str", tok);
      }
    } else if (/^[{}\[\],:]$/.test(tok)) {
      out += wrapSyntaxToken("syn-del", tok);
    } else {
      out += wrapSyntaxToken("syn-num", tok);
    }
    last = match.index + tok.length;
  }
  out += escapeHtml(text.slice(last));
  return out;
}

function renderSyntaxHtml(text, ext) {
  const lowerExt = String(ext || "").toLowerCase();
  if (lowerExt === "json" || lowerExt === "mcmeta") {
    return highlightJsonText(text);
  }
  const lines = text.split("\n");
  if (lowerExt === "yml" || lowerExt === "yaml") {
    return lines.map(highlightYamlLine).join("\n");
  }
  if (lowerExt === "properties" || lowerExt === "cfg" || lowerExt === "conf" || lowerExt === "ini") {
    return lines.map((line) => {
      const trimmed = line.trimStart();
      if (trimmed.startsWith("#") || trimmed.startsWith("!")) {
        return wrapSyntaxToken("syn-com", line);
      }
      return highlightKeyEqualsLine(line, true);
    }).join("\n");
  }
  if (lowerExt === "toml") {
    return lines.map((line) => {
      const trimmed = line.trimStart();
      if (trimmed.startsWith("#")) return wrapSyntaxToken("syn-com", line);
      if (trimmed.startsWith("[") && trimmed.trimEnd().endsWith("]")) {
        return wrapSyntaxToken("syn-hdr", line);
      }
      return highlightKeyEqualsLine(line, false);
    }).join("\n");
  }
  return escapeHtml(text);
}

function renderWithSearchOverlay(text, ext, matches, activeIdx) {
  if (!matches || matches.length === 0) {
    return renderSyntaxHtml(text, ext);
  }
  let out = "";
  let cursor = 0;
  matches.forEach(([start, end], idx) => {
    if (start > cursor) {
      out += renderSyntaxHtml(text.slice(cursor, start), ext);
    }
    const cls = idx === activeIdx ? "syn-match syn-match--active" : "syn-match";
    out += `<mark class="${cls}">${escapeHtml(text.slice(start, end))}</mark>`;
    cursor = end;
  });
  if (cursor < text.length) {
    out += renderSyntaxHtml(text.slice(cursor), ext);
  }
  return out;
}

function syncCodeEditorDisplay() {
  const ta = $("editor-textarea");
  const pre = $("editor-highlight");
  const gutter = $("editor-gutter");
  if (!ta || !pre || !gutter) return;

  const text = ta.value || "";
  const query = $("editor-find-input")?.value || "";
  codeEditorState.matches = findCodeMatches(text, query);
  if (codeEditorState.matches.length === 0) {
    codeEditorState.activeMatch = 0;
  } else if (codeEditorState.activeMatch >= codeEditorState.matches.length) {
    codeEditorState.activeMatch = 0;
  }

  const countEl = $("editor-find-count");
  if (countEl) {
    const total = codeEditorState.matches.length;
    countEl.textContent = total === 0 ? "0/0" : `${codeEditorState.activeMatch + 1}/${total}`;
  }

  const lineCount = text.split("\n").length;
  const nums = [];
  for (let i = 1; i <= lineCount; i++) nums.push(String(i));
  gutter.textContent = nums.join("\n");

  const html = renderWithSearchOverlay(
    text,
    codeEditorState.ext,
    codeEditorState.matches,
    codeEditorState.activeMatch
  );
  pre.innerHTML = text.endsWith("\n") ? `${html}\n` : html;
}

function syncCodeEditorScroll() {
  const ta = $("editor-textarea");
  const pre = $("editor-highlight");
  const gutter = $("editor-gutter");
  if (!ta || !pre || !gutter) return;
  pre.scrollTop = ta.scrollTop;
  pre.scrollLeft = ta.scrollLeft;
  gutter.scrollTop = ta.scrollTop;
}

function setCodeEditorFile(relPath, content) {
  const ext = String(relPath || "").includes(".") ? relPath.split(".").pop() : "";
  codeEditorState.ext = ext;
  codeEditorState.matches = [];
  codeEditorState.activeMatch = 0;
  const badge = $("editor-lang-badge");
  if (badge) badge.textContent = getCodeLanguageLabel(ext);
  const ta = $("editor-textarea");
  if (ta) {
    ta.value = content || "";
    ta.scrollTop = 0;
    ta.scrollLeft = 0;
  }
  syncCodeEditorDisplay();
  syncCodeEditorScroll();
}

function toggleCodeEditorFind(forceOpen) {
  const bar = $("editor-find-bar");
  if (!bar) return;
  const shouldOpen = typeof forceOpen === "boolean" ? forceOpen : bar.classList.contains("hidden");
  bar.classList.toggle("hidden", !shouldOpen);
  if (shouldOpen) {
    $("editor-find-input")?.focus();
  }
  syncCodeEditorDisplay();
}

function stepCodeEditorMatch(delta) {
  const matches = codeEditorState.matches;
  const ta = $("editor-textarea");
  if (!ta || matches.length === 0) return;
  codeEditorState.activeMatch = (codeEditorState.activeMatch + delta + matches.length) % matches.length;
  const [start, end] = matches[codeEditorState.activeMatch];
  ta.focus();
  ta.setSelectionRange(start, end);
  const line = ta.value.slice(0, start).split("\n").length - 1;
  ta.scrollTop = Math.max(0, line * 18 - ta.clientHeight / 3);
  syncCodeEditorDisplay();
  syncCodeEditorScroll();
}

function replaceCurrentCodeMatch() {
  const ta = $("editor-textarea");
  const matches = codeEditorState.matches;
  if (!ta || matches.length === 0) return;
  const [start, end] = matches[codeEditorState.activeMatch];
  const rep = $("editor-replace-input")?.value || "";
  ta.value = ta.value.slice(0, start) + rep + ta.value.slice(end);
  syncCodeEditorDisplay();
  ta.focus();
  ta.setSelectionRange(start, start + rep.length);
}

function replaceAllCodeMatches() {
  const ta = $("editor-textarea");
  const query = $("editor-find-input")?.value || "";
  if (!ta || !query) return;
  const matches = findCodeMatches(ta.value, query);
  if (matches.length === 0) return;
  const rep = $("editor-replace-input")?.value || "";
  let out = "";
  let cursor = 0;
  matches.forEach(([start, end]) => {
    out += ta.value.slice(cursor, start) + rep;
    cursor = end;
  });
  out += ta.value.slice(cursor);
  ta.value = out;
  syncCodeEditorDisplay();
  showToast(`Replaced ${matches.length} occurrence(s)`);
}

function bindCodeEditorEvents() {
  const ta = $("editor-textarea");
  if (!ta) return;

  ta.addEventListener("input", syncCodeEditorDisplay);
  ta.addEventListener("scroll", syncCodeEditorScroll);
  ta.addEventListener("keydown", (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "f") {
      e.preventDefault();
      toggleCodeEditorFind(true);
    } else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "s") {
      e.preventDefault();
      $("editor-save-btn")?.click();
    } else if (e.key === "Escape" && !$("editor-find-bar")?.classList.contains("hidden")) {
      toggleCodeEditorFind(false);
    } else if (e.key === "Tab") {
      e.preventDefault();
      const s = ta.selectionStart;
      const end = ta.selectionEnd;
      ta.value = `${ta.value.slice(0, s)}  ${ta.value.slice(end)}`;
      ta.setSelectionRange(s + 2, s + 2);
      syncCodeEditorDisplay();
    }
  });

  $("editor-find-toggle-btn")?.addEventListener("click", () => toggleCodeEditorFind());
  $("editor-find-close-btn")?.addEventListener("click", () => toggleCodeEditorFind(false));
  $("editor-find-input")?.addEventListener("input", () => {
    codeEditorState.activeMatch = 0;
    syncCodeEditorDisplay();
  });
  $("editor-find-input")?.addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      stepCodeEditorMatch(e.shiftKey ? -1 : 1);
    } else if (e.key === "Escape") {
      toggleCodeEditorFind(false);
    }
  });
  $("editor-find-prev-btn")?.addEventListener("click", () => stepCodeEditorMatch(-1));
  $("editor-find-next-btn")?.addEventListener("click", () => stepCodeEditorMatch(1));
  $("editor-replace-btn")?.addEventListener("click", replaceCurrentCodeMatch);
  $("editor-replace-all-btn")?.addEventListener("click", replaceAllCodeMatches);
}
