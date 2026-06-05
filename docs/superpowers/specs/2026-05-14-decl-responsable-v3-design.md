# Declaración Responsable — V3

**Fecha:** 2026-05-14  
**Estado:** Aprobado por usuario  
**Archivo objetivo:** `Recon v3.html` (archivo único, sin tocar V4 ni otros)

---

## Contexto

Algunos alumnos presentan la solicitud de reconocimiento antes de tener las notas de la convocatoria ordinaria del curso en curso. En ese caso adjuntan una **declaración responsable**: un documento donde indican qué asignaturas esperan superar. Esas asignaturas deben incluirse en la solicitud pero el coordinador necesita saber que **aún no están superadas** — tendrá que revisarlas cuando lleguen las notas.

---

## Requisitos

1. Checkbox "Esta solicitud incluye declaración responsable" en la sección "Nueva Solicitud".
2. Al marcar el checkbox: aparece una zona de upload opcional para el documento de declaración.
3. Si se sube el documento: Claude lo analiza y extrae las asignaturas declaradas, que se incorporan al array `asignaturas` con `declaracion_responsable: true` y sin nota en origen.
4. Si no se sube documento: el coordinador puede marcar manualmente cualquier asignatura como declaración responsable desde la tabla.
5. Las asignaturas DR se muestran en azul en la tabla, con badge "⚠ Dec. Resp.".
6. El coordinador puede editar la nota más adelante (inline, igual que el resto de campos).
7. El coordinador puede quitar el flag DR manualmente (botón toggle 🔵 en la fila).
8. Si el alumno suspende la asignatura → el coordinador la borra con el botón ✕ existente.
9. No hay automatismos: el flag es solo visual/informativo. `estado_asig`, `autoClassify` y `enrichPrec` no cambian.

---

## Modelo de datos

### Campo nuevo en asignatura

```javascript
// Añadido a cada objeto asignatura (default false)
declaracion_responsable: false
```

Se añade en todos los sitios donde se construye un objeto asignatura vacío:
- `addAsig()` (línea ~2461 en V3)
- El objeto vacío de la plantilla JSON del prompt de Claude (línea ~1175)
- Las filas devueltas por `enrichPrec()` cuando no hay match (línea ~1396)

### Solicitud

Se añade un campo `tiene_decl_resp: boolean` al objeto solicitud para saber si el checkbox fue marcado (independientemente de si se subió documento). Útil para mostrar un indicador en la lista de solicitudes.

```javascript
// En S (estado global)
S.hasDeclResp = false;  // refleja el checkbox
```

---

## Cambios en la UI

### Sección "Nueva Solicitud" — nueva tarjeta

Se añade una tercera tarjeta después del Certificado Académico, con los estilos de las tarjetas existentes (`.card`, `.card-header`, `.dz`):

```
┌──────────────────────────────────────────────────────┐
│ 📋 Declaración Responsable          [badge: Opcional] │
│ ☐ Esta solicitud incluye declaración responsable      │
│   (asignaturas pendientes de nota, conv. ordinaria)   │
│                                                        │
│ [zona upload — visible solo si checkbox marcado]       │
│  Arrastra el documento o selecciónalo                  │
│  Si no tienes el doc, marca asignaturas manualmente   │
└──────────────────────────────────────────────────────┘
```

- IDs: `declDZ`, `declIn`, `declOk`
- El checkbox tiene id `declRespChk`
- La zona de upload se muestra/oculta vía `style.display` al cambiar el checkbox
- Color acento: `var(--blue)` (igual que la tarjeta de PDF de solicitud)

### Tabla de asignaturas — `renderAsigRows()`

**Fila normal** (sin cambios):
```
bg: rowBg[est] según estado_asig
```

**Fila DR** (`a.declaracion_responsable === true`):
```
bg: rgba(56,189,248,.10)    ← azul claro (equivale a --blue con opacidad)
border-left: 3px solid #38bdf8
```

**Nombre UPM en fila DR:**
```html
<strong>${a.nombre_upm}</strong>
<span class="badge b-blue" style="font-size:9px">⚠ Dec. Resp.</span>
```

**Campo nota en origen (fila DR sin nota):**
```
Texto "Sin nota" en color var(--tx3), estilo italic
```

**Columna Acciones — botón toggle DR:**  
Se añade un tercer botón en la columna de acciones (junto a ✏️ y ✕), presente en **todas** las filas:

```html
<!-- Asignatura NO marcada como DR -->
<button title="Marcar como declaración responsable"
        onclick="toggleDeclResp(solId, i)"
        style="color:var(--tx3)">🔵</button>

<!-- Asignatura marcada como DR — botón activo -->
<button title="Quitar declaración responsable"
        onclick="toggleDeclResp(solId, i)"
        style="color:var(--blue);font-weight:700">🔵</button>
```

### Lista de solicitudes

Si `s.tiene_decl_resp === true`, añadir un pequeño badge azul en la fila de la solicitud:

```html
<span class="badge b-blue" style="font-size:9px">Dec. Resp.</span>
```

---

## Nuevas funciones JavaScript

### `handleDeclRespFile(file)`

Análoga a `handleCertFile()`. Recibe el File del documento subido.

Flujo:
1. Lee el PDF con pdf.js (misma lógica que `handlePdfFile`)
2. Llama a Claude (Sonnet) con un prompt simplificado que extrae solo:
   - `nombre_orig` — nombre de la asignatura en la universidad de origen
   - `codigo_orig` — código si aparece (puede quedar vacío)
   - `creditos` — créditos si aparece (puede quedar vacío)
3. Por cada asignatura extraída, construye un objeto asignatura con:
   ```javascript
   {
     codigo_upm: '', nombre_upm: r.nombre_orig, creditos_upm: r.creditos || '',
     tipo: '', curso: '', ponente_pie: '', nombre_pila: '',
     tratamiento: '', nombre_depto: '', email_ponente: '',
     origen: [{ codigo_orig: r.codigo_orig||'', nombre_orig: r.nombre_orig,
                nota: '', creditos: r.creditos||'', anio: '' }, {}, {}],
     _excelMatch: false, _precMatches: [], _precCount: 0,
     estado_asig: 'pendiente', resolucion: '',
     declaracion_responsable: true
   }
   ```
4. Añade esas asignaturas a `S.asignaturas` (no reemplaza, acumula)
5. Actualiza `#declOk` con confirmación visual

**Prompt a Claude para la declaración responsable:**

```
Eres un asistente de reconocimiento de créditos universitarios.
Analiza este documento de declaración responsable de un alumno.
Extrae la lista de asignaturas que el alumno declara que va a superar.
Devuelve SOLO un JSON con este formato:
{"asignaturas":[{"nombre_orig":"...","codigo_orig":"...","creditos":"..."}]}
Si un campo no aparece, devuélvelo como cadena vacía.
No incluyas explicaciones, solo el JSON.
```

### `toggleDeclResp(solId, asigIdx)`

Toggle del flag `declaracion_responsable` en una asignatura de una solicitud guardada.

```javascript
async function toggleDeclResp(solId, asigIdx) {
  const s = await dbGet('solicitudes', solId);
  if (!s || !s.asignaturas?.[asigIdx]) return;
  const newAsig = s.asignaturas.map((a, i) =>
    i !== asigIdx ? a : { ...a, declaracion_responsable: !a.declaracion_responsable }
  );
  await updateSolicitud(solId, { asignaturas: newAsig });
  openSolicitudDetail(solId); // re-renderiza
}
```

---

## Integración con `startProcessing()`

Al guardar la solicitud procesada, incluir `tiene_decl_resp`:

```javascript
// Dentro de saveSolicitud / el objeto que se persiste
tiene_decl_resp: S.hasDeclResp
```

El checkbox `declRespChk` debe resetearse a `false` y ocultarse la zona de upload al limpiar el formulario (`S.hasDeclResp = false`).

---

## Compatibilidad con datos existentes

Las solicitudes guardadas antes de esta feature no tienen `declaracion_responsable` en sus asignaturas ni `tiene_decl_resp` en la solicitud. Ambos campos deben tratarse como `false` cuando estén ausentes (operador `||` o `?.` en los accesos). No se necesita migración.

---

## Fuera de scope

- Convocatoria extraordinaria (julio): no aplica, no se modela
- Notificaciones automáticas cuando llegan notas: fuera de scope
- Impacto en informes PDF/texto: las asignaturas DR se tratan como cualquier otra en la exportación (el badge es solo UI interna)
- Cambios en V4: fuera de scope (V4 tiene su propio ciclo de desarrollo)
