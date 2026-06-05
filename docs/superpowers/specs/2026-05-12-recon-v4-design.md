# Recon V4 — Pipeline Kanban + Stepper guiado

**Fecha:** 2026-05-12  
**Estado:** Aprobado por usuario

---

## Contexto

V3 resuelve el problema de datos compartidos (archivo `recon-db.json` cifrado en carpeta compartida). V4 resuelve el problema de usabilidad: la interfaz de V3 es densa, tabular y reactiva. V4 es proactiva, guía al coordinador paso a paso, y pone las acciones pendientes en primer plano.

**Caso de uso principal:** el coordinador abre la app, ve de un vistazo el estado de todas las solicitudes en curso, y la app le dice exactamente qué hacer a continuación en cada una.

---

## Arquitectura

### Archivos del proyecto

```
Recon v4/
├── Recon v4.html        ← app completa (nuevo archivo)
└── recon-data.js        ← datos seed (copia del original; misma versión)
```

V4 es un archivo nuevo en una carpeta nueva. V3 (`Recon v3.html`) queda intacta y funcional.

### Herencia de V3

V4 copia y mantiene íntegramente de V3:
- **IndexedDB** con los mismos 4 stores: `solicitudes`, `precedentes_cache`, `planes_cache`, `config`
- **Cifrado AES-GCM 256-bit** (PBKDF2, 100k iter, contraseña `ETSIi`, salt `ReconUPM-v3-salt-2026`)
- **File System Access API** + fallback `<input file>` para Firefox/Safari
- **Auto-guardado** con debounce 2s + botón manual
- **Claude API**: Sonnet para extracción de PDF, generación de informes
- **recon-data.js**: 1.193 precedentes seed sin modificar
- **Compatible con `recon-db.json` de V3**: misma estructura, mismo cifrado, migración transparente

### Capa nueva en V4

CSS completamente nuevo (paleta UPM light), HTML nuevo, lógica de vistas nueva. La lógica de datos (IndexedDB helpers, crypto, File Sync) se mantiene sin cambios.

---

## Paleta de colores

| Token | Valor | Uso |
|-------|-------|-----|
| `--upm-blue` | `#1a2e6e` | Header, acentos primarios, bordes de columna |
| `--upm-blue-light` | `#f0f4ff` | Fondo general de la app |
| `--col-new` | `#2563eb` | Columna Nuevas |
| `--col-processing` | `#d97706` | Columna Procesando |
| `--col-teacher` | `#7c3aed` | Columna Con ponente |
| `--col-committee` | `#ea580c` | Columna Comisión |
| `--col-done` | `#16a34a` | Columna Resueltas |
| `--tag-auto` | `#dcfce7 / #15803d` | Badge AUTO ✓ |
| `--tag-pending` | `#fef9c3 / #854d0e` | Badge Sin resolver |

Fondo de tarjetas: `white`. Sombra: `0 1px 4px #1a2e6e20`. Bordes top de columna Kanban: color de columna.

---

## Flujo de arranque

Idéntico a V3:
1. Pantalla de contraseña (`ETSIi`)
2. Modal de archivo: **Abrir recon-db.json** / **Reconectar** / **Sin archivo**
3. App principal → Vista Kanban

---

## Vista 1 — Kanban (pantalla principal)

### Layout

```
┌─────────────────────────────────────────────────────────────┐
│  [UPM] Reconocimiento de Créditos    ✓ Guardado  💾  [≡]   │
├─────────────────────────────────────────────────────────────┤
│  [＋ Nueva solicitud]   [📊 Stats]   [⚙ Config]            │
├────────────┬────────────┬────────────┬──────────┬───────────┤
│ 🆕 Nuevas  │ ⚙️ Proces. │ 👨‍🏫 Prof. │ 🏛️ Comis.│ ✅ Resuel.│
│  (azul)    │  (ámbar)   │ (violeta)  │(naranja) │  (verde)  │
├────────────┼────────────┼────────────┼──────────┼───────────┤
│ [tarjeta]  │ [tarjeta]  │ [tarjeta]  │          │ [tarjeta] │
│ [tarjeta]  │            │ [tarjeta]  │          │ ...       │
│ ...        │            │ ⚠ tarjeta  │          │           │
└────────────┴────────────┴────────────┴──────────┴───────────┘
```

### Tarjeta Kanban

```
┌─────────────────────────────────┐
│ García López          05IQ      │  ← nombre + plan
│ 3 asignaturas                   │
│ ✓ 2 auto-resueltas              │  ← solo si hay auto-resoluciones
│ ⚠ 5 días sin movimiento         │  ← solo si > umbral configurable
└─────────────────────────────────┘
```

- Clic en tarjeta → abre Vista Detalle
- Indicador de alerta si `hoy - fechaUltimoMovimiento > alertaDias` (por defecto 7 días, configurable)
- Las tarjetas se ordenan por fecha de entrada (más antigua arriba)

### Mover entre columnas

Desde la Vista Detalle, el coordinador avanza la solicitud paso a paso. El estado Kanban se actualiza automáticamente según el paso del stepper:
- Paso 1 completado → columna **Procesando**
- Paso 3 con "Pendiente ponente" → columna **Con ponente**
- Paso 3 con "Pendiente comisión" → columna **Comisión**
- Paso 4 marcada como resuelta → columna **Resueltas**

---

## Vista 2 — Detalle de solicitud (stepper)

### Header

```
← Kanban    García López · Ing. Informática (05IQ) · Entrada: 10/05/2026
```

### Stepper de 4 pasos

```
[1 Extracción ✓] → [2 Revisión ✓] → [3 Resolución ←] → [4 Informe]
```

Los pasos completados muestran `✓`. El paso activo está resaltado con `--upm-blue`. Los pasos futuros están en gris.

---

### Paso 1 — Extracción

**Acción:** subir el PDF del expediente del alumno.

- Zona de drop (`<input type="file">` con área de arrastrar)
- Al subir: Claude (Sonnet) extrae las asignaturas → tabla editable
- La tabla muestra: `codigo_upm`, `nombre_upm`, `creditos_upm`, `tipo`, ponente, departamento, y hasta 3 asignaturas de origen con nota, créditos, año
- Botón ✏️ por fila (edición inline igual que V3-encrypted) + botón ❌ borrar + botón `＋ Añadir asignatura`
- Botón **"Confirmar extracción →"** → guarda en IndexedDB y avanza al paso 2

---

### Paso 2 — Revisión

**Acción:** verificar asignaturas y ver qué ha resuelto la app automáticamente.

La app busca precedentes exactos en `recon-data.js`:
- Criterio de match exacto: `codigo_upm` destino + universidad de origen + código asignatura de origen
- Las asignaturas con match exacto → badge `AUTO ✓` verde, resolución pre-rellenada
- Las sin match → badge `Sin resolver` naranja

El coordinador puede:
- Editar cualquier asignatura (botón ✏️ inline)
- Añadir asignaturas que no extrajo Claude
- Cambiar la resolución pre-rellenada si lo considera necesario

Botón **"Continuar a Resolución →"**

---

### Paso 3 — Resolución

**Acción:** asignar resolución definitiva a cada asignatura.

Tabla de resolución:

| Asignatura | Cr. | Origen | Resolución | Observaciones |
|------------|-----|--------|------------|---------------|
| Álgebra Lineal | 6 | UVA · Mat. I | `[RECONOCIDA ▼]` | _(auto-rellenado)_ |
| Programación I | 6 | UPF · Fund. Prog. | `[— seleccionar ▼]` | _(vacío)_ |

**Opciones del selector de resolución:**
- Reconocida
- Denegada
- Pendiente ponente _(mueve tarjeta a columna "Con ponente")_
- Pendiente comisión _(mueve tarjeta a columna "Comisión")_

**Auto-observaciones:** si hay match exacto, el campo observaciones se rellena con el texto del precedente (curso, expediente de referencia). El coordinador puede editar libremente.

**Regla crítica:** Claude **nunca sugiere resoluciones** si no hay precedente exacto. El campo queda vacío y el coordinador decide.

Botón **"Generar informe →"**

---

### Paso 4 — Informe

Dos botones de exportación:

**`🖨️ Imprimir tabla`**  
Abre ventana nueva con HTML imprimible:
- Cabecera: logo/texto UPM + ETSIi, datos del alumno, fecha
- Tabla: asignatura, créditos, universidad de origen, resolución (con color), observaciones
- Estilos `@media print` para impresión limpia

**`📋 Texto resolución (portafirmas)`**  
Genera texto de resolución administrativa numerado:
```
RESOLUCIÓN DE RECONOCIMIENTO DE CRÉDITOS
Ref: [plan]/[año]/[nº]  ·  Fecha: DD/MM/YYYY

Alumno/a: [nombre]
Plan de destino: [grado]

RESUELVO:
1. RECONOCER la asignatura [nombre] ([cr.] cr.) por superación de [origen]...
2. DENEGAR el reconocimiento de [nombre] ([cr.] cr.) por no existir precedente aplicable.
...
```
Botones: `📋 Copiar al portapapeles` y `📥 Descargar .txt`.

**`✅ Marcar como resuelta`** → mueve tarjeta a columna Resueltas, registra fecha de cierre.

---

## Vista 3 — Estadísticas

Accesible desde el botón `📊 Stats` del header.

**Métricas mostradas:**
- Total de solicitudes procesadas (por plan, por convocatoria)
- Tasa de reconocimiento global y por asignatura UPM
- Ranking: asignaturas más reconocidas / más denegadas
- Asignaturas resueltas automáticamente vs. manualmente
- Tiempo medio de resolución (días entre entrada y cierre)
- Evolución mensual (gráfico de barras sencillo con `<canvas>` nativo)

Todo calculado sobre el store `solicitudes` de IndexedDB — sin servidor, sin llamadas externas.

---

## Vista 4 — Configuración

Igual que V3:
- API key de Claude
- Grado por defecto (05IQ / 05IR / 05TI)
- Umbral de días para alerta de inactividad (por defecto: 7)
- Botón de backup (descarga `recon-db.json` sin cifrar para emergencias)

---

## Compatibilidad con V3

- Al abrir un `recon-db.json` generado por V3, V4 lo descifra y carga sin fricción
- Las solicitudes de V3 aparecen en el Kanban en la columna correspondiente a su `estado` actual
- Mapping de estados V3 → columnas V4:

| Estado V3 | Columna V4 |
|-----------|------------|
| `nueva` / sin estado | Nuevas |
| `procesando` | Procesando |
| `pendiente_ponente` | Con ponente |
| `pendiente_comision` | Comisión |
| `resuelta` | Resueltas |

---

## Limitaciones heredadas de V3

- Sin uso simultáneo (último en guardar sobreescribe)
- Firefox: sin persistencia de FileHandle
- Safari: modo fallback (input file + descarga)
- Envío de email: fuera de scope en V4
- Subida masiva de PDFs: fuera de scope en V4
