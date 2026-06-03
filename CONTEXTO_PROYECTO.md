# Contexto del Proyecto — ReconUPM v9.5
> Documento de migración de contexto. Generado el 2026-06-03.

---

## 1. Qué es el proyecto

**ReconUPM** es una herramienta interna de la secretaría académica de la **ETSIi-UPM** para gestionar expedientes de reconocimiento de créditos universitarios. Es un único archivo HTML autocontenido (~12.300 líneas, Vanilla JS, sin npm/framework, IndexedDB local, APIs Claude y Gemini).

- **Archivo principal:** `C:\Users\djfer\Desktop\Recon Fer\Recon v9\Recon_v9.html`
- **Rama activa:** `feat/recon-v2-foundation`
- **Repositorio:** `C:\Users\djfer\Desktop\Recon Fer` (git)
- **Manual:** `C:\Users\djfer\Desktop\Recon Fer\Manual_Recon_v9.5.docx`
- **Contraseña de acceso:** `ETSIi`
- **La app se abre con doble clic** — NO necesita servidor Python (el manual anterior era incorrecto en este punto)

---

## 2. Tech Stack

| Capa | Tecnología |
|---|---|
| Frontend | Vanilla HTML/CSS/JS (sin framework) |
| Almacenamiento | IndexedDB (base de datos local del navegador) |
| IA extracción | Claude API (Haiku 4.5 / Sonnet 4.5) + Gemini API (Flash-Lite / 3.5 Flash) |
| Librerías | pdf.js, xlsx.js, docx.js (incluidas inline o CDN) |
| Servidor | Ninguno — abre directamente con doble clic en el HTML |

---

## 3. Planes que gestiona

| Código | Titulación |
|---|---|
| 05IQ | Grado en Ingeniería Química |
| 05IR | Grado en Ingeniería de Organización Industrial |
| 05TI | Grado en Ingeniería en Tecnologías Industriales |

---

## 4. Arquitectura de datos (IndexedDB)

### Stores
- `solicitudes` — expedientes de alumnos
- `config` — claves API, overrides aprendidos, provider IA
- `planes_cache` — planes de estudio (05IQ/05IR/05TI) cargados desde Excel
- `prec_cache` — precedentes de resoluciones anteriores

### Estado global `S` (objeto singleton)
```js
S = {
  pdfText, pdfPages, certPages,           // PDF solicitud + cert cargados
  personalData, asignaturas,              // datos actuales en proceso
  excelData: [null,null,null],            // planes de estudio [05IQ, 05IR, 05TI]
  seedLoaded,                             // si los planes están cargados
  apiKey,                                 // clave Claude
  geminiApiKey,                           // clave Gemini
  aiProvider: 'auto',                     // 'auto' | 'claude' | 'gemini'
  ponenteOverrides: {},                   // { codigo_upm → { ponente_pie, ... } }
  precedentes: [],                        // datos de precedentes cargados
}
```

### Campos clave de una `solicitud`
```js
{
  id, personalData, asignaturas,
  clasificacion,        // 'automatico' | 'comision' | 'en_duda' | 'nuevo'
  estado,               // igual que clasificacion
  estado_gestion,       // 'en_proceso' | 'procesada'
  notas_gestion,        // texto libre
  fecha_procesado,      // ISO string
  fecha_modificado,     // ISO string
  convocatoria_id,      // FK a convocatorias
  pdfPages,             // base64[] páginas solicitud (para re-análisis)
  certPages,            // base64[] páginas certificado
  pdfText,              // texto extraído del PDF
  tiene_decl_resp,      // boolean
  importado_excel,      // nombre del archivo si se importó
}
```

### Campos clave de una `asignatura`
```js
{
  codigo_upm, nombre_upm, creditos_upm, tipo, curso,
  ponente_pie, nombre_pila, tratamiento, nombre_depto, email_ponente,
  origen: [{codigo_orig, nombre_orig, tipo_orig, nota, creditos, anio}] x3,
  estado_asig,          // 'automatico'|'favorable'|'desfavorable'|'pendiente'|'en_duda'|
                        // 'normativa'|'transferida'|'manual'|'correo_enviado'|'no_equivalente'
  resolucion,           // texto libre
  declaracion_responsable, // boolean
  _bloqueada,           // boolean — protegido contra recalculos
  _excelMatch,          // boolean — encontrado en plan
  _precMatches,         // array de precedentes que aplican
  _precCount,           // número de precedentes
  _yaUsada,             // boolean — origen ya usado en otra fila favorable
  _ponenteAprendido,    // boolean — ponente viene de override aprendido
  _extractedBy,         // modelo IA que extrajo los datos
}
```

---

## 5. Funciones clave (líneas aproximadas en Recon_v9.html)

| Función | Línea | Descripción |
|---|---|---|
| `callClaude()` | ~1802 | Llamada a API Claude |
| `callGemini()` | ~1824 | Llamada a API Gemini |
| `callProvider()` | ~1851 | Router auto/claude/gemini |
| `buildPrompt()` | ~1870 | Construye el prompt con PDF+cert |
| `isTextLegible()` | ~1860 | Detecta PDF digital vs escaneado |
| `enrichExcel()` | ~1996 | Enriquece con datos del plan (ponente, depto...) + aplica ponenteOverrides |
| `enrichPrec()` | ~2343 | Matching con precedentes (textual estricto) |
| `autoClassify()` | ~2703 | Clasifica solicitud: sin pendientes→automático, con pendientes→comisión |
| `reanalyzeSolicitud()` | ~3336 | Re-extrae toda la solicitud con IA |
| `reanalyzeSingleAsig()` | ~3442 | Re-extrae una sola asignatura |
| `recalcularSolicitud()` | ~5294 | Recalcula sin IA (solo enrichExcel+enrichPrec), respeta bloqueadas |
| `toggleBloqueada()` | ~5275 | Candado: auto-guarda + preserva cambios pendientes del DOM |
| `detectarConflictosOrigen()` | ~4898 | Detecta orígenes usados en varios destinos |
| `renderConflictosPanel()` | ~4931 | Renderiza panel de conflictos con botones Mantener/Descartar |
| `aplicarDecisionesConflictos()` | ~5027 | Aplica decisiones del panel al Guardar (respeta bloqueadas) |
| `guardarPonente()` | ~5076 | Guarda ponente y opcionalmente aprende (actualiza TODAS las solicitudes) |
| `setClasificacionManual()` | ~4675 | Botones ⚡Auto / 👥Comisión en header de detalle |
| `selectDRDestino()` | ~2162 | Selector DR con opción ✕ quitar destino |
| `renderSolicitudes()` | ~3730 | Lista con filtros (estado/plan/gestión/convocatoria/búsqueda) + sort por columnas |
| `openSolicitudDetail()` | ~4200 | Detalle completo de una solicitud |
| `saveSolicitudDetail()` | ~4700 | Guarda cambios + aplica decisiones conflictos |
| `importFromExcel()` | ~11990 | Importar solicitud desde Excel |
| `showBatchImportModal()` | ~12040 | Importar múltiples Excel en lote |

---

## 6. Lógica de negocio clave

### 6.1 Clasificación automática (`autoClassify`)
```
- cualquier 'en_duda'          → 'en_duda'
- algún 'pendiente' o 'correo_enviado' → 'comision' (hay informes que pedir)
- todo lo demás (automatico, favorable, desfavorable, normativa, 
  transferida, no_equivalente, manual)  → 'automatico' (todo resuelto)
```
El gestor puede sobreescribir manualmente con los botones ⚡Auto / 👥Comisión.

### 6.2 Matching de precedentes (`enrichPrec`) — estricto textual
```
Para cada asignatura destino UPM:
1. Filtrar precedentes que coincidan con universidad+titulación del alumno
2. Si destino UPM está en reconocidas del precedente Y 
   origen del alumno está en asigs_origen → 'automatico'
3. Si origen aparece como 'Transferencia' en el precedente → 'desfavorable'
4. Si no aparece nada → 'pendiente'
Sin fuzzy matching: código UPM exacto o nombre exacto
```

### 6.3 Conflictos de origen
Cuando un origen se usa en ≥2 destinos activos:
- Panel "⚠ Conflictos" en pestaña del detalle
- Botones Mantener/Descartar por par (origen→destino) — no modifican estado hasta Guardar
- Caso especial: si créditos_origen = suma créditos_destino → "distribución válida"
- Las decisiones se guardan en `window._pd_${solId}` y se aplican en `saveSolicitudDetail`

### 6.4 Candado 🔒
- Auto-guarda inmediatamente (no espera "Guardar cambios")
- Protege: estado_asig, resolución, ✏️ editar, ↺ re-analizar fila
- `recalcularSolicitud` y `reanalyzeSolicitud` saltan las filas bloqueadas
- `aplicarDecisionesConflictos` respeta `sel.disabled` → no toca bloqueadas

### 6.5 Ponentes aprendidos
- Al "🧠 Guardar y aprender": guarda override en `config['ponente_overrides_v1']`
- `enrichExcel()` aplica overrides automáticamente a toda solicitud nueva
- También actualiza TODAS las solicitudes existentes en la BD al aprender

### 6.6 Declaración Responsable (DR)
- Filas con `declaracion_responsable: true` se muestran en azul
- Botón ✕ rojo visible junto al nombre para quitar destino UPM
- Selector DR incluye "✕ Sin destino (solo Dec. Resp.)" que limpia campos UPM

---

## 7. Tareas pendientes (al momento de migración)

### 7.1 Actualizar el manual
El manual `Manual_Recon_v9.5.docx` necesita:
- **Sección 2 "Arrancar el programa"**: ELIMINAR completamente los pasos del servidor Python. La app se abre con **doble clic** en el archivo HTML — no necesita servidor.
- **Añadir secciones nuevas** con lo implementado en esta sesión:
  - Candado 🔒 por asignatura (sección 7)
  - Panel de Conflictos de origen (sección 9)
  - Clasificación manual ⚡Auto / 👥Comisión (sección 6)
  - Ponentes editables y aprendibles (sección 12)
  - Botón ✕ para quitar destino en filas DR (sección 7)
  - Filtros y ordenación en lista de solicitudes (sección 5)

### 7.2 Versión en pantalla login
- Línea ~326 en `Recon_v9.html`:  
  ```html
  <h1>🔒 ReconUPM v7</h1>   ← INCORRECTO
  ```
  Cambiar a `v9.5`.

---

## 8. Bugs conocidos / resueltos en esta sesión

| Bug | Estado |
|---|---|
| TDZ `matchingTit` en enrichPrec (ReferenceError) | ✅ Resuelto |
| Buscador perdía foco al teclear | ✅ Resuelto |
| Filtro "Sin convocatoria" siempre 0 resultados | ✅ Resuelto |
| Bloqueadas sin codigo_upm se duplicaban en re-análisis | ✅ Resuelto |
| maxTokens insuficiente para Sonnet (JSON truncado) | ✅ Resuelto |
| Batch import descartaba grado corregido manualmente | ✅ Resuelto |
| aplicarDecisionesConflictos sobrescribía bloqueadas | ✅ Resuelto |
| toggleBloqueada perdía cambios pendientes | ✅ Resuelto |
| Overlay oscuro tras importar Excel | ✅ Resuelto |
| Import Excel bloqueaba el programa (Promise nunca resuelta) | ✅ Resuelto |
| Lock desaparecía al ordenar la tabla | ✅ Resuelto |
| Análisis roto por maxTokens:16000 en Haiku | ✅ Resuelto |

---

## 9. Últimos commits (rama `feat/recon-v2-foundation`)

```
33adb8d feat(v9.5): clasificación manual + criterio correcto automático/comisión
c0c8916 fix(v9.5): autoClassify — desfavorable+favorable son estados resueltos  
f6b91c9 fix(v9.5): botón ✕ visible para quitar destino en filas DR
a7156ed feat(v9.5): opción 'Sin destino' en selector DR para quitar asignatura UPM
8c0b215 feat(v9.5): guardar-y-aprender ponente actualiza todas las solicitudes
f00589b feat(v9.5): ponentes editables y aprendibles por asignatura UPM
242e19d fix(v9.5): prompt mejorado para extraer solicitudes de cualquier formato
0102aaa fix(v9.5): 3 bugs de segunda revisión — batch import, candado y conflictos
9116923 fix(v9.5): 5 bugs detectados por code review independiente
b814a8d fix(v9.5): overlay oscuro no desaparece tras importar Excel
84a9c08 fix(v9.5): importar Excel ya no bloquea el programa
dd523b5 fix(v9.5): lock persiste en sort + análisis roto por maxTokens
23af238 feat(v9.5): ordenación lista + filtros plan/gestión + lock por asignatura
f46414d feat(v9.5): panel conflictos rediseñado — decisiones independientes por par origen→destino
```

---

## 10. Instrucciones para continuar

### Para la nueva conversación, indicar:
1. El archivo de trabajo es `C:\Users\djfer\Desktop\Recon Fer\Recon v9\Recon_v9.html`
2. La app se usa con doble clic (no servidor)
3. Responder siempre en **español**
4. El git está en `C:\Users\djfer\Desktop\Recon Fer` rama `feat/recon-v2-foundation`
5. Validar siempre sintaxis con: `node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"`

### Tareas pendientes a ejecutar:
1. **Cambiar versión en login** (línea ~326): `ReconUPM v7` → `ReconUPM v9.5`
2. **Actualizar manual** `Manual_Recon_v9.5.docx`:
   - Eliminar sección "Arrancar el programa" (no hace falta servidor)
   - Añadir secciones de features nuevas de esta sesión
3. **Historial de respuesta de ponentes** — feature futura: cuando haya datos acumulados, panel en Config mostrando tasa de respuesta por ponente/asignatura

---

## 11. Configuración de claves API

- **Clave Claude:** `sk-ant-...` — se guarda en `config['apikey']`
- **Clave Gemini:** `AIzaSy...` — se guarda en `config['gemini_apikey']`
- **Proveedor por defecto:** `auto` (usa Gemini; Claude como alternativa)
- Las claves se introducen en la sección **Configuración** de la app

---

## 12. Notas de UX importantes

- **Guardar cambios**: Los cambios en estados/resoluciones de asignaturas NO se auto-guardan — requieren pulsar "Guardar cambios"
- **Excepciones que SÍ auto-guardan**: Candado 🔒, notas de gestión, estado de gestión, ponente aprendido
- **Re-análisis**: Saltan siempre las filas bloqueadas
- **Clasificación solicitud**: Auto-calculada, pero sobreescribible manualmente con ⚡Auto / 👥Comisión
- **Precedentes**: Matching textual estricto — sin fuzzy. Código exacto o nombre exacto.
