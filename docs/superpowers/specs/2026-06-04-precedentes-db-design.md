# Diseño: Base de Datos Unificada de Precedentes + Visor HTML

**Fecha:** 2026-06-04  
**Proyecto:** Recon Fer — módulo de precedentes (visor standalone → integrable en reconv11)  
**Estado:** Aprobado por usuario

---

## 1. Problema que resuelve

Los precedentes existentes (JSONs de reconv10) tienen un defecto estructural de base: relacionan un **bloque** de asignaturas de origen con un **bloque** de asignaturas reconocidas en destino, pero **no establecen qué asignatura concreta de origen corresponde a qué asignatura concreta de destino**. Además, los nombres de las asignaturas varían entre universidades ("CALCULO" puede equivaler a "MATEMATICAS I", "EXPRESION GRAFICA" a "DIBUJO INDUSTRIAL", etc.).

Este diseño resuelve ese problema usando embeddings semánticos para **inferir el mapeo individual** dentro de cada bloque de precedente, y prepara la infraestructura para que **reconv11 genere precedentes ya relacionales** (sin ese problema) en el futuro.

---

## 2. Arquitectura general

```
Base de datos/
├── prec_05IQ.json          ← fuentes legacy (solo lectura, no se modifican)
├── prec_05IR.json
├── prec_05TI.json

build_db.py                 ← script Python (se ejecuta UNA vez para construir/reconstruir)
precedentes_db.json         ← BASE UNIFICADA generada (la usan el visor y reconv11)

visor_precedentes.html      ← herramienta de consulta portable (HTML + JS puro, sin servidor)
```

**Regla fundamental:** `build_db.py` se ejecuta en máquina con Python para construir el JSON. Después, `visor_precedentes.html` + `precedentes_db.json` funcionan en cualquier dispositivo (móvil, tablet, PC) sin instalar nada.

---

## 3. Dos generaciones de precedentes

| | Generación 1 — Legacy | Generación 2 — Reconv11 |
|---|---|---|
| **Fuente** | JSONs de reconv10 | Expedientes cerrados por reconv11 |
| **Mapeo origen→destino** | Inferido por IA (embeddings) con score de confianza | Explícito y relacional (confianza = 1.0) |
| **Estado asignaturas** | Deducido por similitud semántica | Definido en el expediente |
| **Calidad** | Alta, con margen de revisión | Perfecta por diseño |
| **Indicador en visor** | 🤖 `inferido` | ✅ `relacional` |

Con el tiempo, la base migra naturalmente hacia la Generación 2. Los precedentes legacy se validan conforme se usan en reconv11.

---

## 4. Estructura del JSON unificado

Cada entrada en `precedentes_db.json`:

```json
{
  "id": "05TI-0042",
  "grado_destino": {
    "codigo": "05TI",
    "nombre": "Grado en Ingeniería en Tecnologías Industriales"
  },
  "universidad_origen": "ÉCOLE POLYTECHNIQUE FÉDÉRALE DE LAUSANNE",
  "universidad_origen_norm": "ecole polytechnique federale de lausanne",
  "titulacion_origen": "INGENIERIA MECANICA",
  "titulacion_origen_norm": "ingenieria mecanica",
  "generacion": "legacy",
  "fuente": "prec_05TI.json",
  "fecha_ingesta": "2026-06-04",
  "mapeos": [
    {
      "asig_origen": "CALCULO",
      "asig_origen_norm": "calculo",
      "asig_destino": {
        "codigo": "55000001",
        "nombre": "CALCULO I"
      },
      "estado": "reconocida",
      "tipo_mapeo": "inferido",
      "confianza": 0.97
    },
    {
      "asig_origen": "EXPRESION GRAFICA",
      "asig_origen_norm": "expresion grafica",
      "asig_destino": {
        "codigo": "55000005",
        "nombre": "DIBUJO INDUSTRIAL"
      },
      "estado": "reconocida",
      "tipo_mapeo": "inferido",
      "confianza": 0.89
    },
    {
      "asig_origen": "ALGEBRA",
      "asig_origen_norm": "algebra",
      "asig_destino": null,
      "estado": "transferida",
      "tipo_mapeo": "inferido",
      "confianza": null
    }
  ],
  "embedding_titulacion": [0.023, -0.847, 0.312]
}
```

### Estados de asignatura

| Estado | Significado | Gestión en reconv11 |
|--------|-------------|---------------------|
| ✅ `reconocida` | Hay precedente favorable con equivalencia a asignatura destino | Resolución directa favorable |
| 🔄 `transferida` | Hay precedente pero sin equivalencia (cursada, no reconocida) | Migra a Excel como "transferida", sin reconocimiento |
| ⏳ `pendiente` | No existe precedente: nunca se ha solicitado antes | Activa flujo de solicitud de informe al profesor |

**Nota:** `pendiente` no se almacena en el JSON (es la ausencia de precedente). Reconv11 lo determina cuando la búsqueda no devuelve resultados.

---

## 5. Script de construcción (`build_db.py`)

**Pasos que ejecuta:**

1. **Carga** los JSONs fuente de `Base de datos/`
2. **Normaliza** texto: minúsculas, sin tildes, sin caracteres especiales
3. **Calcula embeddings** de cada asignatura origen y destino usando `sentence-transformers` (modelo `paraphrase-multilingual-MiniLM-L12-v2`, gratuito y local, soporta español)
4. **Infiere mapeos** dentro de cada bloque de precedente: para cada asignatura origen, busca la asignatura destino más similar por coseno dentro del mismo bloque. Si similitud > umbral (0.65) → `reconocida`; si no hay match → `transferida`
5. **Calcula embedding de titulación** (concatenación de asignaturas origen) para búsqueda semántica desde reconv11
6. **Escribe** `precedentes_db.json` con toda la información enriquecida
7. **Imprime resumen** de mapeos inferidos y casos de baja confianza para revisión humana

**Umbral de confianza configurable** en cabecera del script. Los mapeos con confianza entre 0.65 y 0.75 se marcan como "revisar" en el JSON para validación posterior.

---

## 6. Visor HTML (`visor_precedentes.html`)

### 6.1 Búsqueda en dos sentidos

**Desde origen** (¿qué se le reconoce a este alumno?):
- Filtro universidad origen (autocompletado)
- Filtro titulación origen (depende de universidad)
- Filtro asignatura origen (búsqueda difusa sobre `_norm`)

**Desde destino** (¿qué precedentes hay para esta asignatura de mi grado?):
- Filtro grado destino (05IQ / 05IR / 05TI)
- Filtro asignatura destino (autocompletado por código o nombre)
- Resultado: todos los precedentes donde esa asignatura fue reconocida

### 6.2 Tabla de resultados

Columnas: ID · Universidad origen · Titulación · Asigs. reconocidas · Estado · Confianza · Tipo mapeo

Cada fila tiene botón **▶ Ver detalle** que despliega inline:
- Todas las asignaturas del bloque (reconocidas y transferidas)
- Fecha de ingesta y fuente
- Indicador 🤖 inferido / ✅ relacional
- Mapeos de baja confianza destacados para revisión

### 6.3 Indicadores visuales de estado

- 🟢 `reconocida` — verde
- 🟡 `transferida` — amarillo
- 🔴 `pendiente` — rojo (cuando la búsqueda no devuelve resultados)
- 🤖 inferido con % confianza
- ✅ relacional (reconv11)

### 6.4 Exportaciones

**Excel (SheetJS, CDN):**
- Una fila por mapeo
- Columnas: ID, grado destino, universidad origen, titulación origen, asig. origen, cód. destino, asig. destino, estado, confianza, tipo mapeo, fecha ingesta
- Facilita filtrado y análisis masivo

**Word (docx.js, CDN):**
- Formato de informe de resolución
- Cabecera + tabla de reconocimientos
- Para cada asignatura reconocida: "Fundamento: Precedente [ID] — [Universidad] / [Titulación]"
- Lista de asignaturas de origen que motivaron el reconocimiento
- Apto para adjuntar a expediente

Ambas exportaciones aplican solo a los resultados actualmente filtrados.

---

## 7. Integración futura con reconv11

### 7.1 Lectura (búsqueda semántica)

```javascript
// reconv11 busca el precedente más relevante para una asignatura nueva
async function buscarPrecedente(asigOrigen, gradoDestino) {
  const embeddingConsulta = await generarEmbedding(asigOrigen); // Claude API
  const db = await cargarDB(); // precedentes_db.json
  return db
    .filter(p => p.grado_destino.codigo === gradoDestino)
    .map(p => ({ ...p, similitud: cosineSim(embeddingConsulta, p.embedding_titulacion) }))
    .sort((a, b) => b.similitud - a.similitud)
    .slice(0, 5); // top 5 precedentes más similares
}
```

### 7.2 Escritura (nuevo precedente relacional)

```javascript
// reconv11 añade un nuevo precedente al cerrar un expediente
async function guardarPrecedente(expediente) {
  const db = await leerDB();
  const nuevoRegistro = {
    id: generarId(expediente.grado),
    grado_destino: expediente.grado,
    universidad_origen: expediente.universidad,
    universidad_origen_norm: normalizar(expediente.universidad),
    titulacion_origen: expediente.titulacion,
    titulacion_origen_norm: normalizar(expediente.titulacion),
    generacion: "reconv11",
    fuente: `expediente-${expediente.id}`,
    fecha_ingesta: hoy(),
    mapeos: expediente.asignaturas.map(a => ({
      asig_origen: a.nombre_origen,
      asig_origen_norm: normalizar(a.nombre_origen),
      asig_destino: a.reconocida ? { codigo: a.codigo_destino, nombre: a.nombre_destino } : null,
      estado: a.reconocida ? "reconocida" : "transferida",
      tipo_mapeo: "relacional",
      confianza: 1.0
    })),
    embedding_titulacion: await generarEmbedding(expediente.texto_semantico)
  };
  db.push(nuevoRegistro);
  await escribirDB(db);
}
```

### 7.3 Integración visual

El visor se integra en reconv11 como:
- **Pestaña "Precedentes"** con iframe apuntando a `visor_precedentes.html`
- O como **módulo importado** reusando las funciones de búsqueda directamente

---

## 8. Ficheros a crear

| Fichero | Descripción |
|---------|-------------|
| `build_db.py` | Script Python de construcción (ejecutar una vez) |
| `precedentes_db.json` | Base unificada generada |
| `visor_precedentes.html` | Visor HTML portable completo |

---

## 9. Dependencias en tiempo de uso

| Componente | Dependencia | Cómo |
|------------|-------------|------|
| Visor HTML | SheetJS | CDN (sin instalar) |
| Visor HTML | docx.js | CDN (sin instalar) |
| Build script | Python 3.x + sentence-transformers | Solo en máquina de construcción |
| Reconv11 escritura | Claude API (ya disponible) | Para generar embeddings de nuevos registros |

**El visor final funciona en cualquier dispositivo con navegador, sin instalar nada.**
