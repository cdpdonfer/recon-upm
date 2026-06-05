# Recon v9 — Estilo personalizable de documentos Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Añadir cinco campos de estilo (fuente, tamaño, alineación, firmante línea 1 y 2) configurables desde Administración que afectan a todos los documentos .docx generados por Recon.

**Architecture:** Un nuevo objeto `S.docStyle` cargado en init desde IndexedDB config alimenta a `_docxHelpers(style)` (único punto de producción de `TextRun`/`Paragraph`). Todos los generadores de documentos reciben `S.docStyle`. La UI de Administración añade una tarjeta nueva con 5 controles que persisten en config y actualizan `S.docStyle` en memoria.

**Tech Stack:** Vanilla JS, docx.js 8.5.0, IndexedDB (`getConfig`/`setConfig`). Archivo único: `Recon v8/Recon v8.html` (~11 400 líneas). Para v9 aplicar sobre `Recon_v9.html`.

---

## Mapa de cambios

| Línea (v8) | Qué cambia |
|---|---|
| Antes de 7578 | Insertar `DEFAULT_DOC_STYLE` + `loadDocStyle()` |
| 7578 | Firma `_docxHelpers()` → `_docxHelpers(style = {})` |
| 7589–7604 | `r()` usa `fontFamily`/`bodySize`; `p()` usa `alignDefault` |
| 7152 | `_docxHelpers()` → `_docxHelpers(S.docStyle)` |
| 7681 | idem |
| 8081 | idem |
| 8362 | idem |
| 8940 | idem |
| ~8985–8986 | Firmante hardcodeado → `S.docStyle.cartaFirmanteTitulo1/2` |
| 9942–9954 | Añadir 5 claves al `Promise.all` de `renderAdmin()` |
| 9966–fin card | Añadir tarjeta HTML "Estilo de documentos" en el template literal |
| Zona save handlers (~10490) | Añadir `saveDocStyle()` |
| 10647 | Añadir `await loadDocStyle()` tras cargar `S.apiKey` |

---

## Task 1: `DEFAULT_DOC_STYLE` + `loadDocStyle()`

**Archivos:** Modificar `Recon v8/Recon v8.html`

- [ ] **Paso 1: Insertar antes de `function _docxHelpers()` (línea 7578)**

  Busca la línea exacta `function _docxHelpers() {` e inserta el siguiente bloque **justo antes**:

  ```js
  // ── ESTILO DE DOCUMENTOS ─────────────────────────────────────────────────
  const DEFAULT_DOC_STYLE = {
    fontFamily:           'Calibri',
    bodySize:             24,
    alignment:            'left',
    cartaFirmanteTitulo1: 'EL JEFE DE SECCIÓN',
    cartaFirmanteTitulo2: 'DE GESTIÓN ADMINISTRATIVA,',
  };

  async function loadDocStyle() {
    const [fontFamily, bodySize, alignment, t1, t2] = await Promise.all([
      getConfig('doc_font_family'),
      getConfig('doc_body_size'),
      getConfig('doc_alignment'),
      getConfig('carta_firmante_titulo_1'),
      getConfig('carta_firmante_titulo_2'),
    ]);
    S.docStyle = {
      fontFamily:           fontFamily || DEFAULT_DOC_STYLE.fontFamily,
      bodySize:             bodySize   || DEFAULT_DOC_STYLE.bodySize,
      alignment:            alignment  || DEFAULT_DOC_STYLE.alignment,
      cartaFirmanteTitulo1: t1        || DEFAULT_DOC_STYLE.cartaFirmanteTitulo1,
      cartaFirmanteTitulo2: t2        || DEFAULT_DOC_STYLE.cartaFirmanteTitulo2,
    };
  }
  ```

- [ ] **Paso 2: Verificar que el archivo sigue abriendo sin errores JS**

  Abre `http://localhost:8000/Recon%20v8/Recon%20v8.html` (con `python -m http.server` en la raíz del repo). No deben aparecer errores en la consola del navegador.

- [ ] **Paso 3: Commit**

  ```bash
  git add "Recon v8/Recon v8.html"
  git commit -m "feat(v9-doc-style): DEFAULT_DOC_STYLE + loadDocStyle()"
  ```

---

## Task 2: Llamar `loadDocStyle()` en init

**Archivos:** Modificar `Recon v8/Recon v8.html`

- [ ] **Paso 1: Localizar la línea de init que carga `S.apiKey`**

  Busca: `S.apiKey = (await getConfig('apikey')) || '';`
  Está en torno a la línea 10647, dentro de la función `async function init()` (o similar).

- [ ] **Paso 2: Añadir `loadDocStyle()` justo después**

  ```js
  // Antes:
  S.apiKey = (await getConfig('apikey')) || '';
  await loadSeedIfNeeded();

  // Después:
  S.apiKey = (await getConfig('apikey')) || '';
  await loadDocStyle();
  await loadSeedIfNeeded();
  ```

- [ ] **Paso 3: Verificar en navegador**

  Abre la app y en la consola ejecuta:
  ```js
  console.log(S.docStyle)
  ```
  Debe mostrar:
  ```js
  { fontFamily: 'Calibri', bodySize: 24, alignment: 'left',
    cartaFirmanteTitulo1: 'EL JEFE DE SECCIÓN',
    cartaFirmanteTitulo2: 'DE GESTIÓN ADMINISTRATIVA,' }
  ```

- [ ] **Paso 4: Commit**

  ```bash
  git add "Recon v8/Recon v8.html"
  git commit -m "feat(v9-doc-style): llamar loadDocStyle() en init"
  ```

---

## Task 3: Parametrizar `_docxHelpers(style = {})`

**Archivos:** Modificar `Recon v8/Recon v8.html`

- [ ] **Paso 1: Cambiar firma y añadir extracción de estilo**

  Busca `function _docxHelpers() {` y reemplaza esa línea más las dos que siguen (declaración de `bLine`, `bAll`, etc. no cambian — solo añadir las tres constantes nuevas al inicio del cuerpo):

  ```js
  // Antes:
  function _docxHelpers() {
    const { Paragraph, TextRun, Table, TableRow, TableCell,
            AlignmentType, WidthType, ImageRun } = docx;

  // Después:
  function _docxHelpers(style = {}) {
    const fontFamily   = style.fontFamily || 'Calibri';
    const bodySize     = style.bodySize   || 24;
    const alignDefault = style.alignment  || 'left';
    const { Paragraph, TextRun, Table, TableRow, TableCell,
            AlignmentType, WidthType, ImageRun } = docx;
  ```

- [ ] **Paso 2: Actualizar el helper `r()`**

  Busca dentro de `_docxHelpers`:
  ```js
  const r = (txt, opts = {}) => new TextRun({
    text: String(txt || ''),
    font: 'Calibri',
    size: opts.sz || 24,
  ```

  Reemplaza con:
  ```js
  const r = (txt, opts = {}) => new TextRun({
    text: String(txt || ''),
    font: fontFamily,
    size: opts.sz || bodySize,
  ```

- [ ] **Paso 3: Actualizar el helper `p()`**

  Busca dentro de `_docxHelpers`:
  ```js
  const p = (runs, opts = {}) => new Paragraph({
    alignment: opts.center ? AlignmentType.CENTER
             : opts.right  ? AlignmentType.RIGHT
             : AlignmentType.LEFT,
  ```

  Reemplaza con:
  ```js
  const p = (runs, opts = {}) => new Paragraph({
    alignment: opts.center ? AlignmentType.CENTER
             : opts.right  ? AlignmentType.RIGHT
             : alignDefault === 'justified' ? AlignmentType.JUSTIFIED
             : alignDefault === 'centered'  ? AlignmentType.CENTER
             : AlignmentType.LEFT,
  ```

- [ ] **Paso 4: Verificar que la app carga sin errores**

  Recarga la app. Sin errores en consola. Genera una carta a profesor (cualquier solicitud → cartas → genera) — debe verse igual que antes.

- [ ] **Paso 5: Commit**

  ```bash
  git add "Recon v8/Recon v8.html"
  git commit -m "feat(v9-doc-style): _docxHelpers acepta style param"
  ```

---

## Task 4: Pasar `S.docStyle` a los cinco generadores

**Archivos:** Modificar `Recon v8/Recon v8.html`

Hay cinco call sites de `_docxHelpers()`. Todos se cambian de la misma forma: añadir `S.docStyle` como argumento.

- [ ] **Paso 1: `exportarWordSolicitud` (~línea 7152)**

  ```js
  // Antes:
  const { r, p, blank, logoPara, hCell, dCell, bAll } = _docxHelpers();
  // Después:
  const { r, p, blank, logoPara, hCell, dCell, bAll } = _docxHelpers(S.docStyle);
  ```

- [ ] **Paso 2: `generateActa` (~línea 7681)**

  ```js
  // Antes:
  const { r, p, blank, logoPara, bAllNone } = _docxHelpers();
  // Después:
  const { r, p, blank, logoPara, bAllNone } = _docxHelpers(S.docStyle);
  ```

- [ ] **Paso 3: `generateRelacion` (~línea 8081)**

  ```js
  // Antes:
  const { r, p, blank, logoPara, bAllNone } = _docxHelpers();
  // Después:
  const { r, p, blank, logoPara, bAllNone } = _docxHelpers(S.docStyle);
  ```

- [ ] **Paso 4: `generateInformeDetalladoAlumno` (~línea 8362)**

  ```js
  // Antes:
  const { r, p, blank, logoPara, bAll, bAllNone, shadeBlue } = _docxHelpers();
  // Después:
  const { r, p, blank, logoPara, bAll, bAllNone, shadeBlue } = _docxHelpers(S.docStyle);
  ```

- [ ] **Paso 5: `generateCartaDocx` (~línea 8940)**

  ```js
  // Antes:
  const { r, p, blank, logoPara, hCell, dCell, bAll } = _docxHelpers();
  // Después:
  const { r, p, blank, logoPara, hCell, dCell, bAll } = _docxHelpers(S.docStyle);
  ```

- [ ] **Paso 6: Verificar**

  Genera una carta y una solicitud Word. Los documentos deben verse idénticos a los anteriores (fuente Calibri, 12pt, izquierda — los defaults).

- [ ] **Paso 7: Commit**

  ```bash
  git add "Recon v8/Recon v8.html"
  git commit -m "feat(v9-doc-style): pasar S.docStyle a todos los generadores"
  ```

---

## Task 5: Firmante configurable en `generateCartaDocx`

**Archivos:** Modificar `Recon v8/Recon v8.html`

- [ ] **Paso 1: Localizar las líneas del firmante hardcodeado**

  Busca (dentro de `generateCartaDocx`):
  ```js
  p('EL JEFE DE SECCIÓN', { center: true, after: 0 }),
  p('DE GESTIÓN ADMINISTRATIVA,', { center: true, after: cartaPO ? 60 : 700 }),
  ```

- [ ] **Paso 2: Reemplazar con valores de `S.docStyle`**

  ```js
  p(S.docStyle?.cartaFirmanteTitulo1 || 'EL JEFE DE SECCIÓN', { center: true, after: 0 }),
  p(S.docStyle?.cartaFirmanteTitulo2 || 'DE GESTIÓN ADMINISTRATIVA,', { center: true, after: cartaPO ? 60 : 700 }),
  ```

- [ ] **Paso 3: Verificar**

  Genera una carta. El cargo del firmante debe decir "EL JEFE DE SECCIÓN / DE GESTIÓN ADMINISTRATIVA," — igual que antes.

- [ ] **Paso 4: Commit**

  ```bash
  git add "Recon v8/Recon v8.html"
  git commit -m "feat(v9-doc-style): firmante carta desde S.docStyle"
  ```

---

## Task 6: UI — Tarjeta "Estilo de documentos" en Administración

**Archivos:** Modificar `Recon v8/Recon v8.html`

La UI de Administración se genera en `renderAdmin()` (~línea 9938) mediante un template literal `sec.innerHTML = \`...\``. Hay que hacer dos cambios: (a) añadir las 5 claves al `Promise.all` inicial para leer valores actuales, y (b) añadir la tarjeta HTML.

- [ ] **Paso 1: Ampliar el `Promise.all` de `renderAdmin()`**

  Busca (líneas 9942–9954):
  ```js
  const [apiKey, miembros, firmaP, firmaS, pt1, pt2, lugar, hora, emailAsunto, emailCuerpo, cartaFirmante] = await Promise.all([
    getConfig('apikey'),
    getConfig('miembros_comision'),
    getConfig('firma_presidente'),
    getConfig('firma_secretario'),
    getConfig('acta_punto1'),
    getConfig('acta_punto2'),
    getConfig('acta_lugar'),
    getConfig('acta_hora'),
    getConfig('email_template_asunto'),
    getConfig('email_template_cuerpo'),
    getConfig('carta_firmante'),
  ]);
  ```

  Reemplaza con:
  ```js
  const [apiKey, miembros, firmaP, firmaS, pt1, pt2, lugar, hora, emailAsunto, emailCuerpo, cartaFirmante,
         dsFont, dsSize, dsAlign, dsT1, dsT2] = await Promise.all([
    getConfig('apikey'),
    getConfig('miembros_comision'),
    getConfig('firma_presidente'),
    getConfig('firma_secretario'),
    getConfig('acta_punto1'),
    getConfig('acta_punto2'),
    getConfig('acta_lugar'),
    getConfig('acta_hora'),
    getConfig('email_template_asunto'),
    getConfig('email_template_cuerpo'),
    getConfig('carta_firmante'),
    getConfig('doc_font_family'),
    getConfig('doc_body_size'),
    getConfig('doc_alignment'),
    getConfig('carta_firmante_titulo_1'),
    getConfig('carta_firmante_titulo_2'),
  ]);
  ```

- [ ] **Paso 2: Añadir la tarjeta HTML al template literal**

  Busca el comentario `<!-- PLANTILLA CORREO -->` dentro del template literal de `renderAdmin()` (en torno a línea 10027). Inserta la siguiente tarjeta **justo antes** de ese comentario:

  ```html
  <!-- ESTILO DE DOCUMENTOS -->
  <div class="card">
    <div class="card-header">
      <svg viewBox="0 0 24 24"><path d="M4 7V4h16v3"/><path d="M9 20h6"/><path d="M12 4v16"/></svg>
      <h2>Estilo de documentos</h2>
    </div>
    <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-bottom:10px">
      <div>
        <label class="form-label">Fuente principal</label>
        <select class="form-input" id="admin-doc-font">
          <option value="Calibri"${(dsFont||'Calibri')==='Calibri'?' selected':''}>Calibri</option>
          <option value="Arial"${(dsFont||'')==='Arial'?' selected':''}>Arial</option>
          <option value="Times New Roman"${(dsFont||'')==='Times New Roman'?' selected':''}>Times New Roman</option>
          <option value="Garamond"${(dsFont||'')==='Garamond'?' selected':''}>Garamond</option>
        </select>
      </div>
      <div>
        <label class="form-label">Tamaño cuerpo (pt)</label>
        <input class="form-input" type="number" id="admin-doc-size" min="8" max="18" step="0.5"
               value="${dsSize ? dsSize/2 : 12}">
      </div>
      <div style="grid-column:1/-1">
        <label class="form-label">Alineación del texto</label>
        <div style="display:flex;gap:20px;margin-top:4px">
          <label style="display:flex;align-items:center;gap:6px;cursor:pointer">
            <input type="radio" name="admin-doc-align" value="left"
                   ${(!dsAlign||dsAlign==='left')?'checked':''}> Izquierda
          </label>
          <label style="display:flex;align-items:center;gap:6px;cursor:pointer">
            <input type="radio" name="admin-doc-align" value="justified"
                   ${dsAlign==='justified'?'checked':''}> Justificado
          </label>
          <label style="display:flex;align-items:center;gap:6px;cursor:pointer">
            <input type="radio" name="admin-doc-align" value="centered"
                   ${dsAlign==='centered'?'checked':''}> Centrado
          </label>
        </div>
      </div>
      <div>
        <label class="form-label">Cargo firmante carta — Línea 1</label>
        <input class="form-input" id="admin-carta-t1"
               value="${dsT1||'EL JEFE DE SECCIÓN'}" placeholder="EL JEFE DE SECCIÓN">
      </div>
      <div>
        <label class="form-label">Cargo firmante carta — Línea 2</label>
        <input class="form-input" id="admin-carta-t2"
               value="${dsT2||'DE GESTIÓN ADMINISTRATIVA,'}" placeholder="DE GESTIÓN ADMINISTRATIVA,">
      </div>
    </div>
    <p style="font-size:12px;color:var(--tx3);margin-bottom:10px">
      Aplica a todos los documentos generados. Sin configurar, se usan los valores actuales de la ETSII-UPM.
    </p>
    <button class="btn btn-primary btn-sm" onclick="saveDocStyle()">Guardar estilo</button>
  </div>
  ```

- [ ] **Paso 3: Añadir la función `saveDocStyle()`**

  Busca la zona de funciones de guardado de Administración (donde están `saveAdminApiKey`, `saveAdminSesion`, `saveAdminTextos`). Añade después de ellas:

  ```js
  async function saveDocStyle() {
    const fontFamily = document.getElementById('admin-doc-font').value;
    const pt         = parseFloat(document.getElementById('admin-doc-size').value) || 12;
    const bodySize   = Math.round(pt * 2);
    const alignment  = document.querySelector('input[name="admin-doc-align"]:checked')?.value || 'left';
    const t1         = document.getElementById('admin-carta-t1').value.trim();
    const t2         = document.getElementById('admin-carta-t2').value.trim();

    await Promise.all([
      setConfig('doc_font_family',          fontFamily),
      setConfig('doc_body_size',            bodySize),
      setConfig('doc_alignment',            alignment),
      setConfig('carta_firmante_titulo_1',  t1 || DEFAULT_DOC_STYLE.cartaFirmanteTitulo1),
      setConfig('carta_firmante_titulo_2',  t2 || DEFAULT_DOC_STYLE.cartaFirmanteTitulo2),
    ]);

    S.docStyle = {
      fontFamily,
      bodySize,
      alignment,
      cartaFirmanteTitulo1: t1 || DEFAULT_DOC_STYLE.cartaFirmanteTitulo1,
      cartaFirmanteTitulo2: t2 || DEFAULT_DOC_STYLE.cartaFirmanteTitulo2,
    };

    alert('Estilo guardado. Los próximos documentos generados usarán esta configuración.');
  }
  ```

- [ ] **Paso 4: Verificar UI completa**

  1. Abre la app → Administración. Debe aparecer la tarjeta "Estilo de documentos".
  2. Cambia fuente a **Arial** → pulsa **Guardar estilo**.
  3. En consola: `console.log(S.docStyle.fontFamily)` → debe mostrar `"Arial"`.
  4. Genera una carta → abre el .docx → verifica que el texto está en Arial.
  5. Vuelve a Administración, cambia alineación a **Justificado** → Guardar.
  6. Genera de nuevo → el cuerpo de la carta debe estar justificado.
  7. Recarga la página → abre Administración → los valores guardados deben seguir apareciendo en los controles.

- [ ] **Paso 5: Commit**

  ```bash
  git add "Recon v8/Recon v8.html"
  git commit -m "feat(v9-doc-style): UI Administración — tarjeta estilo de documentos"
  ```

---

## Task 7: Test de regresión

- [ ] **Paso 1: Restaurar defaults**

  En Administración, cambia todo de vuelta a: Calibri, 12pt, Izquierda, firmante por defecto → Guardar.

- [ ] **Paso 2: Generar los tres documentos clave y verificar que se ven igual que antes**

  - Carta a profesor: fuente Calibri, 12pt, alineación izquierda, cargo "EL JEFE DE SECCIÓN / DE GESTIÓN ADMINISTRATIVA,"
  - Acta: misma apariencia visual que en v8 (fuente, tamaño, colores intactos)
  - Solicitud Word individual: misma apariencia

- [ ] **Paso 3: Verificar retrocompatibilidad con backup de versión anterior**

  Importa un backup de v8. La app debe funcionar con normalidad. `S.docStyle` cargará los defaults al no encontrar claves en config.

- [ ] **Paso 4: Commit final**

  ```bash
  git add "Recon v8/Recon v8.html"
  git commit -m "feat(v9-doc-style): feature completa — fuente, tamaño, alineación y firmante configurables"
  ```

---

## Self-review del plan

**Cobertura del spec:**
- §1 Alcance (3 funciones + 5 params): ✓ Tasks 3–5 cubren los 5 call sites + firmante
- §2 S.docStyle (5 campos): ✓ Task 1
- §3 IndexedDB (5 claves): ✓ Task 1 (`loadDocStyle`) + Task 6 (`saveDocStyle`)
- §4 loadDocStyle(): ✓ Task 1 + Task 2
- §5 _docxHelpers(style): ✓ Task 3 (firma, r(), p())
- §6 Generadores: ✓ Task 4 (5 call sites) + Task 5 (firmante)
- §7 UI Ajustes: ✓ Task 6 (tarjeta HTML + saveDocStyle)
- §8 Actualización en tiempo real: ✓ Task 6 paso 3 (`S.docStyle = {...}` en saveDocStyle)
- §9 Retrocompatibilidad: ✓ Task 7 paso 3 + defaults en loadDocStyle
- §10 Fuera de alcance: no implementado ✓
- §11 Orden: Tasks 1→2→3→4→5→6 siguen el orden del spec ✓

**Sin placeholders:** Cada paso tiene código exacto o instrucción concreta.

**Consistencia de nombres:** `DEFAULT_DOC_STYLE`, `loadDocStyle`, `S.docStyle`, `saveDocStyle`, `cartaFirmanteTitulo1/2` son consistentes en todos los tasks.
