# Spec: ReconUPM v10 — Precedentes, Propagación y Gestión de Informes

> Fecha: 2026-06-03  
> Rama: `feat/recon-v2-foundation`  
> Archivo principal: `Recon v9/Recon_v9.html`

---

## Contexto

ReconUPM v9.5 tiene tres problemas que impiden el uso fiable del sistema:

1. La lógica de matching de precedentes produce falsos positivos y negativos porque el pipeline de datos descarta el tipo (Reconocimiento/Transferencia/Pendiente) de las asignaturas de origen, y la lógica en `enrichPrec()` no cubre el caso "origen encontrado pero destino no coincide".
2. Las resoluciones manuales bloqueadas (🔒) no se propagan a otros expedientes con el mismo caso.
3. La pantalla de Informes tiene el contador de pendientes incorrecto, no permite recargar informes individualmente, y no propaga la resolución de un informe a otros alumnos en el mismo caso.

---

## Pilar 1 — Corrección de la lógica de precedentes

### 1a. Fix en `build_prec_data.py`

**Problema raíz:** La regex `ORIG_SUBJ_RE` captura el tipo `(Reconocimiento|Transferencia|Pendiente)` pero el código solo guarda `m_orig.group(1)` (el nombre), descartando `m_orig.group(2)` (el tipo). Todo acaba en `asigs_reconocimiento` como strings sin distinción de tipo.

**Fix:**

```python
# Antes
cur_inst['asigs'].append(m_orig.group(1).strip())

# Después
cur_inst['asigs'].append({'nombre': m_orig.group(1).strip(), 'tipo': m_orig.group(2)})
```

En `flush_inst()`, cambiar el campo de salida:

```python
# Antes
'asigs_reconocimiento': cur_inst['asigs']

# Después
'asigs_origen': cur_inst['asigs']   # lista de {nombre, tipo}
```

El código de la app ya maneja ambos formatos (línea ~1452 de Recon_v9.html): si existe `asigs_origen` lo usa; si no, hace fallback a `asigs_reconocimiento` tratando todo como Reconocimiento. Tras regenerar `recon-data.js` con el fix, los tipos fluirán correctamente.

### 1b. Fix en `enrichPrec()` — nuevo caso `en_duda`

**Lógica correcta** (7 pasos, confirmada con el usuario):

1. Buscar precedentes que coincidan con `grado` + `universidad` + `titulación` del alumno.
2. Para cada asignatura destino UPM de la solicitud:
   - Buscar si algún **origen del alumno** aparece en `asigs_origen` de un precedente coincidente.
   - Si aparece como **Reconocimiento** → el origen fue reconocido previamente.
     - Verificar si ese **mismo precedente** tiene el **destino UPM** en `reconocidas`.
       - SÍ → **`automatico`** (favorable)
       - NO → **`en_duda`** (origen reconocido antes pero para otro destino — revisión humana)
   - Si aparece como **Transferencia** → **`desfavorable`**
   - Si no aparece en ningún precedente → **`pendiente`** (pedir informe al ponente)

**Cambios en el código:**

- Añadir variable `let origenReconocSinDestino = false` al inicio del bucle por asignatura.
- Si al final del bucle `origenReconocSinDestino && estadoAsig === 'pendiente'` → cambiar a `en_duda`.
- Umbral `hayDuda`: solo degradar `automatico → en_duda` si similitud univ/tit < 0.5 (actualmente demasiado agresivo, degrada desde 0.4).

**Resultado esperado:**
- Falsos positivos eliminados: Transferencia ya no se trata como Reconocimiento.
- Falsos negativos reducidos: casos ambiguos pasan a `en_duda` en lugar de `pendiente`.

---

## Pilar 2 — Propagación de resoluciones bloqueadas

### Flujo

Cuando el gestor pone 🔒 en una asignatura con `estado_asig` manual (favorable, desfavorable, normativa, etc.):

1. `toggleBloqueada()` llama a la nueva función `buscarCasosSimilares(solId, asigIdx)`.
2. `buscarCasosSimilares` recorre todas las solicitudes en IndexedDB y busca asignaturas que cumplan:
   - Mismo `grado` (detectado por `detectGradoFromSol`)
   - Similitud univ+tit ≥ 0.6 (usando las funciones `univSimilarity`/`titSimilarity` existentes)
   - Mismo `codigo_upm` destino
   - Al menos un origen en común (match por nombre con `asigSimilarity` ≥ umbral `ASIG_CONFIRM`)
   - `_bloqueada !== true` (no tocar asignaturas ya bloqueadas)
   - `estado_asig` en `['pendiente', 'en_duda', 'correo_enviado']` (no resueltas o en espera)
   - Si `estado_asig` ya es `favorable` o `desfavorable` (pero no bloqueada): incluir en la tabla del modal con aviso visual "⚠ Ya tiene resolución — revisar" en lugar de marcar para aplicación automática
3. Si hay coincidencias: abrir **modal de confirmación** con:
   - Tabla de coincidencias: alumno, asignatura, estado actual
   - Botón "Aplicar a todos" / "Cancelar"
4. Al confirmar:
   - Aplica `estado_asig` y `resolucion` de la asig fuente a cada coincidencia.
   - Guarda `_resolucionRef: { solId: <fuente>, asigIdx: <fuente> }` en cada asig propagada.
   - Guarda en DB y re-renderiza.
5. En la vista de detalle: si una asig tiene `_resolucionRef`, mostrar enlace "📎 Resolución aplicada desde [Apellidos alumno fuente]" que navega a la solicitud fuente.

### Campos nuevos en asignatura

```js
_resolucionRef: { solId: number, asigIdx: number } | null
```

---

## Pilar 3 — Gestión de informes

### 3a. Fix del contador de pendientes

**Problema:** `nPend` cuenta `estado_asig === 'pendiente'` (todas las no resueltas). Debe contar `estado_asig === 'correo_enviado'` (correos enviados, esperando respuesta del ponente).

```js
// Antes
const nPend = solicitudes.flatMap(s=>(s.asignaturas||[])).filter(a=>a.estado_asig==='pendiente').length;

// Después
const nPend = solicitudes.flatMap(s=>(s.asignaturas||[])).filter(a=>a.estado_asig==='correo_enviado').length;
```

### 3b. Botón "Recargar" por informe recibido

En la tabla de informes recibidos (`renderInformes`), añadir botón `🔄 Recargar` por fila junto al existente "Corregir". Al pulsarlo:

```js
window._informePreselectedSolId = inf.solId;
window._informePreselectedAsigIdx = inf.asigIdx;  // nuevo: preseleccionar también la asig
handleInformeFile(/* abre selector de archivo */);
```

El modal de asignación abrirá con el alumno y la asignatura ya preseleccionados, permitiendo subir un nuevo informe que sobrescriba el anterior.

### 3c. Propagación al recibir un informe

Tras `confirmarInformeAsign()` / `_aplicarResultadosInforme()` (cuando el gestor confirma la aplicación de un informe a una asig):

1. Llamar a `buscarCasosSimilaresInforme(solId, asigIdx)`: misma lógica que en Pilar 2 (mismo grado, univ+tit ≥ 0.6, mismo `codigo_upm`, origen en común), pero buscando asignaturas con `estado_asig === 'correo_enviado'` o `'pendiente'`.
2. Si hay coincidencias: **modal de confirmación** (igual que Pilar 2) con:
   - "Se ha recibido informe para [asignatura]. Hay N alumnos en el mismo caso. ¿Aplicar la misma resolución?"
   - Tabla con coincidencias.
   - Botón "Aplicar" / "Cancelar"
3. Al confirmar: aplica decisión del informe + guarda `_resolucionRef`.

### Refactorización

Las funciones `buscarCasosSimilares` (Pilar 2) y `buscarCasosSimilaresInforme` (Pilar 3c) comparten la misma lógica de búsqueda. Se implementan como una única función:

```js
async function buscarCasosSimilares(solId, asigIdx, { soloEstados = null } = {})
```

donde `soloEstados` filtra por estado de aplicación automática (`['pendiente','en_duda','correo_enviado']`). Los estados `favorable`/`desfavorable` sin candado se incluyen en el modal como "⚠ Ya tiene resolución" (aviso, no aplicación automática).

---

## Modal de confirmación de propagación (compartido)

```
┌─────────────────────────────────────────────────────┐
│  📋 Casos similares encontrados                      │
│                                                      │
│  La resolución "[estado] — [resolución]" ya existe   │
│  para [asig UPM] en [N] solicitud(es) con el mismo   │
│  caso. ¿Aplicar a todas?                            │
│                                                      │
│  ┌──────────────────┬────────────────┬──────────────────────────┐  │
│  │ Alumno/a         │ Asignatura     │ Estado                   │  │
│  ├──────────────────┼────────────────┼──────────────────────────┤  │
│  │ García López     │ Cálculo I      │ pendiente          ☑    │  │
│  │ Martínez Pérez   │ Cálculo I      │ en_duda            ☑    │  │
│  │ Sánchez Ruiz     │ Cálculo I      │ ⚠ Ya tiene resolución   │  │
│  └──────────────────┴────────────────┴──────────────────────────┘  │
│                                                      │
│            [Cancelar]    [Aplicar a todos]           │
└─────────────────────────────────────────────────────┘
```

---

## Orden de implementación

1. Fix `build_prec_data.py` → regenerar `recon-data.js`
2. Fix `enrichPrec()` (nuevo caso `en_duda` + umbral `hayDuda`)
3. Función compartida `buscarCasosSimilares()` + modal de propagación
4. `toggleBloqueada()` → llama a `buscarCasosSimilares`
5. `confirmarInformeAsign()` / `_aplicarResultadosInforme()` → llama a `buscarCasosSimilares`
6. Fix contador `nPend` + botón Recargar en `renderInformes`
7. Mostrar `_resolucionRef` como enlace en vista de detalle

---

## Lo que NO cambia

- Estructura de IndexedDB (sin migraciones de schema)
- Función `autoClassify()` — sin cambios
- Umbrales `UNIV_CONFIRM`, `TIT_CONFIRM`, `ASIG_CONFIRM` — sin cambios (excepto `hayDuda` en 1b)
- Sistema de candado 🔒 existente — se extiende, no se reemplaza
- Flujo de importación Excel / batch import
