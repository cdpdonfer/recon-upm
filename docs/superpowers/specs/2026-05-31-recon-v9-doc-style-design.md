# Spec: Recon v9 — Estilo personalizable de documentos generados

**Fecha:** 2026-05-31
**Versión objetivo:** Recon v9 (sobre `Recon_v9.html`)
**Problema:** Fuente, tamaño, alineación y cargo del firmante están hardcodeados en `_docxHelpers()` y `generateCartaDocx()`. No hay forma de ajustarlos sin tocar el código.

---

## 1. Alcance

Afecta a tres funciones generadoras de documentos Word:

| Función | Documento |
|---|---|
| `generateCartaDocx` | Carta a profesor (pág. 1 carta + pág. 2 ANEXO) |
| `generateActa` | Acta de la comisión |
| `exportarWordSolicitud` | Ficha Word de solicitud individual |

Los parámetros configurables son:

| Parámetro | Default actual | Descripción |
|---|---|---|
| Fuente principal | `Calibri` | Familia tipográfica para todo el documento |
| Tamaño cuerpo | `24` (12 pt) | Tamaño en half-points para texto de cuerpo |
| Alineación texto | `left` | `left` \| `justified` \| `centered` para párrafos de cuerpo |
| Firmante línea 1 | `EL JEFE DE SECCIÓN` | Cargo primera línea (solo carta) |
| Firmante línea 2 | `DE GESTIÓN ADMINISTRATIVA,` | Cargo segunda línea (solo carta) |

**Fuera de alcance:** edición del texto boilerplate de los párrafos, logo/cabecera, márgenes, tamaños de títulos, configuración por tipo de documento.

---

## 2. Estado global — `S.docStyle`

Nuevo campo en el objeto `S`:

```js
S.docStyle = {
  fontFamily:          'Calibri',
  bodySize:            24,                          // half-points
  alignment:           'left',                      // 'left' | 'justified' | 'centered'
  cartaFirmanteTitulo1: 'EL JEFE DE SECCIÓN',
  cartaFirmanteTitulo2: 'DE GESTIÓN ADMINISTRATIVA,',
}
```

Se inicializa en una constante `DEFAULT_DOC_STYLE` con los valores anteriores, de modo que si no hay nada en config los documentos se ven exactamente igual que hoy.

---

## 3. Almacenamiento — IndexedDB config

Cinco claves nuevas en el object store `config` (misma convención que `acta_lugar`, `gemini_apikey`, etc.):

| Clave | Tipo | Default |
|---|---|---|
| `doc_font_family` | string | `'Calibri'` |
| `doc_body_size` | number | `24` |
| `doc_alignment` | string | `'left'` |
| `carta_firmante_titulo_1` | string | `'EL JEFE DE SECCIÓN'` |
| `carta_firmante_titulo_2` | string | `'DE GESTIÓN ADMINISTRATIVA,'` |

No requiere incrementar `DB_VERSION` (campos opcionales sin índice, patrón ya establecido).

---

## 4. `loadDocStyle()` — función nueva en init

```js
const DEFAULT_DOC_STYLE = {
  fontFamily:          'Calibri',
  bodySize:            24,
  alignment:           'left',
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
    fontFamily:          fontFamily || DEFAULT_DOC_STYLE.fontFamily,
    bodySize:            bodySize   || DEFAULT_DOC_STYLE.bodySize,
    alignment:           alignment  || DEFAULT_DOC_STYLE.alignment,
    cartaFirmanteTitulo1: t1        || DEFAULT_DOC_STYLE.cartaFirmanteTitulo1,
    cartaFirmanteTitulo2: t2        || DEFAULT_DOC_STYLE.cartaFirmanteTitulo2,
  };
}
```

Se llama en el bloque de inicialización junto a `loadApiKeys()` y los nuevos `getConfig('gemini_apikey')` / `getConfig('ai_provider')` de v9.

---

## 5. Cambios en `_docxHelpers(style = {})`

La firma cambia de `_docxHelpers()` a `_docxHelpers(style = {})`.

Cambios internos:

```js
function _docxHelpers(style = {}) {
  const fontFamily  = style.fontFamily || 'Calibri';
  const bodySize    = style.bodySize   || 24;
  const alignDefault = style.alignment || 'left';

  const r = (txt, opts = {}) => new TextRun({
    text: String(txt || ''),
    font: fontFamily,           // ← antes hardcodeado 'Calibri'
    size: opts.sz || bodySize,  // ← antes hardcodeado 24
    bold: !!opts.bold,
    italics: !!opts.italic,
    color: opts.color || '000000',
  });

  const p = (runs, opts = {}) => new Paragraph({
    alignment: opts.center ? AlignmentType.CENTER
             : opts.right  ? AlignmentType.RIGHT
             : alignDefault === 'justified' ? AlignmentType.JUSTIFIED
             : alignDefault === 'centered'  ? AlignmentType.CENTER
             : AlignmentType.LEFT,           // ← antes siempre LEFT
    spacing: { after: opts.after !== undefined ? opts.after : 120, line: 276 },
    children: Array.isArray(runs) ? runs : [r(runs, opts)],
  });

  // blank, logoPara, hCell, dCell — sin cambios
  // ...
}
```

**Nota importante:** `opts.center` y `opts.right` siguen teniendo prioridad. `alignDefault` solo aplica cuando ninguno de los dos está activo. Los encabezados centrados y fechas alineadas a la derecha no se ven afectados.

---

## 6. Cambios en los generadores

### 6.1 `generateActa` y `exportarWordSolicitud`

Una sola línea cambia en cada función:

```js
// Antes:
const { r, p, blank, logoPara, bAllNone } = _docxHelpers();

// Después:
const { r, p, blank, logoPara, bAllNone } = _docxHelpers(S.docStyle);
```

### 6.2 `generateCartaDocx`

Además del cambio en `_docxHelpers(S.docStyle)`, se sustituyen las dos líneas hardcodeadas del cargo del firmante:

```js
// Antes:
p('EL JEFE DE SECCIÓN', { center: true, after: 0 }),
p('DE GESTIÓN ADMINISTRATIVA,', { center: true, after: cartaPO ? 60 : 700 }),

// Después:
p((S.docStyle?.cartaFirmanteTitulo1 || 'EL JEFE DE SECCIÓN'), { center: true, after: 0 }),
p((S.docStyle?.cartaFirmanteTitulo2 || 'DE GESTIÓN ADMINISTRATIVA,'), { center: true, after: cartaPO ? 60 : 700 }),
```

---

## 7. UI — Nueva subsección en Ajustes

Se añade una subsección **"Estilo de documentos"** en el panel de Ajustes existente, con el mismo patrón visual (label + input/select + botón Guardar) que las demás secciones.

**Controles:**

1. **Fuente principal** — `<select>` con opciones: Calibri, Arial, Times New Roman, Garamond. Al guardar: `setConfig('doc_font_family', val)` + `S.docStyle.fontFamily = val`.

2. **Tamaño cuerpo (pt)** — `<input type="number">` min 8, max 18, step 0.5. El valor visible es en pt; internamente se convierte a half-points (`val * 2`). Al guardar: `setConfig('doc_body_size', val * 2)` + `S.docStyle.bodySize = val * 2`.

3. **Alineación** — 3 radio buttons (Izquierda / Justificado / Centrado). Al guardar: `setConfig('doc_alignment', val)` + `S.docStyle.alignment = val`.

4. **Firmante línea 1** — `<input type="text">`. Al guardar junto con línea 2 (un botón para ambas): `setConfig` + `S.docStyle.cartaFirmanteTitulo1 = val`.

5. **Firmante línea 2** — `<input type="text">`. Guarda junto a línea 1.

La subsección incluye una nota: _"Aplica a todos los documentos generados. Si no cambias nada, se usan los valores actuales de la ETSII-UPM."_

---

## 8. Actualización en tiempo real

Cuando el usuario guarda cualquier campo:
1. `setConfig(key, value)` persiste en IndexedDB.
2. `S.docStyle[campo] = value` actualiza el objeto en memoria.
3. La próxima generación de documento usa el nuevo valor. Sin reload necesario.

---

## 9. Retrocompatibilidad

- Sin valores configurados → `S.docStyle` lleva exactamente los valores actuales (Calibri, 12pt, izquierda, cargo hardcodeado). Los documentos son idénticos a los de v8.
- `generateRelacion` e `generateInformeDetalladoAlumno` también llaman a `_docxHelpers()` — conviene pasarles `S.docStyle` igualmente para consistencia, aunque no son parte del alcance declarado.

---

## 10. Lo que NO entra en este spec

- Edición del texto boilerplate de los párrafos de la carta
- Reemplazo del logo/cabecera (`HEADER_B64`)
- Configuración de márgenes o interlineado
- Tamaños de fuente por nivel de título (headings)
- Configuración de estilo por tipo de documento (estilos separados para carta vs. acta)
- Upload de documento Word como plantilla

---

## 11. Orden de implementación

1. `DEFAULT_DOC_STYLE` + `loadDocStyle()` en init
2. `_docxHelpers(style)` — cambiar firma y helpers `r()` y `p()`
3. Pasar `S.docStyle` a `generateActa`, `exportarWordSolicitud`, `generateCartaDocx`
4. Sustituir firmante hardcodeado en `generateCartaDocx`
5. UI: subsección "Estilo de documentos" en Ajustes
6. (Opcional) Pasar `S.docStyle` a `generateRelacion` e `generateInformeDetalladoAlumno` para consistencia
