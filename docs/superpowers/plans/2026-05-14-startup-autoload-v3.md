# Startup Auto-load Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** When the app opens and a previous-session file handle exists with an active browser permission, load it silently without showing any modal; when permission has expired show the modal with reconnect as the first and most prominent option.

**Architecture:** Single vanilla HTML/JS file (`Recon v3.html`). Four targeted changes: (1) CSS for the new primary button style, (2) HTML modal restructure, (3) `showStartupModal(opts)` now accepts options for the three variants, (4) new `tryAutoLoad()` function that replaces the direct `showStartupModal()` call in `initApp()`.

**Tech Stack:** Vanilla HTML/CSS/JS, File System Access API (`queryPermission`/`requestPermission`), IndexedDB (via existing `dbGet`/`dbPut` helpers).

---

## File Structure

- **Modify:** `Recon v3.html`
  - CSS block (lines ~228–242): add `.startup-btn-primary` rule after `.startup-btn` rules
  - HTML modal (lines ~274–308): restructure button order, add error-notice div
  - JS `showStartupModal()` (lines ~469–492): accept `opts` parameter, drive three variants
  - JS new `tryAutoLoad()`: insert after `showStartupModal()` / before `closeStartupModal()`
  - JS `initApp()` (line ~6429): replace `showStartupModal()` with `tryAutoLoad()`

No new files. No other files touched.

---

### Task 1: CSS — add `.startup-btn-primary` style

**Files:**
- Modify: `Recon v3.html` lines 237–238 (after the `.startup-btn .desc` rule, before `#startup-v2-notice`)

- [ ] **Step 1: Locate insertion point**

Open `Recon v3.html`. Find line 237:
```css
.startup-btn .desc  { font-size:11px;color:var(--tx3);margin-top:2px; }
```
The next line (238) starts `#startup-v2-notice {`.

- [ ] **Step 2: Insert the new CSS rule**

Between line 237 and 238, insert:
```css
.startup-btn-primary {
  border-color:var(--blue,#3b82f6);
  background:rgba(59,130,246,.07);
}
.startup-btn-primary:hover { background:rgba(59,130,246,.14); }
.startup-btn-primary .label { color:var(--blue,#3b82f6); }
.startup-btn-primary .icon  { color:var(--blue,#3b82f6); }
```

- [ ] **Step 3: Verify visually**

Open `Recon v3.html` in a browser (Python http.server or direct file). The startup modal still opens normally. No visual change yet (the new class is not applied to any element yet).

- [ ] **Step 4: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(startup): add startup-btn-primary CSS"
```

---

### Task 2: HTML — restructure startup modal

**Files:**
- Modify: `Recon v3.html` lines ~274–308 (the `#startup-overlay` div)

Current HTML (lines 274–308):
```html
<div id="startup-overlay" class="hidden">
  <div id="startup-box">
    <h2>Base de datos</h2>

    <button class="startup-btn" id="startup-open-btn" onclick="startupOpenFile()">
      <span class="icon">📂</span>
      <div>
        <div class="label">Abrir base de datos</div>
        <div class="desc">Selecciona recon-db.json desde tu carpeta compartida</div>
      </div>
    </button>

    <button class="startup-btn" id="startup-reconnect-btn" onclick="startupReconnect()" style="display:none">
      <span class="icon">🔄</span>
      <div>
        <div class="label">Reconectar archivo</div>
        <div class="desc" id="startup-reconnect-desc">recon-db.json</div>
      </div>
    </button>

    <button class="startup-btn" onclick="startupNoFile()">
      <span class="icon">🆕</span>
      <div>
        <div class="label">Continuar sin archivo</div>
        <div class="desc">Los datos se guardan solo en este navegador</div>
      </div>
    </button>

    <div id="startup-v2-notice" style="display:none">
      ⚠ Se encontraron datos de una sesión anterior.
      <button class="btn btn-secondary btn-sm" style="margin-top:6px;width:100%"
              onclick="startupExportV2()">Exportar datos como recon-db.json</button>
    </div>
  </div>
</div>
```

- [ ] **Step 1: Replace the entire `#startup-overlay` block**

Replace the block above with:
```html
<div id="startup-overlay" class="hidden">
  <div id="startup-box">
    <h2>Base de datos</h2>

    <!-- Variante C: error de auto-carga (oculto por defecto) -->
    <div id="startup-error-notice" style="display:none;
         background:rgba(251,191,36,.1);border:1px solid var(--amber,#f59e0b);
         border-radius:8px;padding:10px 14px;font-size:12px;color:var(--amber,#d97706);
         margin-bottom:12px"></div>

    <!-- Variante B: reconexión prominente (oculto por defecto, aparece PRIMERO) -->
    <button class="startup-btn startup-btn-primary" id="startup-reconnect-btn"
            onclick="startupReconnect()" style="display:none">
      <span class="icon">🔄</span>
      <div>
        <div class="label">Cargar sesión anterior</div>
        <div class="desc" id="startup-reconnect-desc">recon-db.json</div>
      </div>
    </button>

    <button class="startup-btn" id="startup-open-btn" onclick="startupOpenFile()">
      <span class="icon">📂</span>
      <div>
        <div class="label">Abrir base de datos</div>
        <div class="desc">Selecciona recon-db.json desde tu carpeta compartida</div>
      </div>
    </button>

    <button class="startup-btn" onclick="startupNoFile()">
      <span class="icon">🆕</span>
      <div>
        <div class="label">Continuar sin archivo</div>
        <div class="desc">Los datos se guardan solo en este navegador</div>
      </div>
    </button>

    <div id="startup-v2-notice" style="display:none">
      ⚠ Se encontraron datos de una sesión anterior.
      <button class="btn btn-secondary btn-sm" style="margin-top:6px;width:100%"
              onclick="startupExportV2()">Exportar datos como recon-db.json</button>
    </div>
  </div>
</div>
```

- [ ] **Step 2: Verify structure in browser**

Reload `Recon v3.html`. Modal opens showing only "Abrir base de datos" and "Continuar sin archivo". The reconnect button and error notice are hidden. Layout looks correct.

- [ ] **Step 3: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(startup): restructure modal HTML — reconnect first, add error-notice"
```

---

### Task 3: JS — update `showStartupModal(opts = {})` and add `tryAutoLoad()`

**Files:**
- Modify: `Recon v3.html` lines ~469–492 (`showStartupModal`)
- Insert after line ~492: new `tryAutoLoad()` function

- [ ] **Step 1: Replace `showStartupModal()`**

Find the current function (lines ~469–492):
```javascript
async function showStartupModal() {
  showSection('nueva');

  const overlay = document.getElementById('startup-overlay');
  overlay.classList.remove('hidden');

  if (FSA_AVAILABLE) {
    const handle = await retrieveFSAHandle();
    if (handle) {
      const reconnectBtn  = document.getElementById('startup-reconnect-btn');
      const reconnectDesc = document.getElementById('startup-reconnect-desc');
      reconnectBtn.style.display = 'flex';
      reconnectDesc.textContent  = handle.name + ' · guardado anteriormente';
      reconnectBtn._handle = handle;
    }
  }

  try {
    const sols = await getAllSolicitudes();
    if (sols.length > 0) {
      document.getElementById('startup-v2-notice').style.display = 'block';
    }
  } catch(_) {}
}
```

Replace with:
```javascript
async function showStartupModal(opts = {}) {
  showSection('nueva');
  const overlay = document.getElementById('startup-overlay');
  overlay.classList.remove('hidden');

  // Variante B: handle conocido, mostrar reconexión prominente
  if (opts.hasHandle) {
    const btn  = document.getElementById('startup-reconnect-btn');
    const desc = document.getElementById('startup-reconnect-desc');
    btn.style.display = 'flex';
    desc.textContent  = opts.hasHandle.name + ' · guardado anteriormente';
    btn._handle = opts.hasHandle;
  }

  // Variante C: error de auto-carga
  if (opts.error) {
    const notice = document.getElementById('startup-error-notice');
    notice.style.display = 'block';
    notice.textContent   = '⚠ ' + opts.error;
  }

  // Aviso datos V2 en IndexedDB (sin cambios)
  try {
    const sols = await getAllSolicitudes();
    if (sols.length > 0) {
      document.getElementById('startup-v2-notice').style.display = 'block';
    }
  } catch(_) {}
}
```

- [ ] **Step 2: Insert `tryAutoLoad()` after `showStartupModal()`**

Immediately after the closing `}` of `showStartupModal`, insert:
```javascript
async function tryAutoLoad() {
  if (!FSA_AVAILABLE) { showStartupModal(); return; }
  const handle = await retrieveFSAHandle();
  if (!handle) { showStartupModal(); return; }

  let perm;
  try { perm = await handle.queryPermission({ mode: 'readwrite' }); }
  catch(_) { showStartupModal(); return; }

  if (perm === 'granted') {
    try {
      await loadFromFSAHandle(handle);
      // Carga silenciosa — no mostrar modal
    } catch(e) {
      showStartupModal({ error: 'No se pudo cargar "' + handle.name + '": ' + e.message });
    }
    return;
  }

  // perm === 'prompt' — necesita gesto del usuario
  showStartupModal({ hasHandle: handle });
}
```

- [ ] **Step 3: Verify `startupReconnect()` still works**

Check lines ~514–521. The function reads `btn._handle` from the button element. No changes needed — the handle is still assigned to `btn._handle` in `showStartupModal(opts)` above. Confirm the code looks like:
```javascript
async function startupReconnect() {
  const btn    = document.getElementById('startup-reconnect-btn');
  const handle = btn._handle;
  if (!handle) return;
  const granted = await requestFSAPermission(handle);
  if (!granted) { alert('Se necesita permiso para acceder al archivo.'); return; }
  await loadFromFSAHandle(handle);
}
```
No changes needed.

- [ ] **Step 4: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(startup): add tryAutoLoad(), update showStartupModal(opts)"
```

---

### Task 4: JS — wire `tryAutoLoad()` into `initApp()`

**Files:**
- Modify: `Recon v3.html` line ~6429

- [ ] **Step 1: Find and replace the call in `initApp()`**

Find line ~6429 (last line inside `initApp()`):
```javascript
  showStartupModal();
```

Replace with:
```javascript
  tryAutoLoad();
```

- [ ] **Step 2: Manual test — scenario A (no handle)**

1. Open browser dev tools → Application → IndexedDB → recon-config store
2. Delete any `fsa_handle` entry (if present) so there's no saved handle
3. Reload `Recon v3.html`
4. **Expected:** Modal appears with only "Abrir base de datos" and "Continuar sin archivo". Reconnect button is hidden. No error notice.

- [ ] **Step 3: Manual test — scenario B (handle, same session)**

1. Click "Abrir base de datos", select a valid `recon-db.json` → file loads, modal closes
2. Reload the page (do NOT close the tab — same browser session keeps permission)
3. **Expected:** Modal does NOT appear. Data loads silently. File status indicator shows the filename.

- [ ] **Step 4: Manual test — scenario C (handle, new session / permission prompt)**

1. After step 3, close the browser completely and reopen `Recon v3.html`
2. **Expected:** Modal appears. "Cargar sesión anterior — recon-db.json" button is FIRST and has blue styling. "Abrir base de datos" appears below it. Clicking "Cargar sesión anterior" shows the browser permission prompt and then loads the file.

> Note: Chrome grants persistent permission for the same browser *session* (tab group). Closing and reopening Chrome resets permission to 'prompt'. If you cannot easily close Chrome, you can simulate by clearing site data in DevTools (Application → Storage → Clear site data) and reloading — this will also clear the saved handle, which tests scenario A instead. True scenario C requires a fresh Chrome launch.

- [ ] **Step 5: Manual test — scenario D (file missing)**

1. Save a file handle in the app, then rename or delete the file on disk
2. Reload with the same browser session (permission = 'granted')
3. **Expected:** `loadFromFSAHandle` throws, modal appears with error notice: "⚠ No se pudo cargar 'recon-db.json': ..."

- [ ] **Step 6: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(startup): wire tryAutoLoad into initApp — auto-carga silenciosa"
```

---

## Self-Review

**Spec coverage check:**
- ✅ Req 1 — permission 'granted' → silent load: Task 3 (`tryAutoLoad` perm='granted' branch) + Task 4
- ✅ Req 2 — permission 'prompt' → modal with reconnect first/blue: Task 2 (HTML order) + Task 1 (CSS) + Task 3 (`hasHandle` branch)
- ✅ Req 3 — no handle → current modal: Task 3 (`!handle` branch calls `showStartupModal()` with no opts)
- ✅ Req 4 — load error → modal with error: Task 3 (catch branch with `opts.error`)
- ✅ Req 5 — reconnect button only when handle: hidden by default in HTML, shown only when `opts.hasHandle` is set
- ✅ Firefox / no FSA: Task 3 (`!FSA_AVAILABLE` branch)

**Placeholder scan:** None found.

**Type/name consistency:** `tryAutoLoad` defined in Task 3, called in Task 4. `showStartupModal(opts)` signature updated in Task 3, called with `opts.hasHandle` and `opts.error` — consistent throughout. `btn._handle` assigned in `showStartupModal` Task 3 step 1, read in `startupReconnect` Task 3 step 3 — consistent.
