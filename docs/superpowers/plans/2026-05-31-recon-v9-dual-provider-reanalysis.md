# Recon v9 — Dual Provider AI + Re-análisis Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Añadir soporte Gemini como proveedor AI alternativo a Claude, selector Auto/Claude/Gemini persistente, y botones de re-análisis global y por asignatura en el detalle de solicitud.

**Architecture:** Todo el código vive en un único archivo `Recon_v9.html` (~11.400 líneas, vanilla JS). Se añaden las funciones `callGemini()`, `callProvider()` y `reanalyzeSolicitud()` / `reanalyzeSingleAsig()`. Los cambios son aditivos — nada existente se elimina ni rompe.

**Tech Stack:** HTML + CSS + JS vanilla, IndexedDB, Claude API, Gemini API (`generativelanguage.googleapis.com`), pdf.js, sin bundler.

---

## Archivo de trabajo

```
C:\Users\djfer\Downloads\reconv9_extracted\Recon_v9.html   ← archivo principal
```

Antes de empezar, copiar al directorio del proyecto:
```powershell
Copy-Item "C:\Users\djfer\Downloads\reconv9_extracted\Recon_v9.html" `
          "C:\Users\djfer\Desktop\Recon Fer\Recon v9\Recon_v9.html" -Force
```

Servir para probar:
```powershell
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
python -m http.server 8080
# Abrir http://localhost:8080/Recon_v9.html
```

---

## Referencias de línea (verificar con grep antes de editar)

```
callClaude()       → línea ~1794
isTextLegible()    → línea ~1816
buildPrompt()      → línea ~1823 (termina ~1863)
const S = {        → línea ~1185
S.apiKey: ''       → línea ~1219
handlePdfFile()    → línea ~2976
renderNueva()      → línea ~2812
API card HTML      → línea ~2937-2948 (input#apikey-input)
procbtn area       → línea ~2952-2966
startProcessing()  → línea ~3166
saveSolicitud call → línea ~3214-3222 (dentro de startProcessing)
renderAsigRows()   → línea ~3780
actions <td>       → línea ~3887 (botones ✏️❌🔵 por fila)
toolbar detalle    → línea ~4070-4081 (sobre la tabla de asignaturas)
init S.apiKey load → línea ~10937
```

---

## Task 1: Setup — copiar archivo y añadir campos al estado global S

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (línea ~1219 y ~10937)

- [ ] **Paso 1: Copiar Recon_v9.html al directorio del proyecto**

```powershell
New-Item -ItemType Directory -Force "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
Copy-Item "C:\Users\djfer\Downloads\reconv9_extracted\Recon_v9.html" `
          "C:\Users\djfer\Desktop\Recon Fer\Recon v9\Recon_v9.html" -Force
```

Verificar:
```powershell
Test-Path "C:\Users\djfer\Desktop\Recon Fer\Recon v9\Recon_v9.html"
# Expected: True
```

- [ ] **Paso 2: Añadir campos al objeto S (línea ~1219)**

Buscar:
```js
  // Config
  apiKey: '',
```

Reemplazar con:
```js
  // Config
  apiKey:       '',
  geminiApiKey: '',    // v10: clave API Gemini
  aiProvider:   'auto', // v10: 'auto' | 'claude' | 'gemini'
```

- [ ] **Paso 3: Cargar config en init (línea ~10937)**

Buscar:
```js
  S.apiKey = (await getConfig('apikey')) || '';
```

Reemplazar con:
```js
  S.apiKey       = (await getConfig('apikey'))       || '';
  S.geminiApiKey = (await getConfig('gemini_apikey')) || '';
  S.aiProvider   = (await getConfig('ai_provider'))   || 'auto';
```

- [ ] **Paso 4: Verificar en navegador**

```powershell
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
python -m http.server 8080
```

Abrir http://localhost:8080/Recon_v9.html, login con `ETSIi`.  
Abrir consola del navegador y ejecutar:
```js
console.log(S.aiProvider, S.geminiApiKey)
// Expected: "auto" ""
```
Sin errores en consola.

- [ ] **Paso 5: Commit**

```powershell
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): setup dual-provider — campos S.aiProvider y S.geminiApiKey"
```

---

## Task 2: `callGemini()` — función de llamada a la API Gemini

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (línea ~1814, después de `callClaude()`)

- [ ] **Paso 1: Insertar `callGemini()` después de `callClaude()`**

Buscar el bloque que termina `callClaude()`:
```js
  const d = await r.json();
  return d.content.find(b => b.type === 'text')?.text || '';
}

function isTextLegible(text) {
```

Insertar entre el cierre de `callClaude()` y `isTextLegible()`:
```js
  const d = await r.json();
  return d.content.find(b => b.type === 'text')?.text || '';
}

async function callGemini(content, {model='gemini-3.5-flash'} = {}) {
  const apiKey = S.geminiApiKey;
  if (!apiKey) throw new Error('No hay clave API de Gemini. Configúrala en Ajustes → API Gemini.');
  const parts = content.map(c => {
    if (c.type === 'text')  return { text: c.text };
    if (c.type === 'image') return { inline_data: { mime_type: c.source.media_type || 'image/jpeg', data: c.source.data } };
    return null;
  }).filter(Boolean);
  const r = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${apiKey}`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ contents: [{ parts }] }),
    }
  );
  if (!r.ok) {
    const e = await r.json().catch(() => ({}));
    throw new Error(`Gemini API ${r.status}: ${e.error?.message || r.statusText}`);
  }
  const d = await r.json();
  return d.candidates?.[0]?.content?.parts?.[0]?.text || '';
}

function isTextLegible(text) {
```

- [ ] **Paso 2: Verificar sintaxis en navegador**

Recargar http://localhost:8080/Recon_v9.html — sin errores de sintaxis en consola.

Probar que la función existe:
```js
typeof callGemini
// Expected: "function"
```

- [ ] **Paso 3: Commit**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): añadir callGemini() con soporte multimodal"
```

---

## Task 3: `callProvider()` — wrapper de selección automática de proveedor

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (línea ~1816, después de `callGemini()`)

- [ ] **Paso 1: Insertar `callProvider()` después de `callGemini()`**

Buscar:
```js
function isTextLegible(text) {
  if (!text || text.trim().length < 100) return false;
```

Insertar justo antes:
```js
async function callProvider(content) {
  const scanned = !isTextLegible(S.pdfText);
  if (S.aiProvider === 'claude') {
    return callClaude(content, { model: scanned ? 'claude-sonnet-4-5' : 'claude-haiku-4-5-20251001' });
  }
  // 'gemini' o 'auto'
  return callGemini(content, { model: scanned ? 'gemini-3.5-flash' : 'gemini-3.1-flash-lite' });
}

function isTextLegible(text) {
  if (!text || text.trim().length < 100) return false;
```

- [ ] **Paso 2: Verificar lógica de routing en consola**

Con la app cargada, ejecutar en consola:
```js
// Simular PDF escaneado con Claude
S.aiProvider = 'claude'; S.pdfText = '';
// Verificar que elegiría sonnet
const scanned = !isTextLegible(S.pdfText);
console.log('Claude escaneado ->', scanned ? 'claude-sonnet-4-5' : 'claude-haiku');
// Expected: "Claude escaneado -> claude-sonnet-4-5"

// Simular PDF digital con Auto
S.aiProvider = 'auto'; S.pdfText = 'NOMBRE APELLIDO DNI 12345678A INGENIERIA 550123456 ALGEBRA';
const scanned2 = !isTextLegible(S.pdfText);
console.log('Auto digital ->', scanned2 ? 'gemini-3.5-flash' : 'gemini-3.1-flash-lite');
// Expected: "Auto digital -> gemini-3.1-flash-lite"

// Restaurar
S.aiProvider = 'auto'; S.pdfText = '';
```

- [ ] **Paso 3: Commit**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): añadir callProvider() con selección automática de modelo"
```

---

## Task 4: Guardar `pdfPages` en IndexedDB con escala reducida

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (líneas ~2992-2999 y ~3214-3222)

- [ ] **Paso 1: Reducir escala y calidad en `handlePdfFile()` (línea ~2992)**

Buscar:
```js
    S.pdfPages = [];
    for (let i = 1; i <= Math.min(pdf.numPages, 8); i++) {
      const page     = await pdf.getPage(i);
      const viewport = page.getViewport({scale: 1.5});
      const canvas   = document.createElement('canvas');
      canvas.width   = viewport.width;
      canvas.height  = viewport.height;
      await page.render({canvasContext: canvas.getContext('2d'), viewport}).promise;
      S.pdfPages.push(canvas.toDataURL('image/jpeg', 0.85).split(',')[1]);
    }
```

Reemplazar con:
```js
    S.pdfPages = [];
    for (let i = 1; i <= Math.min(pdf.numPages, 6); i++) {
      const page     = await pdf.getPage(i);
      const viewport = page.getViewport({scale: 1.2});
      const canvas   = document.createElement('canvas');
      canvas.width   = viewport.width;
      canvas.height  = viewport.height;
      await page.render({canvasContext: canvas.getContext('2d'), viewport}).promise;
      S.pdfPages.push(canvas.toDataURL('image/jpeg', 0.75).split(',')[1]);
    }
```

- [ ] **Paso 2: Actualizar label de estado del PDF para mostrar proveedor**

Buscar (dentro de `handlePdfFile()`):
```js
        ${file.name} — ${pdf.numPages} páginas · texto ${isTextLegible(S.pdfText) ? 'legible (modo económico)' : 'no extraíble (modo visión)'}
```

Reemplazar con:
```js
        ${file.name} — ${pdf.numPages} páginas · ${(() => {
          const legible = isTextLegible(S.pdfText);
          if (S.aiProvider === 'claude') return legible ? 'texto legible (Claude Haiku)' : 'escaneado (Claude Sonnet)';
          return legible ? 'texto legible (Gemini Flash-Lite)' : 'escaneado (Gemini 3.5 Flash)';
        })()}
```

- [ ] **Paso 3: Incluir `pdfPages` al guardar en `startProcessing()` (línea ~3214)**

Buscar:
```js
    const result = await saveSolicitud({
      personalData:  S.personalData,
      asignaturas:   S.asignaturas,
      clasificacion: S.clasificacion,
      estado:        S.clasificacion,
      dni:           S.personalData.pasaporte_nie_dni?.trim() || '',
      pdfText:       S.pdfText.substring(0, 5000),
      tiene_decl_resp: S.hasDeclResp,
    });
```

Reemplazar con:
```js
    const result = await saveSolicitud({
      personalData:  S.personalData,
      asignaturas:   S.asignaturas,
      clasificacion: S.clasificacion,
      estado:        S.clasificacion,
      dni:           S.personalData.pasaporte_nie_dni?.trim() || '',
      pdfText:       S.pdfText.substring(0, 5000),
      pdfPages:      S.pdfPages.slice(0, 6),
      tiene_decl_resp: S.hasDeclResp,
    });
```

- [ ] **Paso 4: Verificar que `pdfPages` se guarda**

Procesar una solicitud de prueba. En consola tras guardar:
```js
const sols = await dbGetAll('solicitudes');
const last = sols[sols.length - 1];
console.log('pdfPages count:', last.pdfPages?.length);
// Expected: número entre 1 y 6
console.log('primera página size (chars):', last.pdfPages?.[0]?.length);
// Expected: número > 1000 (es base64 JPEG)
```

- [ ] **Paso 5: Commit**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): guardar pdfPages en IndexedDB para re-análisis posterior"
```

---

## Task 5: UI — clave Gemini + selector de proveedor en pantalla nueva solicitud

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (línea ~2937-2973)

- [ ] **Paso 1: Añadir card de API Gemini después del card de API Anthropic**

Buscar:
```js
    <p style="font-size:11px;color:var(--tx3);margin-top:6px">La clave se guarda localmente en IndexedDB.</p>
  </div>

  <div id="errbox" class="err-box"></div>
```

Reemplazar con:
```js
    <p style="font-size:11px;color:var(--tx3);margin-top:6px">La clave se guarda localmente en IndexedDB.</p>
  </div>

  <div class="card">
    <div class="card-header">
      <svg viewBox="0 0 24 24" stroke="var(--blue)"><circle cx="12" cy="12" r="10"/><path d="M12 8v4l3 3"/></svg>
      <h2>API Gemini</h2>
    </div>
    <div style="display:flex;gap:8px;align-items:center">
      <input type="password" id="geminikey-input" class="form-input"
             placeholder="AIzaSy…"
             style="flex:1;font-family:'JetBrains Mono',monospace;font-size:11px"
             onchange="S.geminiApiKey=this.value;setConfig('gemini_apikey',this.value)">
      <button class="btn btn-secondary btn-sm" onclick="toggleGeminiKeyVis()">👁</button>
    </div>
    <p style="font-size:11px;color:var(--tx3);margin-top:6px">La clave se guarda localmente en IndexedDB.</p>
  </div>

  <div id="errbox" class="err-box"></div>
```

- [ ] **Paso 2: Añadir selector de proveedor antes del botón "Procesar con IA"**

Buscar:
```js
  <div style="display:flex;gap:9px;flex-wrap:wrap;margin-top:4px">
    <button class="btn btn-primary" id="procbtn" onclick="startProcessing()">
```

Reemplazar con:
```js
  <div style="display:flex;align-items:center;gap:8px;margin-bottom:8px">
    <span style="font-size:12px;color:var(--tx2);font-weight:500">Proveedor IA:</span>
    <select id="ai-provider-select" class="form-input"
      style="font-size:11px;padding:3px 8px;width:auto;cursor:pointer"
      onchange="S.aiProvider=this.value;setConfig('ai_provider',this.value)">
      <option value="auto">Auto (Gemini)</option>
      <option value="claude">Claude</option>
      <option value="gemini">Gemini</option>
    </select>
  </div>
  <div style="display:flex;gap:9px;flex-wrap:wrap;margin-top:4px">
    <button class="btn btn-primary" id="procbtn" onclick="startProcessing()">
```

- [ ] **Paso 3: Cargar valores guardados al renderizar la sección**

Buscar el bloque de carga al final de `renderNueva()`:
```js
  getConfig('apikey').then(k => {
    const el = document.getElementById('apikey-input');
    if (el && k) el.value = k;
  });
  if (S.seedLoaded) updateSeedUI();
```

Reemplazar con:
```js
  getConfig('apikey').then(k => {
    const el = document.getElementById('apikey-input');
    if (el && k) el.value = k;
  });
  getConfig('gemini_apikey').then(k => {
    const el = document.getElementById('geminikey-input');
    if (el && k) el.value = k;
  });
  getConfig('ai_provider').then(p => {
    const sel = document.getElementById('ai-provider-select');
    if (sel) sel.value = p || 'auto';
  });
  if (S.seedLoaded) updateSeedUI();
```

- [ ] **Paso 4: Añadir función `toggleGeminiKeyVis()`**

Buscar la función `toggleApiVis()` en el archivo. Justo después de ella, añadir:

```js
function toggleGeminiKeyVis() {
  const inp = document.getElementById('geminikey-input');
  if (inp) inp.type = inp.type === 'password' ? 'text' : 'password';
}
```

- [ ] **Paso 5: Verificar en navegador**

Recargar → ir a "Nueva Solicitud" → comprobar:
- Card "API Gemini" visible con input y botón 👁
- Selector "Proveedor IA: Auto / Claude / Gemini" visible encima del botón Procesar
- Cambiar selector → en consola `S.aiProvider` debe cambiar
- Introducir key de prueba → en consola `S.geminiApiKey` debe tener el valor
- Recargar → los valores deben persistir (cargados desde IndexedDB)

- [ ] **Paso 6: Commit**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): UI — key Gemini + selector proveedor IA en nueva solicitud"
```

---

## Task 6: Actualizar `startProcessing()` para usar `callProvider()`

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (línea ~3181-3182)

- [ ] **Paso 1: Cambiar label de progreso y llamada en `startProcessing()`**

Buscar:
```js
    setPS('Claude analizando la solicitud…', 'Extrayendo datos personales y asignaturas');
    const raw   = await callClaude(buildPrompt());
```

Reemplazar con:
```js
    const _provName = S.aiProvider === 'claude' ? 'Claude' : 'Gemini';
    setPS(`${_provName} analizando la solicitud…`, 'Extrayendo datos personales y asignaturas');
    const raw   = await callProvider(buildPrompt());
```

- [ ] **Paso 2: Verificar que el flujo completo sigue funcionando con Claude**

Con `S.aiProvider = 'claude'` y una API key de Claude válida, procesar una solicitud de prueba.  
El resultado debe ser idéntico al comportamiento anterior.

- [ ] **Paso 3: Verificar que funciona con Gemini**

Configurar key de Gemini en la UI. Cambiar selector a "Gemini". Procesar una solicitud.  
Debe extraer datos y guardar la solicitud sin errores.

- [ ] **Paso 4: Commit**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): startProcessing usa callProvider — soporte Claude y Gemini"
```

---

## Task 7: `reanalyzeSolicitud()` — re-análisis completo desde detalle

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (función nueva tras `startProcessing()` + botón en detalle ~línea 4077)

- [ ] **Paso 1: Añadir `reanalyzeSolicitud()` después de `startProcessing()`**

Localizar el final de `startProcessing()` (busca `document.getElementById('procbtn').disabled = false;` en el bloque finally). Insertar la nueva función justo después del cierre de `startProcessing()`:

```js
async function reanalyzeSolicitud(id) {
  const s = await dbGet('solicitudes', id);
  if (!s) return;
  if (!s.pdfPages?.length) {
    alert('PDF no disponible para esta solicitud (fue procesada con una versión anterior).');
    return;
  }

  const btn = document.getElementById(`reanalyze-all-btn-${id}`);
  if (btn) { btn.disabled = true; btn.textContent = '↺ Re-analizando…'; }

  // Restaurar contexto del PDF en S
  S.pdfPages = s.pdfPages;
  S.pdfText  = s.pdfText || '';

  try {
    const provName = S.aiProvider === 'claude' ? 'Claude' : 'Gemini';
    const scanned  = !isTextLegible(S.pdfText);
    const modelUsed = S.aiProvider === 'claude'
      ? (scanned ? 'claude-sonnet-4-5'     : 'claude-haiku-4-5-20251001')
      : (scanned ? 'gemini-3.5-flash'       : 'gemini-3.1-flash-lite');

    const raw   = await callProvider(buildPrompt());
    const clean = raw.replace(/```json\n?|```/g, '').trim();
    let parsed;
    try { parsed = JSON.parse(clean); }
    catch { throw new Error(`${provName} devolvió JSON inválido. Intenta de nuevo.`); }

    // Índice de asignaturas existentes para conservar overrides/estados
    const existingIdx = {};
    (s.asignaturas || []).forEach(a => {
      const key = a.codigo_upm || norm(a.nombre_upm || '');
      if (key) existingIdx[key] = a;
    });

    // Enriquecer nuevas asignaturas
    let enriched = enrichExcel(parsed.asignaturas || []);
    enriched     = enrichPrec(enriched);

    // Fusión: conservar overrides y estado forzado de asignaturas previas
    const merged = enriched.map(a => {
      const key      = a.codigo_upm || norm(a.nombre_upm || '');
      const existing = existingIdx[key] || {};
      return {
        ...a,
        _learnedPrec:       existing._learnedPrec       ?? null,
        estado_prec_forzado: existing.estado_prec_forzado ?? null,
        _extractedBy:       modelUsed,
      };
    });

    // Conservar asignaturas de declaración responsable
    const drAsigs    = (s.asignaturas || []).filter(a => a.declaracion_responsable);
    const finalAsigs = [...merged, ...drAsigs];

    await updateSolicitud(id, {
      personalData:  parsed.datos_personales || s.personalData || {},
      asignaturas:   finalAsigs,
      clasificacion: autoClassify(finalAsigs),
    });

    openSolicitudDetail(id);
  } catch(e) {
    alert('Error en re-análisis: ' + e.message);
  } finally {
    S.pdfPages = []; S.pdfText = '';
    if (btn) { btn.disabled = !s.pdfPages?.length; btn.textContent = '↺ Re-analizar todo'; }
  }
}
```

- [ ] **Paso 2: Añadir botón "Re-analizar todo" en la toolbar del detalle (línea ~4077)**

Buscar (dentro del HTML de `openSolicitudDetail`, justo antes de los tabs Destino/Origen):
```js
      <div style="display:flex;gap:4px;margin-bottom:8px">
        <button id="tab-dest-${id}" class="btn btn-primary btn-sm" onclick="showAsigTab(${id},'destino')">📋 Destino (UPM)</button>
        <button id="tab-orig-${id}" class="btn btn-secondary btn-sm" onclick="showAsigTab(${id},'origen')">🎓 Origen (alumno)</button>
      </div>
```

Reemplazar con:
```js
      <div style="display:flex;gap:4px;margin-bottom:8px;align-items:center">
        <button id="tab-dest-${id}" class="btn btn-primary btn-sm" onclick="showAsigTab(${id},'destino')">📋 Destino (UPM)</button>
        <button id="tab-orig-${id}" class="btn btn-secondary btn-sm" onclick="showAsigTab(${id},'origen')">🎓 Origen (alumno)</button>
        <button id="reanalyze-all-btn-${id}"
          class="btn btn-secondary btn-sm"
          onclick="reanalyzeSolicitud(${id})"
          style="margin-left:auto${!s.pdfPages?.length ? ';opacity:0.4;cursor:not-allowed' : ''}"
          ${!s.pdfPages?.length ? 'disabled title="PDF no disponible (solicitud antigua)"' : 'title="Re-extraer todos los datos del PDF con el proveedor IA actual"'}>
          ↺ Re-analizar todo
        </button>
      </div>
```

- [ ] **Paso 3: Verificar en navegador**

Abrir el detalle de una solicitud reciente (con `pdfPages`):
- El botón "↺ Re-analizar todo" debe ser visible y activo
- Hacer clic → debe mostrar texto "↺ Re-analizando…" mientras procesa
- Al terminar → el detalle se recarga con los datos actualizados
- Si hay más asignaturas en el PDF, deben aparecer ahora

Abrir el detalle de una solicitud antigua (sin `pdfPages`):
- El botón debe aparecer deshabilitado con tooltip "PDF no disponible"

- [ ] **Paso 4: Commit**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): reanalyzeSolicitud — re-análisis global desde detalle"
```

---

## Task 8: `reanalyzeSingleAsig()` — re-análisis por asignatura + botón por fila

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (función nueva + editar `renderAsigRows()` ~línea 3887)

- [ ] **Paso 1: Añadir `reanalyzeSingleAsig()` después de `reanalyzeSolicitud()`**

```js
async function reanalyzeSingleAsig(id, asigIdx) {
  const s = await dbGet('solicitudes', id);
  if (!s || !s.pdfPages?.length) {
    alert('PDF no disponible para esta solicitud.');
    return;
  }

  const asig = (s.asignaturas || [])[asigIdx];
  if (!asig) return;

  S.pdfPages = s.pdfPages;
  S.pdfText  = s.pdfText || '';

  const scanned   = !isTextLegible(S.pdfText);
  const modelUsed = S.aiProvider === 'claude'
    ? (scanned ? 'claude-sonnet-4-5'  : 'claude-haiku-4-5-20251001')
    : (scanned ? 'gemini-3.5-flash'    : 'gemini-3.1-flash-lite');

  // Construir prompt enfocado en esta asignatura
  const content = [];
  S.pdfPages.slice(0, 6).forEach((b64, i) => {
    content.push({ type: 'text',  text: `=== Página ${i+1} ===` });
    content.push({ type: 'image', source: { type: 'base64', media_type: 'image/jpeg', data: b64 } });
  });
  if (isTextLegible(S.pdfText)) {
    content.push({ type: 'text', text: `\nTEXTO EXTRAÍDO:\n${S.pdfText.substring(0, 3000)}` });
  }
  content.push({ type: 'text', text: `
Del documento adjunto, extrae ÚNICAMENTE los datos de origen de la asignatura cuyo nombre UPM es "${asig.nombre_upm || ''}" (código UPM: "${asig.codigo_upm || ''}").
Devuelve SOLO JSON válido sin markdown:
{"origen":[{"codigo_orig":"","nombre_orig":"","tipo_orig":"","nota":"","creditos":"","anio":""},{"codigo_orig":"","nombre_orig":"","tipo_orig":"","nota":"","creditos":"","anio":""},{"codigo_orig":"","nombre_orig":"","tipo_orig":"","nota":"","creditos":"","anio":""}]}
origen siempre exactamente 3 elementos. Rellena con cadenas vacías si faltan. Nota en formato numérico (ej: "7.5"). anio en formato "AAAA-AA" (ej: "2023-24"), nunca el número de curso.` });

  try {
    const raw   = await callProvider(content);
    const clean = raw.replace(/```json\n?|```/g, '').trim();
    const parsed = JSON.parse(clean);

    const updatedAsigs   = [...(s.asignaturas || [])];
    updatedAsigs[asigIdx] = { ...asig, origen: parsed.origen || asig.origen, _extractedBy: modelUsed };

    // Re-enriquecer solo esta asignatura
    const [reEnriched]   = enrichPrec([updatedAsigs[asigIdx]]);
    updatedAsigs[asigIdx] = reEnriched;

    await updateSolicitud(id, {
      asignaturas:   updatedAsigs,
      clasificacion: autoClassify(updatedAsigs),
    });
    openSolicitudDetail(id);
  } catch(e) {
    alert('Error re-analizando asignatura: ' + e.message);
  } finally {
    S.pdfPages = []; S.pdfText = '';
  }
}
```

- [ ] **Paso 2: Añadir botón ↺ en la columna de acciones de `renderAsigRows()` (línea ~3887)**

Buscar la celda de acciones en `renderAsigRows()`:
```js
        <td style="text-align:center;white-space:nowrap"><button onclick="editAsignaturaInline(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px" title="Editar esta asignatura">✏️</button><button onclick="deleteAsignaturaFromSolicitud(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px" title="Borrar esta asignatura">❌</button><button onclick="toggleDeclResp(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px;${isDR ? 'color:#38bdf8;font-weight:700' : 'opacity:0.4'}" title="${isDR ? 'Quitar declaración responsable' : 'Marcar como declaración responsable'}">🔵</button></td>
```

Reemplazar con:
```js
        <td style="text-align:center;white-space:nowrap"><button onclick="editAsignaturaInline(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px" title="Editar esta asignatura">✏️</button><button onclick="deleteAsignaturaFromSolicitud(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px" title="Borrar esta asignatura">❌</button><button onclick="toggleDeclResp(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px;${isDR ? 'color:#38bdf8;font-weight:700' : 'opacity:0.4'}" title="${isDR ? 'Quitar declaración responsable' : 'Marcar como declaración responsable'}">🔵</button><button onclick="reanalyzeSingleAsig(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px;${s.pdfPages?.length ? '' : 'opacity:0.3;cursor:not-allowed'}" title="${s.pdfPages?.length ? 'Re-analizar esta asignatura con IA' : 'PDF no disponible'}" ${s.pdfPages?.length ? '' : 'disabled'}>↺</button></td>
```

- [ ] **Paso 3: Verificar en navegador**

Abrir detalle de una solicitud con `pdfPages`:
- El botón ↺ debe aparecer en cada fila de asignatura
- Hacer clic en ↺ de una asignatura con datos incompletos (nota vacía, tipo vacío)
- El detalle debe recargarse con los datos actualizados de esa asignatura
- Las demás asignaturas no deben cambiar

- [ ] **Paso 4: Commit**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): reanalyzeSingleAsig — re-análisis por asignatura + botón por fila"
```

---

## Task 9: Badge `_extractedBy` en vista de detalle

**Archivos:**
- Modify: `Recon v9/Recon_v9.html` (dentro de `renderAsigRows()`, ~línea 3869)

- [ ] **Paso 1: Añadir badge `_extractedBy` en la celda de nombre UPM**

Dentro de `renderAsigRows()`, buscar el fragmento que renderiza el nombre UPM en la rama no-DR:
```js
               `<span style="font-size:12px">${a.nombre_upm||'—'}</span>
               ${isMerge?`<span class="badge b-amber"
```

Reemplazar con:
```js
               `<span style="font-size:12px">${a.nombre_upm||'—'}</span>
               ${a._extractedBy ? `<span style="font-size:9px;background:var(--surface2);color:var(--tx3);padding:1px 4px;border-radius:3px;margin-left:3px;font-family:monospace;vertical-align:middle" title="Extraído por: ${a._extractedBy}">${a._extractedBy.includes('gemini') ? 'G' : 'C'}</span>` : ''}
               ${isMerge?`<span class="badge b-amber"
```

- [ ] **Paso 2: Verificar en navegador**

Tras procesar una solicitud nueva con Gemini → abrir detalle → las asignaturas deben mostrar badge `G` en verde grisáceo.  
Tras re-analizar con Claude → las asignaturas re-analizadas deben mostrar badge `C`.

- [ ] **Paso 3: Commit**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): badge _extractedBy (G/C) en detalle de asignatura"
```

---

## Task 10: Validación final — retrocompatibilidad y smoke tests

**Archivos:**
- No se modifica código — solo verificación.

- [ ] **Paso 1: Test de retrocompatibilidad — solicitudes antiguas**

Importar un backup de v8 (o crear una solicitud sin `pdfPages` manualmente en consola):
```js
// Simular solicitud antigua sin pdfPages
const id = await dbAdd('solicitudes', {
  dni: 'TEST-RETRO',
  asignaturas: [{codigo_upm:'550123456', nombre_upm:'ÁLGEBRA', estado_asig:'automatico', origen:[]}],
  clasificacion: 'automatico',
  pdfText: 'texto de prueba',
  // SIN pdfPages
});
console.log('ID solicitud antigua:', id);
```

Abrir el detalle → verificar:
- Botón "↺ Re-analizar todo" aparece deshabilitado con tooltip correcto
- Botones ↺ por fila aparecen deshabilitados
- Todo lo demás funciona igual que antes (editar, exportar, etc.)

Limpiar:
```js
await dbDelete('solicitudes', id);
```

- [ ] **Paso 2: Test flujo completo con Auto (Gemini)**

1. Configurar key de Gemini en el campo "API Gemini"
2. Selector en "Auto"
3. Cargar un PDF escaneado → etiqueta debe decir "escaneado (Gemini 3.5 Flash)"
4. Procesar → debe llamar a Gemini 3.5 Flash
5. Verificar que los datos extraídos son correctos
6. Abrir detalle → hacer clic "↺ Re-analizar todo" → resultado se actualiza
7. Hacer clic ↺ en una asignatura → solo esa asignatura se actualiza

- [ ] **Paso 3: Test flujo completo con Claude (sin cambios)**

1. Selector en "Claude"  
2. Cargar un PDF digital → etiqueta debe decir "texto legible (Claude Haiku)"
3. Procesar → debe funcionar exactamente como en v9 anterior
4. Exportar a Access/Excel → verificar que no hay regresiones

- [ ] **Paso 4: Verificar backup/restore**

Exportar backup → importar en una sesión nueva → verificar que `pdfPages` se conserva y los botones de re-análisis siguen activos.

- [ ] **Paso 5: Commit final**

```powershell
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v9): dual provider AI + re-análisis completo — v9.1 listo"
```

---

## Resumen de funciones añadidas

| Función | Descripción |
|---|---|
| `callGemini(content, {model})` | Llama a Gemini API con formato content[] |
| `callProvider(content)` | Wrapper: elige Claude o Gemini según `S.aiProvider` + PDF type |
| `reanalyzeSolicitud(id)` | Re-extrae todos los datos del PDF guardado, fusión inteligente |
| `reanalyzeSingleAsig(id, idx)` | Re-extrae solo los datos de origen de una asignatura |
| `toggleGeminiKeyVis()` | Toggle visibilidad del input de clave Gemini |

## Campos añadidos a `S`

| Campo | Tipo | Descripción |
|---|---|---|
| `S.geminiApiKey` | string | Clave API Gemini |
| `S.aiProvider` | 'auto'\|'claude'\|'gemini' | Proveedor activo |

## Campos añadidos a `solicitudes` (IndexedDB)

| Campo | Tipo | Descripción |
|---|---|---|
| `pdfPages` | string[] | Páginas del PDF como base64 JPEG (máx 6) |

## Campos añadidos a asignaturas

| Campo | Tipo | Descripción |
|---|---|---|
| `_extractedBy` | string | Modelo que extrajo el dato (badge G/C) |
