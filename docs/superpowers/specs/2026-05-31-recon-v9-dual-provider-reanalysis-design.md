# Spec: Recon v9 — Dual Provider AI + Re-análisis desde Detalle

**Fecha:** 2026-05-31  
**Versión objetivo:** Recon v9 (sobre `Recon_v9.html`)  
**Problema:** PDFs escaneados fallan en extracción de asignaturas con Claude visión; no hay forma de re-analizar una solicitud ya guardada sin volver a crearla desde cero.

---

## 1. Problema Raíz

`buildPrompt()` + `callClaude()` funciona bien para PDFs digitales (texto extraíble). Con PDFs escaneados (foto), Claude visión a veces omite asignaturas — caso real: 20 de 35 extraídas. No hay mecanismo de recuperación desde el detalle de solicitud.

---

## 2. Solución

Tres cambios independientes que se integran:

1. **Soporte Gemini** — nueva función `callGemini()` + key en config
2. **Selector de proveedor** — Auto / Claude / Gemini, persistente en config
3. **Re-análisis desde detalle** — botón global + botón por asignatura

---

## 3. Almacenamiento (IndexedDB)

### 3.1 Nuevo campo en `solicitudes`

```js
pdfPages: string[]  // Array de base64 JPEG, máx 6 páginas, escala 1.2x, calidad 0.75
                    // Campo opcional — solicitudes antiguas lo tendrán undefined
```

No requiere incrementar `DB_VERSION` (campo opcional, sin índice). El Blindaje 3 (`parseBackupAny`) ya maneja campos desconocidos.

Al guardar en `saveSolicitud()`, incluir `pdfPages: S.pdfPages.slice(0, 6)`.

### 3.2 Nuevas entradas en `config`

```js
gemini_apikey: string   // Key de Gemini, vacío por defecto
ai_provider:  string    // 'auto' | 'claude' | 'gemini', defecto 'auto'
```

---

## 4. Integración Gemini

### 4.1 `callGemini(content, {model})`

```
Endpoint: https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key=GEMINI_KEY
Método: POST
```

Convierte el array `content` (mismo formato que `buildPrompt()`) al formato Gemini:
- `{type:'text', text}` → `{text}`
- `{type:'image', source:{data:b64}}` → `{inline_data:{mime_type:'image/jpeg', data:b64}}`

Extrae respuesta de `candidates[0].content.parts[0].text`.  
Mismo manejo de errores que `callClaude()` — lanza `Error` con mensaje descriptivo.

### 4.2 Modelos por proveedor

| Proveedor | PDF con texto legible | PDF escaneado |
|---|---|---|
| Claude | `claude-haiku-4-5-20251001` | `claude-sonnet-4-5` |
| Gemini | `gemini-3.1-flash-lite` | `gemini-3.5-flash` |
| Auto | `gemini-3.1-flash-lite` | `gemini-3.5-flash` |

Auto equivale a Gemini siempre. Se mantiene Claude como opción explícita para usuarios sin key de Gemini.

### 4.3 `callProvider(content)`

Wrapper que lee `S.aiProvider` y `isTextLegible(S.pdfText)` para seleccionar proveedor + modelo automáticamente y delegar a `callClaude()` o `callGemini()`. Sustituye a `callClaude()` en `startProcessing()` y en los flujos de re-análisis.

```js
async function callProvider(content) {
  const scanned = !isTextLegible(S.pdfText);
  if (S.aiProvider === 'claude') {
    return callClaude(content, { model: scanned ? 'claude-sonnet-4-5' : 'claude-haiku-4-5-20251001' });
  }
  // 'gemini' o 'auto'
  return callGemini(content, { model: scanned ? 'gemini-3.5-flash' : 'gemini-3.1-flash-lite' });
}
```

`S.aiProvider` se carga desde `config['ai_provider']` en el init, igual que `S.apiKey`.

### 4.4 `buildGeminiPrompt()`

Variante de `buildPrompt()` con el mismo contenido de imágenes/texto pero con el system prompt reformulado para Gemini (instrucciones directas sin rol "usuario/asistente"). El JSON de salida esperado es idéntico al de Claude.

---

## 5. Cambios de UI

### 5.1 Sección "Ajustes / API"

Añadir debajo del campo de clave Claude:

```
Clave API Gemini:  [input type=password]  [Guardar]
```

Mismo patrón visual. `onSave` → `setConfig('gemini_apikey', value)` + `S.geminiApiKey = value`.

### 5.2 Pantalla de nueva solicitud

Añadir selector compacto encima del botón "Analizar":

```html
<label>Proveedor IA:</label>
<select id="ai-provider-select">
  <option value="auto">Auto</option>
  <option value="claude">Claude</option>
  <option value="gemini">Gemini</option>
</select>
```

- Al cambiar: `setConfig('ai_provider', value)` + `S.aiProvider = value`
- Al cargar PDF, el indicador de estado actualiza:
  - `"texto legible (Gemini Flash-Lite)"` — Auto/Gemini + legible
  - `"escaneado (Gemini 3.5 Flash)"` — Auto/Gemini + escaneado
  - `"texto legible (Claude Haiku)"` — Claude + legible
  - `"escaneado (Claude Sonnet)"` — Claude + escaneado

### 5.3 Detalle de solicitud — botón global

En la cabecera de la sección de asignaturas:

```html
<button id="reanalyze-all-btn" onclick="reanalyzeSolicitud(currentId)">
  ↺ Re-analizar todo
</button>
```

Deshabilitado con tooltip `"PDF no disponible (solicitud antigua)"` si `!s.pdfPages?.length`.

### 5.4 Detalle de solicitud — botón por asignatura

En cada fila de asignatura, pequeño botón icono:

```html
<button onclick="reanalyzeSingleAsig(solicitudId, asigIndex)" title="Re-analizar esta asignatura">
  ↺
</button>
```

Misma lógica de disable si no hay `pdfPages`.

---

## 6. Flujos de Re-análisis

### 6.1 `reanalyzeSolicitud(id)` — re-analizar todo

1. Cargar solicitud desde IndexedDB
2. Restaurar `S.pdfPages` y `S.pdfText` desde `s.pdfPages` / `s.pdfText`
3. Mostrar spinner `"Re-analizando con [proveedor]…"`
4. Llamar `callProvider(buildPrompt())`
5. Parsear JSON de respuesta
6. **Fusión inteligente**:
   - Reemplazar `datos_personales`
   - Para asignaturas: añadir las nuevas detectadas, actualizar las existentes — clave de deduplicación: `codigo_upm` si no está vacío, sino `norm(nombre_upm)` como fallback
   - **Conservar** `_learnedPrec` y `_forcedPrec` de asignaturas ya existentes
7. Re-correr `enrichExcel()` + `enrichPrec()` sobre todas las asignaturas
8. Actualizar `_extractedBy` en cada asignatura con el modelo usado
9. Guardar con `updateSolicitud()` y re-renderizar detalle

### 6.2 `reanalyzeSingleAsig(id, asigIndex)` — re-analizar por asignatura

1. Cargar solicitud desde IndexedDB
2. Restaurar `S.pdfPages`
3. Construir prompt enfocado:
   ```
   "Del PDF adjunto, extrae ÚNICAMENTE los datos de origen de la asignatura
   cuyo nombre UPM es '[nombre_upm]' (código '[codigo_upm]').
   Devuelve SOLO JSON válido sin markdown:
   {"origen":[{"codigo_orig":"","nombre_orig":"","tipo_orig":"","nota":"","creditos":"","anio":""},
               {"codigo_orig":"","nombre_orig":"","tipo_orig":"","nota":"","creditos":"","anio":""},
               {"codigo_orig":"","nombre_orig":"","tipo_orig":"","nota":"","creditos":"","anio":""}]}
   origen siempre 3 elementos, rellenar con vacíos si faltan."
   ```
4. Llamar `callProvider(content)`
5. Actualizar solo los campos `origen` de esa asignatura en el array
6. Re-correr `enrichPrec()` solo para esa fila
7. Actualizar `_extractedBy` de esa asignatura
8. Guardar con `updateSolicitud()` y re-renderizar solo esa fila

---

## 7. Campo `_extractedBy`

Nuevo campo en cada asignatura (añadido en extracción y re-análisis):

```js
_extractedBy: 'claude-haiku-4-5-20251001' | 'claude-sonnet-4-5' |
              'gemini-3.1-flash-lite' | 'gemini-3.5-flash'
```

Se muestra como micro-badge discreto en el detalle de asignatura. Ayuda a diagnosticar qué modelo extrajo qué dato. No se exporta a Access.

---

## 8. Estado Global (`S`)

Nuevos campos:

```js
S.aiProvider    = 'auto'  // cargado desde config en init
S.geminiApiKey  = ''      // cargado desde config en init
```

---

## 9. Init

En la función de inicialización (donde se carga `S.apiKey`), añadir:

```js
getConfig('gemini_apikey').then(k => { if (k) S.geminiApiKey = k; });
getConfig('ai_provider').then(p => { S.aiProvider = p || 'auto'; });
```

---

## 10. Retrocompatibilidad

- Las solicitudes antiguas (sin `pdfPages`) funcionan igual que antes — botones de re-análisis aparecen deshabilitados.
- Sin `gemini_apikey` configurada, el proveedor Auto/Gemini muestra error descriptivo: `"Configura tu clave API de Gemini en Ajustes antes de usar este proveedor."`
- El campo `_extractedBy` es opcional — no rompe nada si está ausente.

---

## 11. Lo que NO entra en este spec

- Soporte para más proveedores (OpenAI, etc.)
- Comparación automática entre resultados de Claude y Gemini
- Re-análisis de datos personales por separado (solo asignaturas)
- Historial de re-análisis por solicitud

---

## 12. Orden de implementación sugerido

1. `callGemini()` + `callProvider()` + `buildGeminiPrompt()` (núcleo, sin UI)
2. Campo `pdfPages` en `saveSolicitud()` y en `S`
3. Keys y selector en UI (Ajustes + pantalla nueva solicitud)
4. `reanalyzeSolicitud()` + botón global en detalle
5. `reanalyzeSingleAsig()` + botón por asignatura en detalle
6. Badge `_extractedBy` en UI
