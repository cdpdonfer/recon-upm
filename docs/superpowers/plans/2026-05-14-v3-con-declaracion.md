# Declaración Responsable en V3 — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Añadir soporte de "declaración responsable" en `Recon v3.html`: checkbox en Nueva Solicitud, upload opcional del documento, extracción via Claude, marcado azul de asignaturas DR, y toggle manual del flag.

**Architecture:** Todo el cambio va en un único archivo (`Recon v3.html`). Se añade un campo booleano `declaracion_responsable` a los objetos asignatura y `tiene_decl_resp` a las solicitudes. La lógica de negocio existente (enrichPrec, autoClassify, estado_asig) no cambia; el flag DR es únicamente visual/informativo.

**Tech Stack:** Vanilla JS, HTML/CSS en archivo único, pdf.js (ya cargado), Claude API Sonnet (ya integrado), IndexedDB helpers existentes (`dbGet`, `updateSolicitud`).

---

## Estructura de archivos

- **Modificar:** `Recon v3.html` (único archivo, ~6743 líneas)
  - No se crea ningún archivo nuevo
  - V4 y `recon-data.js` no se tocan

---

### Task 1: Añadir campo al modelo de datos

**Files:**
- Modify: `Recon v3.html` (líneas ~867–887, ~2461–2465)

**Contexto:** El objeto global `S` gestiona el estado de la solicitud en curso. `addAsignaturaToSolicitud()` construye objetos asignatura vacíos. Ambos necesitan el nuevo campo.

- [ ] **Step 1: Añadir `hasDeclResp` al objeto `S` (línea ~875)**

Busca el bloque `const S = {` (línea ~867). Añade `hasDeclResp` justo después de `clasificacion`:

```javascript
const S = {
  // Solicitud en curso (Nueva Solicitud)
  pdfFile:     null,
  pdfText:     '',
  pdfPages:    [],
  certPages:   [],
  personalData: {},
  asignaturas: [],
  clasificacion: null, // 'automatico'|'comision'|'en_duda'
  hasDeclResp: false,  // ← NUEVO: refleja el checkbox de declaración responsable
  currentSolicitudId: null,

  // Datos de referencia (cargados desde IndexedDB / recon-data.js)
  precedentes: [],
  excelData:   [null, null, null],

  // Estado de carga
  seedLoaded: false,

  // Config
  apiKey: '',
};
```

- [ ] **Step 2: Añadir `declaracion_responsable: false` en `addAsignaturaToSolicitud()` (línea ~2461)**

Busca `async function addAsignaturaToSolicitud(id)`. El objeto literal en `newAsig` queda así:

```javascript
const newAsig = [...(s.asignaturas||[]), {
  codigo_upm:'', nombre_upm:'', creditos_upm:'', tipo:'', curso:'',
  ponente_pie:'', nombre_pila:'', tratamiento:'', nombre_depto:'', email_ponente:'',
  origen:[{},{},{}], _excelMatch:false, _precMatches:[], _precCount:0,
  estado_asig:'pendiente', resolucion:'',
  declaracion_responsable: false   // ← NUEVO
}];
```

- [ ] **Step 3: Verificar en navegador**

Abre `Recon v3.html` en Chrome. Abre DevTools → Console. Escribe `S.hasDeclResp` — debe devolver `false`. No debe haber errores en consola.

- [ ] **Step 4: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(v3): add declaracion_responsable field to data model"
```

---

### Task 2: Tarjeta "Declaración Responsable" en Nueva Solicitud

**Files:**
- Modify: `Recon v3.html` (línea ~1587 — justo después del `<div id="certOk"></div>`)

**Contexto:** La sección "Nueva Solicitud" tiene dos tarjetas: PDF de solicitud y Certificado Académico. La nueva tarjeta va después de ambas, antes de "Datos internos". La zona de upload solo aparece cuando el checkbox está marcado.

- [ ] **Step 1: Insertar la nueva tarjeta HTML**

Busca la línea `<div id="certOk"></div>` (línea ~1586). Inserta el siguiente bloque justo después:

```html
  <div id="certOk"></div>
</div>

<div class="card">
  <div class="card-header">
    <svg viewBox="0 0 24 24" stroke="var(--blue)"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>
    <h2>Declaración Responsable</h2>
    <span class="badge b-blue">Opcional</span>
  </div>
  <label style="display:flex;align-items:center;gap:8px;cursor:pointer;margin-bottom:10px">
    <input type="checkbox" id="declRespChk"
           onchange="S.hasDeclResp=this.checked; document.getElementById('declUploadZone').style.display=this.checked?'block':'none'"
           style="width:15px;height:15px;accent-color:var(--blue)">
    <span style="font-size:13px">Esta solicitud incluye declaración responsable
      <span style="font-size:11px;color:var(--tx3)">(asignaturas pendientes de nota, convocatoria ordinaria)</span>
    </span>
  </label>
  <div id="declUploadZone" style="display:none">
    <div class="dz" id="declDZ" onclick="document.getElementById('declIn').click()"
         ondragover="event.preventDefault();this.classList.add('over')"
         ondragleave="this.classList.remove('over')"
         ondrop="event.preventDefault();this.classList.remove('over');handleDeclRespFile(event.dataTransfer.files[0])">
      <input type="file" id="declIn" accept=".pdf" onchange="handleDeclRespFile(this.files[0])">
      <svg viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/></svg>
      <p>Arrastra el documento de declaración o <strong>selecciónalo</strong></p>
      <p style="font-size:11px;color:var(--tx3)">Sin documento: marca las asignaturas manualmente en la tabla</p>
    </div>
    <div id="declOk"></div>
  </div>
</div>
```

**Importante:** El `</div>` que cierra la tarjeta de Certificado ya existe justo antes. El bloque de arriba cierra primero esa tarjeta con `</div>` y luego abre la nueva. Ajusta si tu editor lo necesita — lo importante es que la nueva `.card` quede como hermana de las otras dos.

- [ ] **Step 2: Verificar en navegador**

Recarga la página. Ve a "Nueva Solicitud". Confirma que:
1. Aparece la tarjeta "Declaración Responsable" con el checkbox
2. La zona de upload está oculta
3. Al marcar el checkbox, aparece la zona de upload
4. Al desmarcar, desaparece
5. `S.hasDeclResp` en consola devuelve `true`/`false` según el estado del checkbox

- [ ] **Step 3: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(v3): add declaracion responsable card to nueva solicitud"
```

---

### Task 3: Función `handleDeclRespFile(file)`

**Files:**
- Modify: `Recon v3.html` — insertar nueva función cerca de `handleCertFile()`

**Contexto:** Busca la función `handleCertFile` (aproximadamente línea 1100–1160 en V3). La nueva función va justo después. Usa la misma lógica de lectura PDF con pdf.js y el mismo patrón de llamada a Claude. Las asignaturas extraídas se **acumulan** en `S.asignaturas` (no reemplazan).

- [ ] **Step 1: Insertar la función `handleDeclRespFile`**

Localiza el final de `handleCertFile` (busca su último `}`). Inserta esta función justo después:

```javascript
async function handleDeclRespFile(file) {
  if (!file) return;
  const apiKey = document.getElementById('apikey-input')?.value?.trim();
  if (!apiKey) return showErr('Introduce tu clave API antes de subir la declaración.');

  const declOk = document.getElementById('declOk');
  declOk.innerHTML = '<span style="color:var(--tx3);font-size:12px">Leyendo declaración…</span>';

  try {
    // Leer PDF con pdf.js (igual que handlePdfFile)
    const arrayBuffer = await file.arrayBuffer();
    const pdf = await pdfjsLib.getDocument({ data: arrayBuffer }).promise;
    const pages = [];
    for (let p = 1; p <= Math.min(pdf.numPages, 4); p++) {
      const page = await pdf.getPage(p);
      const viewport = page.getViewport({ scale: 1.5 });
      const canvas = document.createElement('canvas');
      canvas.width  = viewport.width;
      canvas.height = viewport.height;
      await page.render({ canvasContext: canvas.getContext('2d'), viewport }).promise;
      pages.push(canvas.toDataURL('image/jpeg', 0.85).split(',')[1]);
    }

    // Construir contenido para Claude
    const content = [];
    pages.forEach((b64, i) => {
      content.push({ type: 'text', text: `Página ${i + 1} de la declaración responsable:` });
      content.push({ type: 'image', source: { type: 'base64', media_type: 'image/jpeg', data: b64 } });
    });
    content.push({ type: 'text', text: `
Eres un asistente de reconocimiento de créditos universitarios.
Analiza este documento de declaración responsable de un alumno.
Extrae la lista de asignaturas que el alumno declara que va a superar en la convocatoria ordinaria.
Devuelve SOLO un JSON válido sin markdown con este formato:
{"asignaturas":[{"nombre_orig":"","codigo_orig":"","creditos":""}]}
Si un campo no aparece en el documento, devuélvelo como cadena vacía.
No incluyas explicaciones ni texto fuera del JSON.` });

    declOk.innerHTML = '<span style="color:var(--tx3);font-size:12px">Claude analizando declaración…</span>';

    const raw   = await callClaude(content, apiKey);
    const clean = raw.replace(/```json\n?|```/g, '').trim();
    let parsed;
    try { parsed = JSON.parse(clean); }
    catch { throw new Error('Claude devolvió JSON inválido en la declaración. Intenta de nuevo.'); }

    const extraidas = (parsed.asignaturas || []).filter(r => r.nombre_orig);
    if (!extraidas.length) {
      declOk.innerHTML = '<span style="color:var(--amber);font-size:12px">⚠ No se detectaron asignaturas. Márcalas manualmente.</span>';
      return;
    }

    // Construir objetos asignatura con flag DR
    const nuevasAsigs = extraidas.map(r => ({
      codigo_upm: '', nombre_upm: r.nombre_orig, creditos_upm: r.creditos || '',
      tipo: '', curso: '', ponente_pie: '', nombre_pila: '',
      tratamiento: '', nombre_depto: '', email_ponente: '',
      origen: [
        { codigo_orig: r.codigo_orig || '', nombre_orig: r.nombre_orig,
          nota: '', creditos: r.creditos || '', anio: '' },
        {}, {}
      ],
      _excelMatch: false, _precMatches: [], _precCount: 0,
      estado_asig: 'pendiente', resolucion: '',
      declaracion_responsable: true
    }));

    // Acumular (no reemplazar) en S.asignaturas
    S.asignaturas = [...S.asignaturas, ...nuevasAsigs];

    declOk.innerHTML = `<span style="color:var(--green);font-size:12px">✓ ${extraidas.length} asignatura(s) de declaración responsable añadidas</span>`;

  } catch (err) {
    declOk.innerHTML = `<span style="color:var(--red);font-size:12px">Error: ${err.message}</span>`;
  }
}
```

- [ ] **Step 2: Verificar la firma de `callClaude`**

Busca la función `callClaude` en V3 para confirmar su firma. Si acepta `(content, apiKey)` o `(messages)` — ajusta la llamada si es necesario. En V3 la llamada típica es `callClaude(buildPrompt())` donde `buildPrompt()` devuelve el array de contenido. Si `callClaude` toma solo el array (la apiKey la lee de `S.apiKey`), cambia la llamada a:

```javascript
S.apiKey = apiKey;  // asegurarse que S.apiKey está actualizado antes de llamar
const raw = await callClaude(content);
```

Revisa la definición de `callClaude` (~línea 1060-1100) y adapta según lo que ves.

- [ ] **Step 3: Verificar en navegador**

1. Introduce la API key
2. Sube un PDF de solicitud principal
3. Marca el checkbox de declaración responsable
4. Sube un documento de declaración (puede ser cualquier PDF con nombres de asignaturas)
5. Confirma que `declOk` muestra "X asignatura(s) añadidas" en verde
6. En consola: `S.asignaturas.filter(a => a.declaracion_responsable)` → debe devolver las asignaturas extraídas con `declaracion_responsable: true`

- [ ] **Step 4: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(v3): add handleDeclRespFile for declaracion responsable PDF"
```

---

### Task 4: Persistir `tiene_decl_resp` y resetear formulario

**Files:**
- Modify: `Recon v3.html` (líneas ~1793–1800 en `startProcessing()`, ~1717–1722 en `resetNueva()`)

**Contexto:** Al guardar la solicitud procesada, hay que incluir el flag `tiene_decl_resp`. Al limpiar el formulario (después de procesar o al navegar), hay que resetear el checkbox y el estado.

- [ ] **Step 1: Añadir `tiene_decl_resp` en la llamada a `saveSolicitud()` (línea ~1793)**

Busca el bloque `const result = await saveSolicitud({` en `startProcessing()`. Añade el campo:

```javascript
const result = await saveSolicitud({
  personalData:  S.personalData,
  asignaturas:   S.asignaturas,
  clasificacion: S.clasificacion,
  estado:        S.clasificacion,
  dni:           S.personalData.pasaporte_nie_dni?.trim() || '',
  pdfText:       S.pdfText.substring(0, 5000),
  tiene_decl_resp: S.hasDeclResp,   // ← NUEVO
});
```

- [ ] **Step 2: Resetear el checkbox en `resetNueva()` (línea ~1717)**

```javascript
function resetNueva() {
  S.pdfFile = null; S.pdfText = ''; S.pdfPages = []; S.certPages = [];
  S.personalData = {}; S.asignaturas = []; S.clasificacion = null;
  S.currentSolicitudId = null;
  S.hasDeclResp = false;                                              // ← NUEVO
  const chk = document.getElementById('declRespChk');
  if (chk) { chk.checked = false; }                                  // ← NUEVO
  const zone = document.getElementById('declUploadZone');
  if (zone) { zone.style.display = 'none'; }                         // ← NUEVO
  const declOk = document.getElementById('declOk');
  if (declOk) { declOk.innerHTML = ''; }                             // ← NUEVO
  const sec = document.getElementById('sec-nueva');
  sec._rendered = false;
  renderNueva();
}
```

- [ ] **Step 3: Verificar en navegador**

1. Procesa una solicitud completa con el checkbox marcado
2. Ve a "Solicitudes" → abre la solicitud creada
3. En consola: `await dbGet('solicitudes', <id>)` → el objeto debe tener `tiene_decl_resp: true`
4. Vuelve a "Nueva Solicitud" → el checkbox debe estar desmarcado y la zona de upload oculta

- [ ] **Step 4: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(v3): persist tiene_decl_resp and reset form on clear"
```

---

### Task 5: Visualización DR en `renderAsigRows()`

**Files:**
- Modify: `Recon v3.html` (función `renderAsigRows`, líneas ~2106–2173)

**Contexto:** Esta función genera el HTML de cada fila de asignatura. Hay que: (1) sobreescribir el `bg` para filas DR, (2) añadir el badge en la columna nombre, (3) mostrar "Sin nota" para DR sin nota, (4) añadir botón 🔵 toggle en acciones.

- [ ] **Step 1: Sobreescribir `bg` para filas DR**

Dentro de `renderAsigRows`, en el `.map(a => {` (línea ~2121), justo después de:

```javascript
const est  = a.estado_asig || 'pendiente';
const bg   = rowBg[est] || '';
```

Añade:

```javascript
const est  = a.estado_asig || 'pendiente';
const isDR = !!a.declaracion_responsable;                          // ← NUEVO
const bg   = isDR ? 'rgba(56,189,248,.10)' : (rowBg[est] || ''); // ← NUEVO (DR sobreescribe rowBg)
```

- [ ] **Step 2: Añadir badge DR en la columna nombre (línea ~2153)**

Busca el fragmento de la celda de nombre:

```javascript
<td style="min-width:180px">
  <span style="font-size:12px">${a.nombre_upm||'—'}</span>
```

Sustitúyelo por:

```javascript
<td style="min-width:180px">
  <span style="font-size:12px">${a.nombre_upm||'—'}</span>${isDR ? ' <span class="badge b-blue" style="font-size:9px;vertical-align:middle">⚠ Dec. Resp.</span>' : ''}
```

- [ ] **Step 3: Marcar border-left en la fila TR (línea ~2150)**

El `<tr>` que abre la fila es:

```javascript
return `<tr style="background:${bg}" id="asig-row-${id}-${i}">
```

Cámbialo por:

```javascript
return `<tr style="background:${bg};${isDR ? 'border-left:3px solid #38bdf8' : ''}" id="asig-row-${id}-${i}">
```

- [ ] **Step 4: Añadir botón toggle 🔵 en la columna de acciones**

Busca la celda de acciones (línea ~2170). Actualmente es:

```javascript
<td style="text-align:center;white-space:nowrap"><button onclick="editAsignaturaInline(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px" title="Editar esta asignatura">✏️</button><button onclick="deleteAsignaturaFromSolicitud(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px" title="Borrar esta asignatura">❌</button></td>
```

Reemplázala por:

```javascript
<td style="text-align:center;white-space:nowrap">
  <button onclick="editAsignaturaInline(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px" title="Editar esta asignatura">✏️</button>
  <button onclick="deleteAsignaturaFromSolicitud(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px" title="Borrar esta asignatura">❌</button>
  <button onclick="toggleDeclResp(${id},${i})" style="background:none;border:none;cursor:pointer;font-size:14px;padding:4px;${isDR ? 'color:#38bdf8;font-weight:700' : 'opacity:0.4'}" title="${isDR ? 'Quitar declaración responsable' : 'Marcar como declaración responsable'}">🔵</button>
</td>
```

- [ ] **Step 5: Mostrar "Sin nota" en origen de filas DR sin nota**

Dentro del `.map((o,oi) =>` que genera `origDetalles` (línea ~2129), el campo nota se genera así:

```javascript
const nota = o.nota ? `<span style="font-weight:600;color:${parseFloat(o.nota)>=5?'var(--green)':'var(--red)'}">${o.nota}</span>` : '—';
```

Cámbialo por:

```javascript
const nota = o.nota
  ? `<span style="font-weight:600;color:${parseFloat(o.nota)>=5?'var(--green)':'var(--red)'}">${o.nota}</span>`
  : (isDR ? `<span style="color:var(--tx3);font-style:italic;font-size:10px">Sin nota</span>` : '—');
```

- [ ] **Step 6: Verificar en navegador**

1. Procesa una solicitud con declaración responsable subida (o edita una existente y marca manualmente con 🔵)
2. Confirma que las filas DR muestran fondo azul claro y borde izquierdo azul
3. Confirma que aparece el badge "⚠ Dec. Resp."
4. Confirma que el botón 🔵 aparece en todas las filas (con opacidad baja en las no-DR, azul en las DR)
5. Confirma que la fila de origen de una DR sin nota muestra "Sin nota" en gris cursiva

- [ ] **Step 7: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(v3): visual DR rows in renderAsigRows (blue bg, badge, toggle button)"
```

---

### Task 6: Función `toggleDeclResp(solId, asigIdx)`

**Files:**
- Modify: `Recon v3.html` — insertar después de `deleteAsignaturaFromSolicitud` (~línea 2415)

**Contexto:** Permite al coordinador marcar/desmarcar cualquier asignatura como declaración responsable desde la tabla de una solicitud ya guardada.

- [ ] **Step 1: Insertar la función**

Busca `async function addAsignaturaToSolicitud` (~línea 2458). Inserta justo antes:

```javascript
async function toggleDeclResp(solId, asigIdx) {
  const s = await dbGet('solicitudes', solId);
  if (!s || !s.asignaturas?.[asigIdx]) return;
  const newAsig = s.asignaturas.map((a, i) =>
    i !== asigIdx ? a : { ...a, declaracion_responsable: !a.declaracion_responsable }
  );
  await updateSolicitud(solId, { asignaturas: newAsig });
  openSolicitudDetail(solId);
}
```

- [ ] **Step 2: Verificar en navegador**

1. Abre el detalle de cualquier solicitud
2. Haz clic en el botón 🔵 de una fila normal → debe volverse azul (DR activada)
3. Haz clic de nuevo → debe volver a normal (DR desactivada)
4. Recarga la página → el estado debe haberse persistido (viene de IndexedDB)

- [ ] **Step 3: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(v3): add toggleDeclResp function for manual DR marking"
```

---

### Task 7: Badge "Dec. Resp." en lista de solicitudes

**Files:**
- Modify: `Recon v3.html` (función `renderSolicitudes`, líneas ~1963–1985)

**Contexto:** La tabla de solicitudes muestra nombre, DNI, universidad, nº asignaturas, clasificación, convocatoria y fecha. Si la solicitud tiene `tiene_decl_resp === true`, añadir un badge azul pequeño junto al nombre del alumno.

- [ ] **Step 1: Añadir badge en la celda de nombre**

Busca el fragmento que genera la celda nombre en el bucle `filtered.forEach(s => {`:

```javascript
<td><strong>${name}</strong></td>
```

Sustitúyelo por:

```javascript
<td>
  <strong>${name}</strong>
  ${s.tiene_decl_resp ? ' <span class="badge b-blue" style="font-size:9px">Dec. Resp.</span>' : ''}
</td>
```

- [ ] **Step 2: Verificar en navegador**

1. Ve a la sección "Solicitudes"
2. Las solicitudes procesadas con el checkbox marcado deben mostrar el badge azul "Dec. Resp." junto al nombre
3. Las solicitudes antiguas (sin el campo) no deben mostrar el badge (el operador ternario maneja el `undefined`)

- [ ] **Step 3: Commit**

```bash
git add "Recon v3.html"
git commit -m "feat(v3): show Dec. Resp. badge in solicitudes list"
```

---

## Self-Review

### Spec coverage

| Requisito | Tarea |
|-----------|-------|
| 1. Checkbox en Nueva Solicitud | Task 2 |
| 2. Upload opcional al marcar | Task 2 |
| 3. Claude extrae DR → asigs con flag | Task 3 |
| 4. Marcado manual sin documento | Task 6 |
| 5. Filas DR en azul + badge | Task 5 |
| 6. Editar nota inline (ya existe ✏️) | ✓ heredado de V3 |
| 7. Toggle flag DR manual | Tasks 5 + 6 |
| 8. Borrar si suspende (ya existe ❌) | ✓ heredado de V3 |
| 9. Sin automatismos | ✓ no se tocan enrichPrec/autoClassify |
| `tiene_decl_resp` persistido | Task 4 |
| Badge en lista de solicitudes | Task 7 |
| Compatibilidad datos existentes | ✓ `|| false` / ternario en todas partes |

Todos los requisitos cubiertos.
