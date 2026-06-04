# Base de Datos Unificada de Precedentes + Visor HTML — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Construir un JSON unificado de precedentes con mapeos semánticos inferidos por IA, y un visor HTML portable (sin servidor, sin instalaciones) para consultar, validar y exportar precedentes desde y hacia cualquier dispositivo.

**Architecture:** Un script Python (`build_db.py`) fusiona los JSONs legacy, normaliza texto, calcula embeddings con `sentence-transformers` e infiere mapeos individuales origen→destino dentro de cada bloque de precedente. El resultado es `precedentes_db.json` (datos + mapeos) y `precedentes_embeddings.json` (vectores, solo para reconv11). El visor `visor_precedentes.html` carga el JSON principal, busca por texto normalizado en cliente, permite edición/validación de mapeos y exporta a Excel y Word.

**Tech Stack:** Python 3.x · sentence-transformers · pytest · HTML5/CSS3/JS vanilla · SheetJS (CDN) · docx.js (CDN) · File System Access API (con fallback descarga)

---

## Estructura de ficheros

```
[raíz del proyecto]/
├── build_db.py                          ← orquestador principal del script de construcción
├── requirements.txt                     ← dependencias Python para build_db.py
├── planes_estudio.json                  ← config: grados destino y sus asignaturas canónicas
├── precedentes_db.json                  ← BASE UNIFICADA generada (visor + reconv11)
├── precedentes_embeddings.json          ← embeddings por ID (solo reconv11)
├── visor_precedentes.html               ← visor portable completo
├── start.bat                            ← lanzador Windows (Python http.server)
├── start.sh                             ← lanzador Linux/Mac
│
├── build/                               ← módulos del script de construcción
│   ├── __init__.py
│   ├── normalizer.py                    ← normalización de texto
│   ├── embedder.py                      ← cálculo de embeddings
│   ├── mapper.py                        ← inferencia de mapeos por similitud coseno
│   └── unifier.py                       ← fusión y ensamblado del JSON final
│
├── tests/                               ← tests unitarios
│   ├── test_normalizer.py
│   ├── test_embedder.py
│   ├── test_mapper.py
│   └── test_unifier.py
│
└── Base de datos/                       ← JSONs legacy (SOLO LECTURA)
    ├── prec_05IQ.json
    ├── prec_05IR.json
    └── prec_05TI.json
```

---

## Task 1: Estructura base y configuración

**Files:**
- Create: `requirements.txt`
- Create: `planes_estudio.json`
- Create: `build/__init__.py`
- Create: `tests/` (directorio vacío con `__init__.py`)

- [ ] **Step 1: Crear requirements.txt**

```
sentence-transformers==3.0.1
numpy==1.26.4
pytest==8.2.2
```

- [ ] **Step 2: Instalar dependencias**

```bash
pip install -r requirements.txt
```

Esperar descarga del modelo (~90MB en primer uso de embedder). Verificar con:
```bash
python -c "from sentence_transformers import SentenceTransformer; print('OK')"
```
Esperado: `OK`

- [ ] **Step 3: Crear planes_estudio.json**

Este fichero define los grados destino conocidos y sus asignaturas canónicas. Es la referencia para añadir nuevos grados en el futuro.

```json
{
  "version": "1.0",
  "grados": [
    {
      "codigo": "05IQ",
      "nombre": "Grado en Ingeniería Química",
      "activo": true,
      "asignaturas": [
        {"codigo": "55001001", "nombre": "CALCULO I"},
        {"codigo": "55001002", "nombre": "ALGEBRA"},
        {"codigo": "55001003", "nombre": "FISICA GENERAL I"},
        {"codigo": "55001004", "nombre": "QUIMICA I"},
        {"codigo": "55001005", "nombre": "DIBUJO INDUSTRIAL I"},
        {"codigo": "55001006", "nombre": "FISICA GENERAL II"},
        {"codigo": "55001007", "nombre": "FUNDAMENTOS DE PROGRAMACION"},
        {"codigo": "55001008", "nombre": "CALCULO II"},
        {"codigo": "55001009", "nombre": "EXPERIMENTACION EN QUIMICA"},
        {"codigo": "55001010", "nombre": "QUIMICA II"},
        {"codigo": "55001011", "nombre": "ECUACIONES DIFERENCIALES"},
        {"codigo": "55001012", "nombre": "CALCULO III"},
        {"codigo": "55001013", "nombre": "TERMODINAMICA I"},
        {"codigo": "55001014", "nombre": "METODOS NUMERICOS"},
        {"codigo": "55001015", "nombre": "ESTADISTICA"},
        {"codigo": "55001016", "nombre": "INGENIERIA DEL MEDIO AMBIENTE"},
        {"codigo": "55001017", "nombre": "QUIMICA ORGANICA"},
        {"codigo": "55001018", "nombre": "OPERACIONES DE SEPARACION I"},
        {"codigo": "55001019", "nombre": "TERMODINAMICA II"},
        {"codigo": "55001020", "nombre": "MECANICA DE FLUIDOS"},
        {"codigo": "55001021", "nombre": "TRANSFERENCIA DE CALOR Y MATERIA"},
        {"codigo": "55001022", "nombre": "QUIMICA ANALITICA"},
        {"codigo": "55001023", "nombre": "QUIMICA ORGANICA"},
        {"codigo": "50001002", "nombre": "ALGEBRA"}
      ]
    },
    {
      "codigo": "05IR",
      "nombre": "Grado en Ingeniería en Robótica",
      "activo": true,
      "asignaturas": [
        {"codigo": "55000626", "nombre": "FISICA I"},
        {"codigo": "55000627", "nombre": "MATEMATICAS I"},
        {"codigo": "55000628", "nombre": "MATEMATICAS II"},
        {"codigo": "55000629", "nombre": "QUIMICA"},
        {"codigo": "55000630", "nombre": "CALCULO"},
        {"codigo": "55000631", "nombre": "FISICA II"},
        {"codigo": "55000632", "nombre": "ALGEBRA"},
        {"codigo": "55000633", "nombre": "FISICA II"},
        {"codigo": "55000634", "nombre": "MATEMATICAS III"},
        {"codigo": "55000635", "nombre": "DIBUJO INDUSTRIAL"},
        {"codigo": "55000636", "nombre": "EMPRESA Y SU ENTORNO"},
        {"codigo": "55000637", "nombre": "TECNOLOGIAS DE LA INFORMACION"},
        {"codigo": "55000638", "nombre": "ESTADISTICA"},
        {"codigo": "55000639", "nombre": "PROGRAMACION"},
        {"codigo": "55000640", "nombre": "ECUACIONES DIFERENCIALES"},
        {"codigo": "55000641", "nombre": "MECANICA"},
        {"codigo": "55000642", "nombre": "TERMODINAMICA"},
        {"codigo": "55000643", "nombre": "ESTADISTICA"},
        {"codigo": "55000644", "nombre": "FUNDAMENTOS DE ELECTRONICA"},
        {"codigo": "55000645", "nombre": "CALCULO NUMERICO"},
        {"codigo": "55000646", "nombre": "MECANICA DE FLUIDOS"},
        {"codigo": "55000647", "nombre": "RESISTENCIA DE MATERIALES"},
        {"codigo": "55000648", "nombre": "AUTOMATICA"},
        {"codigo": "55000649", "nombre": "ROBOTICA"},
        {"codigo": "55000650", "nombre": "VISION ARTIFICIAL"},
        {"codigo": "5000635", "nombre": "LA EMPRESA Y SU ENTORNO"}
      ]
    },
    {
      "codigo": "05TI",
      "nombre": "Grado en Ingeniería en Tecnologías Industriales",
      "activo": true,
      "asignaturas": [
        {"codigo": "55000001", "nombre": "CALCULO I"},
        {"codigo": "55000002", "nombre": "ALGEBRA"},
        {"codigo": "55000003", "nombre": "FISICA GENERAL I"},
        {"codigo": "55000004", "nombre": "QUIMICA"},
        {"codigo": "55000005", "nombre": "DIBUJO INDUSTRIAL"},
        {"codigo": "55000006", "nombre": "FISICA GENERAL II"},
        {"codigo": "55000007", "nombre": "FUNDAMENTOS DE PROGRAMACION"},
        {"codigo": "55000008", "nombre": "CALCULO II"},
        {"codigo": "55000009", "nombre": "ESTADISTICA"},
        {"codigo": "55000010", "nombre": "EMPRESA Y SU ENTORNO"},
        {"codigo": "55000011", "nombre": "FUNDAMENTOS DE ELECTRONICA"},
        {"codigo": "55000012", "nombre": "ESTADISTICA"},
        {"codigo": "55000013", "nombre": "TERMODINAMICA I"},
        {"codigo": "55000014", "nombre": "MECANICA"},
        {"codigo": "55000015", "nombre": "RESISTENCIA DE MATERIALES"},
        {"codigo": "55000016", "nombre": "CALCULO III"},
        {"codigo": "55000017", "nombre": "ECUACIONES DIFERENCIALES"},
        {"codigo": "55000018", "nombre": "INGENIERIA DEL MEDIO AMBIENTE"},
        {"codigo": "55000019", "nombre": "AUTOMATICA"},
        {"codigo": "55000020", "nombre": "MECANICA DE FLUIDOS"},
        {"codigo": "55000021", "nombre": "AMPLIACION DE CALCULO"},
        {"codigo": "50001002", "nombre": "ALGEBRA"},
        {"codigo": "53001234", "nombre": "SIDERURGIA"}
      ]
    }
  ]
}
```

- [ ] **Step 4: Crear estructura de directorios y ficheros vacíos**

```bash
mkdir -p build tests
touch build/__init__.py tests/__init__.py
```

- [ ] **Step 5: Commit**

```bash
git add requirements.txt planes_estudio.json build/__init__.py tests/__init__.py
git commit -m "chore: estructura base y configuración de planes de estudio"
```

---

## Task 2: Módulo de normalización de texto

**Files:**
- Create: `build/normalizer.py`
- Create: `tests/test_normalizer.py`

- [ ] **Step 1: Escribir el test que falla**

`tests/test_normalizer.py`:
```python
import sys, os
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from build.normalizer import normalizar, normalizar_universidad

def test_normalizar_minusculas():
    assert normalizar("CALCULO I") == "calculo i"

def test_normalizar_tildes():
    assert normalizar("ÁLGEBRA") == "algebra"
    assert normalizar("FÍSICA") == "fisica"
    assert normalizar("MATEMÁTICAS") == "matematicas"

def test_normalizar_caracteres_especiales():
    assert normalizar("CALCULO-I") == "calculo i"
    assert normalizar("FÍSICA (I)") == "fisica  i"

def test_normalizar_espacios_multiples():
    assert normalizar("FISICA  I") == "fisica i"
    assert normalizar("  CALCULO   ") == "calculo"

def test_normalizar_vacio():
    assert normalizar("") == ""
    assert normalizar(None) == ""

def test_normalizar_universidad_caracteres_europeos():
    assert normalizar("ÉCOLE POLYTECHNIQUE") == "ecole polytechnique"
    assert normalizar("UNIVERSITÄT BERLIN") == "universitat berlin"

def test_normalizar_preserva_numeros():
    assert normalizar("CALCULO III") == "calculo iii"
    assert normalizar("FISICA 2") == "fisica 2"
```

- [ ] **Step 2: Ejecutar el test — verificar que falla**

```bash
pytest tests/test_normalizer.py -v
```
Esperado: `ImportError` o `ModuleNotFoundError` — aún no existe el módulo.

- [ ] **Step 3: Implementar build/normalizer.py**

```python
"""
Normalización de texto para búsqueda difusa y comparación semántica.
Elimina tildes, convierte a minúsculas, limpia caracteres especiales.
"""
import unicodedata
import re


def normalizar(texto: str | None) -> str:
    """Normaliza texto: minúsculas, sin tildes, sin caracteres especiales."""
    if not texto:
        return ""
    # Convertir a minúsculas
    texto = texto.lower().strip()
    # Descomponer caracteres unicode (separa letra de tilde)
    texto = unicodedata.normalize('NFD', texto)
    # Eliminar marcas diacríticas (tildes, cedillas, etc.)
    texto = ''.join(c for c in texto if unicodedata.category(c) != 'Mn')
    # Reemplazar caracteres no alfanuméricos (excepto espacios) por espacio
    texto = re.sub(r'[^a-z0-9\s]', ' ', texto)
    # Colapsar espacios múltiples
    texto = re.sub(r'\s+', ' ', texto).strip()
    return texto


def normalizar_universidad(nombre: str | None) -> str:
    """Alias semántico de normalizar para nombres de universidad."""
    return normalizar(nombre)
```

- [ ] **Step 4: Ejecutar tests — verificar que pasan**

```bash
pytest tests/test_normalizer.py -v
```
Esperado: todos los tests en verde (`PASSED`).

- [ ] **Step 5: Commit**

```bash
git add build/normalizer.py tests/test_normalizer.py
git commit -m "feat: módulo de normalización de texto con tests"
```

---

## Task 3: Módulo de embeddings

**Files:**
- Create: `build/embedder.py`
- Create: `tests/test_embedder.py`

- [ ] **Step 1: Escribir el test que falla**

`tests/test_embedder.py`:
```python
import sys, os
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from build.embedder import calcular_embedding, similitud_coseno

def test_embedding_devuelve_lista_floats():
    emb = calcular_embedding("calculo diferencial")
    assert isinstance(emb, list)
    assert len(emb) == 384
    assert all(isinstance(x, float) for x in emb)

def test_embedding_normalizado():
    """El vector ya viene normalizado (norma ≈ 1.0)."""
    import math
    emb = calcular_embedding("algebra lineal")
    norma = math.sqrt(sum(x*x for x in emb))
    assert abs(norma - 1.0) < 0.001

def test_similitud_identica():
    emb = calcular_embedding("fisica general")
    assert abs(similitud_coseno(emb, emb) - 1.0) < 0.001

def test_similitud_semantica_alta():
    """Calculo y Matematicas deben ser más similares que Calculo y Quimica."""
    emb_calculo = calcular_embedding("calculo diferencial e integral")
    emb_mates   = calcular_embedding("matematicas calculo")
    emb_quimica = calcular_embedding("quimica organica")
    sim_mates   = similitud_coseno(emb_calculo, emb_mates)
    sim_quimica = similitud_coseno(emb_calculo, emb_quimica)
    assert sim_mates > sim_quimica

def test_similitud_expresion_grafica_dibujo():
    """Expresión gráfica debe ser similar a dibujo industrial."""
    emb_eg = calcular_embedding("expresion grafica")
    emb_di = calcular_embedding("dibujo industrial")
    sim = similitud_coseno(emb_eg, emb_di)
    assert sim > 0.60, f"Similitud esperada > 0.60, obtenida: {sim:.3f}"
```

- [ ] **Step 2: Ejecutar el test — verificar que falla**

```bash
pytest tests/test_embedder.py -v
```
Esperado: `ImportError` — módulo no existe aún.

- [ ] **Step 3: Implementar build/embedder.py**

```python
"""
Cálculo de embeddings semánticos usando sentence-transformers.
Modelo: paraphrase-multilingual-MiniLM-L12-v2 (soporta español, ~90MB).
Los embeddings se devuelven ya normalizados (norma = 1.0) para que
la similitud coseno sea simplemente el producto escalar.
"""
import numpy as np
from sentence_transformers import SentenceTransformer

# Modelo multilingüe, funciona bien con español y mezcla de idiomas
MODEL_NAME = 'paraphrase-multilingual-MiniLM-L12-v2'

# Singleton para no recargar el modelo en cada llamada
_model: SentenceTransformer | None = None


def _get_model() -> SentenceTransformer:
    global _model
    if _model is None:
        _model = SentenceTransformer(MODEL_NAME)
    return _model


def calcular_embedding(texto: str) -> list[float]:
    """
    Calcula el embedding de un texto.
    Devuelve lista de 384 floats, vector normalizado (norma = 1.0).
    """
    if not texto or not texto.strip():
        # Vector cero para texto vacío
        return [0.0] * 384
    model = _get_model()
    vector = model.encode(texto.strip(), normalize_embeddings=True)
    return vector.tolist()


def similitud_coseno(v1: list[float], v2: list[float]) -> float:
    """
    Calcula similitud coseno entre dos vectores normalizados.
    Como los vectores ya están normalizados, es simplemente el producto escalar.
    Devuelve valor entre -1.0 y 1.0 (en la práctica, entre 0.0 y 1.0).
    """
    a = np.array(v1, dtype=np.float32)
    b = np.array(v2, dtype=np.float32)
    return float(np.dot(a, b))
```

- [ ] **Step 4: Ejecutar tests — verificar que pasan**

```bash
pytest tests/test_embedder.py -v
```
Nota: el primer test descargará el modelo (~90MB). Los sucesivos son rápidos.
Esperado: todos los tests en verde.

- [ ] **Step 5: Commit**

```bash
git add build/embedder.py tests/test_embedder.py
git commit -m "feat: módulo de embeddings semánticos con tests"
```

---

## Task 4: Módulo de inferencia de mapeos

**Files:**
- Create: `build/mapper.py`
- Create: `tests/test_mapper.py`

- [ ] **Step 1: Escribir el test que falla**

`tests/test_mapper.py`:
```python
import sys, os
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from build.mapper import inferir_mapeos, UMBRAL_RECONOCIDA

def test_mapeo_exacto():
    """Calculo I → CALCULO I debe ser reconocida con alta confianza."""
    asigs_origen = ["CALCULO I", "ALGEBRA"]
    asigs_destino = [
        {"codigo": "55000001", "nombre": "CALCULO I"},
        {"codigo": "55000002", "nombre": "ALGEBRA"}
    ]
    mapeos = inferir_mapeos(asigs_origen, asigs_destino)
    estados = {m["asig_origen"]: m["estado"] for m in mapeos}
    assert estados["CALCULO I"] == "reconocida"
    assert estados["ALGEBRA"] == "reconocida"

def test_mapeo_sinonimos():
    """EXPRESION GRAFICA → DIBUJO INDUSTRIAL debe ser reconocida."""
    asigs_origen = ["EXPRESION GRAFICA"]
    asigs_destino = [{"codigo": "55000005", "nombre": "DIBUJO INDUSTRIAL"}]
    mapeos = inferir_mapeos(asigs_origen, asigs_destino)
    assert mapeos[0]["estado"] == "reconocida"
    assert mapeos[0]["confianza"] >= UMBRAL_RECONOCIDA

def test_sin_match_queda_transferida():
    """Asignatura sin equivalente semántico queda como transferida."""
    asigs_origen = ["HISTORIA DEL ARTE", "CALCULO I"]
    asigs_destino = [{"codigo": "55000001", "nombre": "CALCULO I"}]
    mapeos = inferir_mapeos(asigs_origen, asigs_destino)
    estados = {m["asig_origen"]: m["estado"] for m in mapeos}
    assert estados["CALCULO I"] == "reconocida"
    assert estados["HISTORIA DEL ARTE"] == "transferida"
    assert estados["HISTORIA DEL ARTE"] == "transferida"

def test_destino_no_se_reutiliza():
    """Una asig destino solo puede matchear con una asig origen."""
    asigs_origen = ["CALCULO I", "CALCULO DIFERENCIAL"]
    asigs_destino = [{"codigo": "55000001", "nombre": "CALCULO I"}]
    mapeos = inferir_mapeos(asigs_origen, asigs_destino)
    reconocidas = [m for m in mapeos if m["estado"] == "reconocida"]
    assert len(reconocidas) == 1  # solo una puede ser reconocida

def test_origen_vacio_devuelve_lista_vacia():
    mapeos = inferir_mapeos([], [{"codigo": "55000001", "nombre": "CALCULO I"}])
    assert mapeos == []

def test_destino_vacio_todo_transferido():
    asigs_origen = ["CALCULO I", "ALGEBRA"]
    mapeos = inferir_mapeos(asigs_origen, [])
    assert all(m["estado"] == "transferida" for m in mapeos)
    assert all(m["asig_destino"] is None for m in mapeos)

def test_confianza_baja_en_revisado():
    """Mapeos con confianza < 0.80 se marcan para revisar."""
    from build.mapper import UMBRAL_REVISION
    asigs_origen = ["FOTOGRAFIA INDUSTRIAL"]
    asigs_destino = [{"codigo": "55000005", "nombre": "DIBUJO INDUSTRIAL"}]
    mapeos = inferir_mapeos(asigs_origen, asigs_destino)
    m = mapeos[0]
    if m["estado"] == "reconocida" and m["confianza"] < UMBRAL_REVISION:
        assert m.get("revisar") == True
```

- [ ] **Step 2: Ejecutar el test — verificar que falla**

```bash
pytest tests/test_mapper.py -v
```
Esperado: `ImportError`.

- [ ] **Step 3: Implementar build/mapper.py**

```python
"""
Inferencia de mapeos individuales origen→destino dentro de un bloque de precedente.
Usa similitud coseno sobre embeddings semánticos para asignar cada asignatura
de origen a la asignatura de destino más parecida (si supera el umbral).
"""
from build.normalizer import normalizar
from build.embedder import calcular_embedding, similitud_coseno

# Umbral mínimo para considerar un mapeo como "reconocida"
UMBRAL_RECONOCIDA: float = 0.65

# Por debajo de este valor, el mapeo se marca "revisar = True" aunque sea reconocida
UMBRAL_REVISION: float = 0.80


def inferir_mapeos(
    asigs_origen: list[str],
    asigs_destino: list[dict]
) -> list[dict]:
    """
    Dado un bloque de precedente (lista origen, lista destino),
    infiere el mapeo individual de cada asignatura origen.

    Args:
        asigs_origen: Lista de nombres de asignaturas de la universidad de origen.
        asigs_destino: Lista de dicts {"codigo": str, "nombre": str} del grado destino.

    Returns:
        Lista de mapeos, uno por cada asignatura de origen.
        Cada mapeo: {
            asig_origen, asig_origen_norm,
            asig_destino (dict o None),
            estado ("reconocida" | "transferida"),
            tipo_mapeo ("inferido"),
            confianza (float | None),
            revisar (bool, solo si reconocida con confianza < UMBRAL_REVISION)
        }
    """
    if not asigs_origen:
        return []

    if not asigs_destino:
        return [
            {
                "asig_origen": a,
                "asig_origen_norm": normalizar(a),
                "asig_destino": None,
                "estado": "transferida",
                "tipo_mapeo": "inferido",
                "confianza": None,
            }
            for a in asigs_origen
        ]

    # Calcular embeddings para todas las asignaturas
    emb_origen = {a: calcular_embedding(normalizar(a)) for a in asigs_origen}
    emb_destino = {
        d["nombre"]: calcular_embedding(normalizar(d["nombre"]))
        for d in asigs_destino
    }

    # Construir matriz de similitudes: origen × destino
    similitudes: dict[str, dict[str, float]] = {}
    for ao in asigs_origen:
        similitudes[ao] = {}
        for ad_nombre in emb_destino:
            similitudes[ao][ad_nombre] = similitud_coseno(
                emb_origen[ao], emb_destino[ad_nombre]
            )

    # Asignación greedy óptima:
    # Ordenar todos los pares por similitud descendente y asignar sin reutilizar
    pares = sorted(
        [
            (similitudes[ao][ad], ao, ad)
            for ao in asigs_origen
            for ad in emb_destino
        ],
        reverse=True
    )

    asignados_origen: set[str] = set()
    asignados_destino: set[str] = set()
    asignaciones: dict[str, tuple[str, float]] = {}  # origen → (nombre_destino, confianza)

    for sim, ao, ad in pares:
        if ao in asignados_origen or ad in asignados_destino:
            continue
        if sim >= UMBRAL_RECONOCIDA:
            asignaciones[ao] = (ad, sim)
            asignados_origen.add(ao)
            asignados_destino.add(ad)

    # Construir lista de mapeos en el orden original de asigs_origen
    mapeos = []
    for ao in asigs_origen:
        if ao in asignaciones:
            nombre_dest, confianza = asignaciones[ao]
            dest_obj = next(d for d in asigs_destino if d["nombre"] == nombre_dest)
            mapeo: dict = {
                "asig_origen": ao,
                "asig_origen_norm": normalizar(ao),
                "asig_destino": dest_obj,
                "estado": "reconocida",
                "tipo_mapeo": "inferido",
                "confianza": round(confianza, 4),
            }
            if confianza < UMBRAL_REVISION:
                mapeo["revisar"] = True
        else:
            # Guardar la mejor similitud aunque no llegue al umbral (útil para revisión)
            mejor_sim = max(similitudes[ao].values()) if similitudes[ao] else None
            mapeo = {
                "asig_origen": ao,
                "asig_origen_norm": normalizar(ao),
                "asig_destino": None,
                "estado": "transferida",
                "tipo_mapeo": "inferido",
                "confianza": round(mejor_sim, 4) if mejor_sim is not None else None,
            }
        mapeos.append(mapeo)

    return mapeos
```

- [ ] **Step 4: Ejecutar tests — verificar que pasan**

```bash
pytest tests/test_mapper.py -v
```
Esperado: todos en verde. Si `test_mapeo_sinonimos` falla, el modelo no alcanza 0.65 para "expresion grafica" ↔ "dibujo industrial" — bajar `UMBRAL_RECONOCIDA` a 0.60 es aceptable.

- [ ] **Step 5: Commit**

```bash
git add build/mapper.py tests/test_mapper.py
git commit -m "feat: inferencia de mapeos origen→destino con umbral configurable"
```

---

## Task 5: Módulo de unificación de JSONs

**Files:**
- Create: `build/unifier.py`
- Create: `tests/test_unifier.py`

- [ ] **Step 1: Escribir el test que falla**

`tests/test_unifier.py`:
```python
import sys, os, json, tempfile, pathlib
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from build.unifier import procesar_fuente, generar_id

# Fixture mínima de un bloque de precedente
BLOQUE_MUESTRA = {
    "titulaciones": [
        {
            "universidad": "UNIVERSIDAD DE PRUEBA",
            "titulacion": "INGENIERIA DE PRUEBA",
            "asigs_reconocimiento": ["CALCULO I", "ALGEBRA", "EMPRESA"]
        }
    ],
    "reconocidas": [
        {"codigo": "55000001", "nombre": "CALCULO I"},
        {"codigo": "55000002", "nombre": "ALGEBRA"}
    ]
}

def test_generar_id_formato():
    id_ = generar_id("05TI", 42)
    assert id_ == "05TI-0042"

def test_generar_id_padding():
    assert generar_id("05IQ", 1) == "05IQ-0001"
    assert generar_id("05IR", 999) == "05IR-0999"

def test_procesar_fuente_estructura_basica():
    registros = procesar_fuente([BLOQUE_MUESTRA], "05TI", "prec_05TI.json", offset=0)
    assert len(registros) == 1
    r = registros[0]
    assert r["id"].startswith("05TI-")
    assert r["grado_destino"]["codigo"] == "05TI"
    assert r["universidad_origen"] == "UNIVERSIDAD DE PRUEBA"
    assert r["titulacion_origen"] == "INGENIERIA DE PRUEBA"
    assert r["generacion"] == "legacy"
    assert r["fuente"] == "prec_05TI.json"
    assert isinstance(r["mapeos"], list)
    assert len(r["mapeos"]) == 3  # 3 asignaturas origen

def test_procesar_fuente_campos_norm():
    registros = procesar_fuente([BLOQUE_MUESTRA], "05TI", "prec_05TI.json", offset=0)
    r = registros[0]
    assert r["universidad_origen_norm"] == "universidad de prueba"
    assert r["titulacion_origen_norm"] == "ingenieria de prueba"

def test_procesar_fuente_mapeos_estados():
    registros = procesar_fuente([BLOQUE_MUESTRA], "05TI", "prec_05TI.json", offset=0)
    mapeos = registros[0]["mapeos"]
    estados = {m["asig_origen"]: m["estado"] for m in mapeos}
    # CALCULO I y ALGEBRA deberían ser reconocidas; EMPRESA transferida
    assert estados["CALCULO I"] == "reconocida"
    assert estados["ALGEBRA"] == "reconocida"
    assert estados["EMPRESA"] == "transferida"

def test_bloque_multiples_titulaciones():
    """Un bloque con varias titulaciones genera un registro por titulación."""
    bloque_multi = {
        "titulaciones": [
            {"universidad": "UNI A", "titulacion": "GRADO A", "asigs_reconocimiento": ["CALCULO"]},
            {"universidad": "UNI B", "titulacion": "GRADO B", "asigs_reconocimiento": ["FISICA"]}
        ],
        "reconocidas": [{"codigo": "55000001", "nombre": "CALCULO I"}]
    }
    registros = procesar_fuente([bloque_multi], "05TI", "test.json", offset=0)
    assert len(registros) == 2
    universidades = {r["universidad_origen"] for r in registros}
    assert "UNI A" in universidades
    assert "UNI B" in universidades
```

- [ ] **Step 2: Ejecutar el test — verificar que falla**

```bash
pytest tests/test_unifier.py -v
```
Esperado: `ImportError`.

- [ ] **Step 3: Implementar build/unifier.py**

```python
"""
Fusión y ensamblado del JSON unificado de precedentes.
Lee los JSONs fuente, genera un registro normalizado por cada
combinación (bloque × titulación), infiere mapeos y añade embeddings.
"""
import json
import datetime
from pathlib import Path
from build.normalizer import normalizar
from build.embedder import calcular_embedding
from build.mapper import inferir_mapeos


def generar_id(codigo_grado: str, indice: int) -> str:
    """Genera ID único con padding de 4 dígitos. Ej: '05TI-0042'."""
    return f"{codigo_grado}-{indice:04d}"


def procesar_fuente(
    bloques: list[dict],
    codigo_grado: str,
    nombre_fuente: str,
    offset: int = 0
) -> list[dict]:
    """
    Procesa los bloques de un JSON fuente y devuelve registros normalizados.

    Cada bloque puede tener N titulaciones → genera N registros.
    Los mapeos se infieren con IA para cada par (titulacion, reconocidas).

    Args:
        bloques: Lista de bloques del JSON fuente.
        codigo_grado: Código del grado destino (ej: "05TI").
        nombre_fuente: Nombre del fichero fuente para trazabilidad.
        offset: Índice inicial para generación de IDs.

    Returns:
        Lista de registros del formato unificado.
    """
    registros = []
    indice = offset

    for bloque in bloques:
        titulaciones = bloque.get("titulaciones", [])
        reconocidas = bloque.get("reconocidas", [])

        for tit in titulaciones:
            universidad = tit.get("universidad", "")
            titulacion = tit.get("titulacion", "")
            asigs_origen = tit.get("asigs_reconocimiento", [])

            # Filtrar asigs_origen que sean realmente nombres (descartar códigos numéricos sueltos)
            asigs_origen_limpias = [
                a for a in asigs_origen
                if a and len(a.strip()) > 2 and not a.strip().isdigit()
            ]

            # Inferir mapeos individuales
            mapeos = inferir_mapeos(asigs_origen_limpias, reconocidas)

            # Texto semántico para embedding de titulación (usado por reconv11)
            texto_semantico = f"{universidad} {titulacion} {' '.join(asigs_origen_limpias)}"
            embedding = calcular_embedding(texto_semantico)

            registro = {
                "id": generar_id(codigo_grado, indice),
                "grado_destino": {
                    "codigo": codigo_grado,
                    # El nombre completo se llenará en build_db.py desde planes_estudio.json
                    "nombre": ""
                },
                "universidad_origen": universidad,
                "universidad_origen_norm": normalizar(universidad),
                "titulacion_origen": titulacion,
                "titulacion_origen_norm": normalizar(titulacion),
                "generacion": "legacy",
                "fuente": nombre_fuente,
                "fecha_ingesta": datetime.date.today().isoformat(),
                "origen": "manual",
                "mapeos": mapeos,
                "embedding_titulacion": embedding,
            }

            registros.append(registro)
            indice += 1

    return registros
```

- [ ] **Step 4: Ejecutar tests — verificar que pasan**

```bash
pytest tests/test_unifier.py -v
```
Esperado: todos en verde. El test de mapeos puede tardar ~10s (carga del modelo primera vez).

- [ ] **Step 5: Commit**

```bash
git add build/unifier.py tests/test_unifier.py
git commit -m "feat: módulo de unificación con inferencia de mapeos por IA"
```

---

## Task 6: Script principal build_db.py

**Files:**
- Create: `build_db.py`

- [ ] **Step 1: Implementar build_db.py**

```python
#!/usr/bin/env python3
"""
build_db.py — Construye la base de datos unificada de precedentes.

Uso:
    python build_db.py

Lee los JSONs de 'Base de datos/' y genera:
  - precedentes_db.json     (datos + mapeos, sin embeddings — para el visor)
  - precedentes_embeddings.json  (solo embeddings — para reconv11)

Al terminar, imprime un resumen de mapeos inferidos y casos a revisar.
"""
import json
import sys
from pathlib import Path
from build.unifier import procesar_fuente

# ── Configuración ────────────────────────────────────────────────────────────
CARPETA_FUENTE = Path("Base de datos")
FICHERO_PLANES = Path("planes_estudio.json")
SALIDA_DB      = Path("precedentes_db.json")
SALIDA_EMB     = Path("precedentes_embeddings.json")

FUENTES = {
    "05IQ": "prec_05IQ.json",
    "05IR": "prec_05IR.json",
    "05TI": "prec_05TI.json",
}
# ─────────────────────────────────────────────────────────────────────────────


def cargar_planes() -> dict:
    """Carga planes_estudio.json y devuelve dict {codigo: nombre_completo}."""
    with open(FICHERO_PLANES, encoding="utf-8") as f:
        data = json.load(f)
    return {g["codigo"]: g["nombre"] for g in data["grados"]}


def cargar_fuente(codigo_grado: str, nombre_fichero: str) -> list[dict]:
    ruta = CARPETA_FUENTE / nombre_fichero
    if not ruta.exists():
        print(f"  ⚠️  No encontrado: {ruta} — saltando")
        return []
    with open(ruta, encoding="utf-8", errors="replace") as f:
        return json.load(f)


def main():
    print("=" * 60)
    print("  build_db.py — Construcción de base de datos de precedentes")
    print("=" * 60)

    nombres_grados = cargar_planes()
    todos_registros: list[dict] = []
    embeddings: dict[str, list[float]] = {}

    offset_global = 0

    for codigo_grado, nombre_fichero in FUENTES.items():
        print(f"\n📂 Procesando {nombre_fichero} ({codigo_grado})...")
        bloques = cargar_fuente(codigo_grado, nombre_fichero)
        if not bloques:
            continue

        registros = procesar_fuente(
            bloques,
            codigo_grado,
            nombre_fuente=nombre_fichero,
            offset=offset_global
        )

        # Rellenar nombre completo del grado desde planes_estudio.json
        nombre_grado = nombres_grados.get(codigo_grado, codigo_grado)
        for r in registros:
            r["grado_destino"]["nombre"] = nombre_grado

        # Separar embeddings del registro principal
        for r in registros:
            embeddings[r["id"]] = r.pop("embedding_titulacion")

        todos_registros.extend(registros)
        offset_global += len(registros)

        # Estadísticas
        total_reconocidas = sum(
            1 for r in registros for m in r["mapeos"] if m["estado"] == "reconocida"
        )
        total_transferidas = sum(
            1 for r in registros for m in r["mapeos"] if m["estado"] == "transferida"
        )
        a_revisar = sum(
            1 for r in registros for m in r["mapeos"] if m.get("revisar")
        )
        print(f"  ✅ {len(registros)} registros generados")
        print(f"  📊 Mapeos: {total_reconocidas} reconocidas · {total_transferidas} transferidas")
        print(f"  ⚠️  {a_revisar} mapeos con confianza baja (para revisar)")

    # Guardar base de datos principal (sin embeddings)
    with open(SALIDA_DB, "w", encoding="utf-8") as f:
        json.dump(todos_registros, f, ensure_ascii=False, indent=2)
    print(f"\n💾 Base de datos guardada: {SALIDA_DB} ({len(todos_registros)} registros)")

    # Guardar embeddings por separado
    with open(SALIDA_EMB, "w", encoding="utf-8") as f:
        json.dump(embeddings, f, ensure_ascii=False)
    print(f"💾 Embeddings guardados: {SALIDA_EMB}")

    # Resumen global de casos a revisar
    todos_revisar = [
        {"id": r["id"], "universidad": r["universidad_origen"],
         "asig_origen": m["asig_origen"],
         "asig_destino": m["asig_destino"]["nombre"] if m["asig_destino"] else None,
         "confianza": m["confianza"]}
        for r in todos_registros
        for m in r["mapeos"]
        if m.get("revisar")
    ]

    if todos_revisar:
        print(f"\n⚠️  MAPEOS A REVISAR ({len(todos_revisar)} total):")
        for item in todos_revisar[:20]:  # Mostrar primeros 20
            print(f"  {item['id']} | {item['asig_origen']!r:35s} → "
                  f"{item['asig_destino']!r:30s} | confianza: {item['confianza']:.3f}")
        if len(todos_revisar) > 20:
            print(f"  ... y {len(todos_revisar) - 20} más. Usa el visor para revisarlos.")

    print("\n✅ Construcción completada.")


if __name__ == "__main__":
    main()
```

- [ ] **Step 2: Ejecutar el script**

```bash
python build_db.py
```

Esperar 5-15 minutos (primera ejecución: carga modelo + calcula ~9.000 embeddings).
Verificar que se crean `precedentes_db.json` y `precedentes_embeddings.json`.

- [ ] **Step 3: Verificar la salida**

```bash
python -c "
import json
db = json.load(open('precedentes_db.json', encoding='utf-8'))
print(f'Total registros: {len(db)}')
print(f'Muestra:')
import pprint
pprint.pprint(db[0], depth=3)
"
```

Verificar que el primer registro tiene: id, grado_destino, universidad_origen, mapeos con estado reconocida/transferida.

- [ ] **Step 4: Commit**

```bash
git add build_db.py
git commit -m "feat: script build_db.py — genera JSON unificado con mapeos IA"
```

---

## Task 7: Visor HTML — esqueleto y carga de datos

**Files:**
- Create: `visor_precedentes.html`

- [ ] **Step 1: Crear el esqueleto HTML con carga dual (fetch + file picker)**

`visor_precedentes.html` (sección `<head>` y estructura base):

```html
<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Visor de Precedentes — Recon</title>
<script src="https://cdn.sheetjs.com/xlsx-0.20.2/package/dist/xlsx.full.min.js"></script>
<script src="https://cdn.jsdelivr.net/npm/docx@8.5.0/build/index.min.js"></script>
<style>
  /* ── Reset y variables ── */
  *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
  :root {
    --azul:    #1e3a5f;
    --azul-l:  #2c5282;
    --verde:   #276749;
    --verde-l: #c6f6d5;
    --amarillo-l: #fefcbf;
    --rojo-l:  #fed7d7;
    --gris:    #f7fafc;
    --borde:   #e2e8f0;
    --texto:   #2d3748;
    --sombra:  0 2px 8px rgba(0,0,0,.10);
  }
  body { font-family: system-ui, sans-serif; color: var(--texto); background: var(--gris); }

  /* ── Header ── */
  header {
    background: var(--azul); color: white; padding: 1rem 2rem;
    display: flex; align-items: center; justify-content: space-between;
  }
  header h1 { font-size: 1.2rem; font-weight: 700; }
  header span { font-size: .8rem; opacity: .7; }

  /* ── Layout ── */
  .contenedor { max-width: 1400px; margin: 0 auto; padding: 1.5rem; }

  /* ── Panel carga DB ── */
  #panel-carga {
    background: white; border: 2px dashed var(--borde); border-radius: 12px;
    padding: 3rem; text-align: center; margin-bottom: 1.5rem;
  }
  #panel-carga h2 { color: var(--azul); margin-bottom: 1rem; }
  #panel-carga p  { color: #718096; margin-bottom: 1.5rem; }
  .btn-primario {
    background: var(--azul); color: white; border: none; border-radius: 8px;
    padding: .7rem 1.5rem; font-size: 1rem; cursor: pointer; margin: .3rem;
  }
  .btn-primario:hover { background: var(--azul-l); }
  .btn-secundario {
    background: white; color: var(--azul); border: 2px solid var(--azul);
    border-radius: 8px; padding: .65rem 1.4rem; font-size: 1rem; cursor: pointer; margin: .3rem;
  }

  /* ── Estadísticas DB ── */
  #stats-db {
    display: none; background: var(--azul); color: white;
    border-radius: 10px; padding: 1rem 1.5rem; margin-bottom: 1.5rem;
    display: none; gap: 2rem; align-items: center; flex-wrap: wrap;
  }
  #stats-db.visible { display: flex; }
  .stat { text-align: center; }
  .stat-num { font-size: 1.8rem; font-weight: 700; }
  .stat-lbl { font-size: .75rem; opacity: .8; }

  /* ── Panel búsqueda ── */
  #panel-busqueda {
    display: none; background: white; border-radius: 12px;
    padding: 1.5rem; box-shadow: var(--sombra); margin-bottom: 1.5rem;
  }
  #panel-busqueda.visible { display: block; }
  .tabs { display: flex; gap: 0; margin-bottom: 1.5rem; border-bottom: 2px solid var(--borde); }
  .tab {
    padding: .6rem 1.5rem; cursor: pointer; border: none; background: none;
    font-size: .95rem; color: #718096; border-bottom: 3px solid transparent; margin-bottom: -2px;
  }
  .tab.activa { color: var(--azul); border-bottom-color: var(--azul); font-weight: 600; }
  .campos { display: grid; grid-template-columns: repeat(auto-fit, minmax(250px, 1fr)); gap: 1rem; }
  .campo label { display: block; font-size: .8rem; font-weight: 600; color: #4a5568; margin-bottom: .3rem; }
  .campo input, .campo select {
    width: 100%; padding: .6rem .9rem; border: 1.5px solid var(--borde);
    border-radius: 8px; font-size: .9rem; transition: border .2s;
  }
  .campo input:focus, .campo select:focus {
    outline: none; border-color: var(--azul-l);
  }
  .acciones-busqueda {
    display: flex; gap: .75rem; align-items: center; margin-top: 1.2rem; flex-wrap: wrap;
  }

  /* ── Barra de resultados ── */
  #barra-resultados {
    display: none; background: white; border-radius: 10px;
    padding: .8rem 1.2rem; box-shadow: var(--sombra); margin-bottom: 1rem;
    display: none; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: .5rem;
  }
  #barra-resultados.visible { display: flex; }
  .info-resultados { font-size: .9rem; color: #4a5568; }
  .acciones-export { display: flex; gap: .5rem; flex-wrap: wrap; }
  .btn-export {
    padding: .45rem 1rem; border-radius: 7px; border: none; cursor: pointer;
    font-size: .85rem; font-weight: 600;
  }
  .btn-excel { background: #276749; color: white; }
  .btn-word  { background: #2b6cb0; color: white; }
  .btn-limpiar { background: #e53e3e; color: white; }
  .btn-revision { background: #d69e2e; color: white; }

  /* ── Tabla de resultados ── */
  #tabla-wrapper {
    background: white; border-radius: 12px; box-shadow: var(--sombra);
    overflow: hidden; display: none;
  }
  #tabla-wrapper.visible { display: block; }
  table { width: 100%; border-collapse: collapse; font-size: .87rem; }
  thead th {
    background: var(--azul); color: white; padding: .75rem 1rem;
    text-align: left; font-weight: 600; white-space: nowrap;
  }
  tbody tr { border-bottom: 1px solid var(--borde); }
  tbody tr:hover { background: #ebf8ff; }
  tbody td { padding: .65rem 1rem; vertical-align: top; }

  /* ── Chips de estado ── */
  .chip {
    display: inline-block; border-radius: 999px; padding: .15rem .65rem;
    font-size: .75rem; font-weight: 700; white-space: nowrap;
  }
  .chip-reconocida  { background: var(--verde-l); color: #22543d; }
  .chip-transferida { background: var(--amarillo-l); color: #744210; }
  .chip-pendiente   { background: var(--rojo-l); color: #742a2a; }
  .chip-inferido    { background: #bee3f8; color: #2a4365; font-weight: 400; font-size: .7rem; }
  .chip-validado    { background: #c6f6d5; color: #22543d; font-size: .7rem; }
  .chip-relacional  { background: #c6f6d5; color: #22543d; font-size: .7rem; }
  .chip-revisar     { background: #fbd38d; color: #7b341e; font-size: .7rem; }

  /* ── Botón detalle ── */
  .btn-detalle {
    background: none; border: 1px solid var(--borde); border-radius: 6px;
    padding: .3rem .7rem; font-size: .8rem; cursor: pointer; color: var(--azul-l);
  }
  .btn-detalle:hover { background: #ebf8ff; }

  /* ── Panel detalle ── */
  .fila-detalle td {
    background: #f0f4f8; padding: 1rem 1.5rem;
  }
  .detalle-box {
    border: 1px solid var(--borde); border-radius: 8px; background: white; padding: 1rem;
  }
  .detalle-box h4 { font-size: .85rem; font-weight: 700; color: var(--azul); margin-bottom: .6rem; }
  .mapeo-fila {
    display: flex; align-items: center; gap: .5rem; padding: .3rem 0;
    border-bottom: 1px solid var(--borde); font-size: .84rem; flex-wrap: wrap;
  }
  .mapeo-fila:last-child { border-bottom: none; }
  .mapeo-origen { font-weight: 600; min-width: 200px; }
  .mapeo-flecha { color: #718096; }
  .mapeo-destino { color: var(--verde); }
  .mapeo-confianza { color: #718096; font-size: .75rem; }

  /* ── Modo edición ── */
  .btn-editar-mapeo {
    background: none; border: 1px solid #bee3f8; border-radius: 5px;
    padding: .15rem .5rem; font-size: .75rem; cursor: pointer; color: var(--azul-l);
    display: none;
  }
  body.modo-edicion .btn-editar-mapeo { display: inline-block; }
  .edit-select {
    border: 1px solid var(--azul-l); border-radius: 5px; font-size: .8rem; padding: .2rem .4rem;
  }
  .btn-confirmar-mapeo {
    background: var(--verde); color: white; border: none; border-radius: 5px;
    padding: .2rem .6rem; font-size: .75rem; cursor: pointer;
  }
  .btn-rechazar-mapeo {
    background: #e53e3e; color: white; border: none; border-radius: 5px;
    padding: .2rem .6rem; font-size: .75rem; cursor: pointer;
  }

  /* ── Mensaje vacío ── */
  #sin-resultados {
    display: none; text-align: center; padding: 3rem;
    background: white; border-radius: 12px; box-shadow: var(--sombra);
  }
  #sin-resultados.visible { display: block; }
  #sin-resultados h3 { color: #e53e3e; margin-bottom: .5rem; }
  #sin-resultados p  { color: #718096; }

  /* ── Responsive ── */
  @media (max-width: 768px) {
    .contenedor { padding: .75rem; }
    thead { display: none; }
    tbody tr { display: block; border: 1px solid var(--borde); border-radius: 8px; margin-bottom: .75rem; }
    tbody td { display: block; text-align: right; padding: .5rem .75rem; }
    tbody td::before { content: attr(data-label); float: left; font-weight: 600; color: var(--azul); }
  }
</style>
</head>
<body>

<header>
  <h1>📋 Visor de Precedentes de Reconocimiento</h1>
  <span id="header-info">Sin base de datos cargada</span>
</header>

<div class="contenedor">

  <!-- Panel de carga de la base de datos -->
  <div id="panel-carga">
    <h2>Cargar base de datos de precedentes</h2>
    <p>Selecciona el fichero <code>precedentes_db.json</code> para comenzar</p>
    <button class="btn-primario" onclick="cargarViaFetch()">
      📡 Cargar automáticamente (servidor local)
    </button>
    <button class="btn-secundario" onclick="cargarViaFilePicker()">
      📂 Seleccionar fichero manualmente
    </button>
  </div>

  <!-- Estadísticas de la DB cargada -->
  <div id="stats-db">
    <div class="stat"><div class="stat-num" id="stat-total">0</div><div class="stat-lbl">Precedentes</div></div>
    <div class="stat"><div class="stat-num" id="stat-univs">0</div><div class="stat-lbl">Universidades</div></div>
    <div class="stat"><div class="stat-num" id="stat-reconocidas">0</div><div class="stat-lbl">Asigs reconocidas</div></div>
    <div class="stat"><div class="stat-num" id="stat-transferidas">0</div><div class="stat-lbl">Asigs transferidas</div></div>
    <div class="stat"><div class="stat-num" id="stat-revisar">0</div><div class="stat-lbl">Por revisar ⚠️</div></div>
  </div>

  <!-- Panel de búsqueda -->
  <div id="panel-busqueda">
    <div class="tabs">
      <button class="tab activa" onclick="cambiarModo('origen')">🔍 Buscar desde Origen</button>
      <button class="tab" onclick="cambiarModo('destino')">🎯 Buscar desde Destino</button>
    </div>

    <!-- Búsqueda desde origen -->
    <div id="form-origen">
      <div class="campos">
        <div class="campo">
          <label>Universidad de origen</label>
          <input type="text" id="filtro-universidad" placeholder="Ej: Ecole Polytechnique..." oninput="actualizarSugerencias(this, 'universidades')">
        </div>
        <div class="campo">
          <label>Titulación de origen</label>
          <input type="text" id="filtro-titulacion" placeholder="Ej: Ingeniería Mecánica..." oninput="actualizarSugerencias(this, 'titulaciones')">
        </div>
        <div class="campo">
          <label>Asignatura de origen</label>
          <input type="text" id="filtro-asig-origen" placeholder="Ej: Calculo, Algebra...">
        </div>
        <div class="campo">
          <label>Grado destino</label>
          <select id="filtro-grado-origen">
            <option value="">Todos</option>
          </select>
        </div>
      </div>
    </div>

    <!-- Búsqueda desde destino -->
    <div id="form-destino" style="display:none">
      <div class="campos">
        <div class="campo">
          <label>Grado destino</label>
          <select id="filtro-grado-destino" onchange="actualizarAsignaturaDestino()">
            <option value="">Todos</option>
          </select>
        </div>
        <div class="campo">
          <label>Asignatura de destino</label>
          <input type="text" id="filtro-asig-destino" placeholder="Ej: Calculo I, Fisica General...">
        </div>
        <div class="campo">
          <label>Estado</label>
          <select id="filtro-estado">
            <option value="">Todos</option>
            <option value="reconocida">✅ Reconocida</option>
            <option value="transferida">🔄 Transferida</option>
          </select>
        </div>
      </div>
    </div>

    <div class="acciones-busqueda">
      <button class="btn-primario" onclick="buscar()">🔍 Buscar</button>
      <button class="btn-secundario" onclick="limpiar()">✖ Limpiar</button>
      <label style="font-size:.85rem;color:#4a5568;cursor:pointer;margin-left:.5rem;">
        <input type="checkbox" id="chk-revision" onchange="buscar()">
        Solo mapeos a revisar ⚠️
      </label>
      <label style="font-size:.85rem;color:#4a5568;cursor:pointer;">
        <input type="checkbox" id="chk-edicion" onchange="toggleModoEdicion(this.checked)">
        ✏️ Modo revisión/edición
      </label>
    </div>
  </div>

  <!-- Barra de resultados + exportación -->
  <div id="barra-resultados">
    <div class="info-resultados">
      <span id="num-resultados">0</span> resultados
    </div>
    <div class="acciones-export">
      <button class="btn-export btn-excel" onclick="exportarExcel()">📊 Excel</button>
      <button class="btn-export btn-word"  onclick="exportarWord()">📝 Word</button>
      <button class="btn-export btn-revision" onclick="guardarCambios()" id="btn-guardar" style="display:none">💾 Guardar cambios</button>
    </div>
  </div>

  <!-- Tabla de resultados -->
  <div id="tabla-wrapper">
    <table id="tabla-resultados">
      <thead>
        <tr>
          <th>ID</th>
          <th>Grado destino</th>
          <th data-label="Universidad">Universidad origen</th>
          <th>Titulación origen</th>
          <th>Asigs. reconocidas</th>
          <th>Asigs. transferidas</th>
          <th>Detalle</th>
        </tr>
      </thead>
      <tbody id="cuerpo-tabla"></tbody>
    </table>
  </div>

  <!-- Sin resultados -->
  <div id="sin-resultados">
    <h3>⏳ Sin precedente encontrado</h3>
    <p>No hay precedentes para esta combinación. En reconv11 se activará el flujo de solicitud de informe al profesor.</p>
  </div>

</div><!-- /contenedor -->
```

- [ ] **Step 2: Añadir el bloque de JavaScript al final del HTML (antes de `</body>`)**

```html
<script>
// ════════════════════════════════════════════════════════════════
//  ESTADO GLOBAL
// ════════════════════════════════════════════════════════════════
let DB = [];              // Array de registros del JSON unificado
let RESULTADOS = [];      // Subset actual de resultados mostrados
let MODO = 'origen';      // 'origen' | 'destino'
let CAMBIOS_PENDIENTES = {}; // id → registro modificado
let FILE_HANDLE = null;   // Para File System Access API

// ════════════════════════════════════════════════════════════════
//  CARGA DE DATOS
// ════════════════════════════════════════════════════════════════

async function cargarViaFetch() {
  try {
    const resp = await fetch('precedentes_db.json');
    if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
    const datos = await resp.json();
    inicializarDB(datos);
  } catch (e) {
    alert('No se pudo cargar automáticamente (¿estás en servidor local?).\n\nUsa el botón "Seleccionar fichero".');
  }
}

async function cargarViaFilePicker() {
  try {
    // Intentar File System Access API (Chrome/Edge — permite guardar después)
    if ('showOpenFilePicker' in window) {
      const [handle] = await window.showOpenFilePicker({
        types: [{ description: 'JSON', accept: { 'application/json': ['.json'] } }]
      });
      FILE_HANDLE = handle;
      const file = await handle.getFile();
      const texto = await file.text();
      inicializarDB(JSON.parse(texto));
    } else {
      // Fallback: input file clásico
      const input = document.createElement('input');
      input.type = 'file'; input.accept = '.json';
      input.onchange = async (e) => {
        const texto = await e.target.files[0].text();
        inicializarDB(JSON.parse(texto));
      };
      input.click();
    }
  } catch (e) {
    if (e.name !== 'AbortError') alert('Error al cargar: ' + e.message);
  }
}

function inicializarDB(datos) {
  DB = datos;
  CAMBIOS_PENDIENTES = {};
  construirIndices();
  mostrarStats();
  rellenarSelectsGrado();
  document.getElementById('panel-carga').style.display = 'none';
  document.getElementById('panel-busqueda').classList.add('visible');
  document.getElementById('barra-resultados').classList.add('visible');
  document.getElementById('header-info').textContent =
    `${DB.length} precedentes cargados`;
}

// ════════════════════════════════════════════════════════════════
//  ÍNDICES EN MEMORIA
// ════════════════════════════════════════════════════════════════

let IDX = { universidades: new Set(), titulaciones: new Set(), grados: new Set() };

function construirIndices() {
  IDX.universidades.clear();
  IDX.titulaciones.clear();
  IDX.grados.clear();
  for (const r of DB) {
    IDX.universidades.add(r.universidad_origen);
    IDX.titulaciones.add(r.titulacion_origen);
    IDX.grados.add(r.grado_destino.codigo);
  }
}

function normalizar(texto) {
  if (!texto) return '';
  return texto.toLowerCase()
    .normalize('NFD').replace(/\p{Mn}/gu, '')
    .replace(/[^a-z0-9\s]/g, ' ')
    .replace(/\s+/g, ' ').trim();
}

// ════════════════════════════════════════════════════════════════
//  ESTADÍSTICAS
// ════════════════════════════════════════════════════════════════

function mostrarStats() {
  let totalRec = 0, totalTra = 0, totalRev = 0;
  for (const r of DB) {
    for (const m of r.mapeos) {
      if (m.estado === 'reconocida') totalRec++;
      else if (m.estado === 'transferida') totalTra++;
      if (m.revisar) totalRev++;
    }
  }
  document.getElementById('stat-total').textContent       = DB.length;
  document.getElementById('stat-univs').textContent       = IDX.universidades.size;
  document.getElementById('stat-reconocidas').textContent = totalRec;
  document.getElementById('stat-transferidas').textContent= totalTra;
  document.getElementById('stat-revisar').textContent     = totalRev;
  document.getElementById('stats-db').classList.add('visible');
}

// ════════════════════════════════════════════════════════════════
//  SELECTS Y AUTOCOMPLETADO
// ════════════════════════════════════════════════════════════════

function rellenarSelectsGrado() {
  const grados = [...IDX.grados].sort();
  ['filtro-grado-origen', 'filtro-grado-destino'].forEach(id => {
    const sel = document.getElementById(id);
    sel.innerHTML = '<option value="">Todos</option>';
    grados.forEach(g => {
      const r = DB.find(r => r.grado_destino.codigo === g);
      const nombre = r ? r.grado_destino.nombre : g;
      sel.innerHTML += `<option value="${g}">${g} — ${nombre}</option>`;
    });
  });
}

function actualizarSugerencias(input, tipo) {
  const q = normalizar(input.value);
  if (!q) { cerrarSugerencias(input); return; }
  const fuente = tipo === 'universidades'
    ? [...IDX.universidades]
    : [...IDX.titulaciones];
  const matches = fuente.filter(s => normalizar(s).includes(q)).slice(0, 8);
  if (!matches.length) { cerrarSugerencias(input); return; }
  let lista = document.getElementById('sug-' + input.id);
  if (!lista) {
    lista = document.createElement('ul');
    lista.id = 'sug-' + input.id;
    lista.style.cssText = 'position:absolute;background:white;border:1px solid #e2e8f0;border-radius:8px;box-shadow:0 4px 12px rgba(0,0,0,.15);z-index:999;list-style:none;padding:.3rem 0;max-height:200px;overflow-y:auto;width:' + input.offsetWidth + 'px';
    input.parentElement.style.position = 'relative';
    input.parentElement.appendChild(lista);
  }
  lista.innerHTML = matches.map(s =>
    `<li onclick="seleccionarSugerencia('${input.id}', this)"
         style="padding:.5rem .9rem;cursor:pointer;font-size:.87rem"
         onmouseover="this.style.background='#ebf8ff'"
         onmouseout="this.style.background=''">${s}</li>`
  ).join('');
}

function seleccionarSugerencia(inputId, li) {
  document.getElementById(inputId).value = li.textContent;
  cerrarSugerencias(document.getElementById(inputId));
}

function cerrarSugerencias(input) {
  const lista = document.getElementById('sug-' + input.id);
  if (lista) lista.remove();
}

document.addEventListener('click', (e) => {
  document.querySelectorAll('[id^="sug-"]').forEach(l => {
    if (!l.contains(e.target)) l.remove();
  });
});

// ════════════════════════════════════════════════════════════════
//  BÚSQUEDA
// ════════════════════════════════════════════════════════════════

function cambiarModo(modo) {
  MODO = modo;
  document.querySelectorAll('.tab').forEach((t, i) => {
    t.classList.toggle('activa', (modo === 'origen' && i === 0) || (modo === 'destino' && i === 1));
  });
  document.getElementById('form-origen').style.display  = modo === 'origen'  ? '' : 'none';
  document.getElementById('form-destino').style.display = modo === 'destino' ? '' : 'none';
}

function buscar() {
  if (!DB.length) return;
  const soloRevision = document.getElementById('chk-revision').checked;

  let resultados = DB;

  if (MODO === 'origen') {
    const qUniv   = normalizar(document.getElementById('filtro-universidad').value);
    const qTit    = normalizar(document.getElementById('filtro-titulacion').value);
    const qAsig   = normalizar(document.getElementById('filtro-asig-origen').value);
    const qGrado  = document.getElementById('filtro-grado-origen').value;

    resultados = DB.filter(r => {
      if (qGrado  && r.grado_destino.codigo !== qGrado) return false;
      if (qUniv   && !r.universidad_origen_norm.includes(qUniv)) return false;
      if (qTit    && !r.titulacion_origen_norm.includes(qTit)) return false;
      if (qAsig) {
        const tieneAsig = r.mapeos.some(m => m.asig_origen_norm && m.asig_origen_norm.includes(qAsig));
        if (!tieneAsig) return false;
      }
      if (soloRevision) {
        const tieneRevision = r.mapeos.some(m => m.revisar);
        if (!tieneRevision) return false;
      }
      return true;
    });

  } else {
    const qGrado  = document.getElementById('filtro-grado-destino').value;
    const qAsig   = normalizar(document.getElementById('filtro-asig-destino').value);
    const qEstado = document.getElementById('filtro-estado').value;

    resultados = DB.filter(r => {
      if (qGrado && r.grado_destino.codigo !== qGrado) return false;
      const mapeosFiltrados = r.mapeos.filter(m => {
        if (qAsig   && m.asig_destino && !normalizar(m.asig_destino.nombre).includes(qAsig)) return false;
        if (qEstado && m.estado !== qEstado) return false;
        if (soloRevision && !m.revisar) return false;
        if (qAsig && !m.asig_destino) return false;
        return true;
      });
      return mapeosFiltrados.length > 0;
    });
  }

  RESULTADOS = resultados;
  renderTabla(resultados);
}

function limpiar() {
  ['filtro-universidad','filtro-titulacion','filtro-asig-origen','filtro-asig-destino'].forEach(id => {
    const el = document.getElementById(id);
    if (el) el.value = '';
  });
  ['filtro-grado-origen','filtro-grado-destino','filtro-estado'].forEach(id => {
    const el = document.getElementById(id);
    if (el) el.value = '';
  });
  document.getElementById('chk-revision').checked = false;
  RESULTADOS = [];
  document.getElementById('tabla-wrapper').classList.remove('visible');
  document.getElementById('sin-resultados').classList.remove('visible');
  document.getElementById('num-resultados').textContent = '0';
}

// ════════════════════════════════════════════════════════════════
//  RENDER DE TABLA
// ════════════════════════════════════════════════════════════════

function renderTabla(resultados) {
  const cuerpo = document.getElementById('cuerpo-tabla');
  cuerpo.innerHTML = '';
  document.getElementById('num-resultados').textContent = resultados.length;

  if (!resultados.length) {
    document.getElementById('tabla-wrapper').classList.remove('visible');
    document.getElementById('sin-resultados').classList.add('visible');
    return;
  }

  document.getElementById('sin-resultados').classList.remove('visible');
  document.getElementById('tabla-wrapper').classList.add('visible');

  resultados.forEach(r => {
    const reconocidas  = r.mapeos.filter(m => m.estado === 'reconocida');
    const transferidas = r.mapeos.filter(m => m.estado === 'transferida');
    const tieneRevision = r.mapeos.some(m => m.revisar);

    const tr = document.createElement('tr');
    tr.innerHTML = `
      <td data-label="ID">
        <code style="font-size:.8rem">${r.id}</code>
        ${tieneRevision ? '<span class="chip chip-revisar">⚠️ revisar</span>' : ''}
      </td>
      <td data-label="Grado">${r.grado_destino.codigo}</td>
      <td data-label="Universidad">${r.universidad_origen}</td>
      <td data-label="Titulación">${r.titulacion_origen}</td>
      <td data-label="Reconocidas">
        ${reconocidas.slice(0,3).map(m =>
          `<span class="chip chip-reconocida">✅ ${m.asig_destino?.nombre || ''}</span> `
        ).join('')}
        ${reconocidas.length > 3 ? `<span style="font-size:.75rem;color:#718096">+${reconocidas.length-3} más</span>` : ''}
      </td>
      <td data-label="Transferidas">
        ${transferidas.length > 0
          ? `<span class="chip chip-transferida">🔄 ${transferidas.length} asig.</span>`
          : '<span style="color:#718096;font-size:.8rem">—</span>'}
      </td>
      <td data-label="Detalle">
        <button class="btn-detalle" onclick="toggleDetalle(this, '${r.id}')">▶ Ver</button>
      </td>`;
    cuerpo.appendChild(tr);
  });
}

// ════════════════════════════════════════════════════════════════
//  PANEL DETALLE
// ════════════════════════════════════════════════════════════════

function toggleDetalle(btn, id) {
  const tr = btn.closest('tr');
  const existing = tr.nextSibling;
  if (existing && existing.classList.contains('fila-detalle')) {
    existing.remove();
    btn.textContent = '▶ Ver';
    return;
  }
  btn.textContent = '▼ Cerrar';
  const r = DB.find(x => x.id === id);
  const trDetalle = document.createElement('tr');
  trDetalle.className = 'fila-detalle';
  trDetalle.innerHTML = `<td colspan="7">${renderDetalle(r)}</td>`;
  tr.insertAdjacentElement('afterend', trDetalle);
}

function renderDetalle(r) {
  const tipoChip = r.generacion === 'legacy'
    ? `<span class="chip chip-inferido">🤖 inferido</span>`
    : `<span class="chip chip-relacional">✅ relacional</span>`;

  const mapaAsigsDest = {};
  r.mapeos.forEach((m, i) => {
    if (m.asig_destino) mapaAsigsDest[m.asig_destino.codigo] = i;
  });

  const mapeos = r.mapeos.map((m, idx) => {
    const conf = m.confianza !== null && m.confianza !== undefined
      ? `<span class="mapeo-confianza">(${(m.confianza * 100).toFixed(0)}%)</span>`
      : '';
    const chipRevision = m.revisar ? '<span class="chip chip-revisar">⚠️</span>' : '';

    if (m.estado === 'reconocida') {
      return `
        <div class="mapeo-fila" data-idx="${idx}" data-id="${r.id}">
          <span class="chip chip-reconocida">✅</span>
          <span class="mapeo-origen">${m.asig_origen}</span>
          <span class="mapeo-flecha">→</span>
          <span class="mapeo-destino">${m.asig_destino?.nombre} <small style="color:#718096">[${m.asig_destino?.codigo}]</small></span>
          ${conf} ${chipRevision}
          <button class="btn-editar-mapeo" onclick="iniciarEdicion(this, '${r.id}', ${idx})">✏️ Editar</button>
        </div>`;
    } else {
      return `
        <div class="mapeo-fila" data-idx="${idx}" data-id="${r.id}">
          <span class="chip chip-transferida">🔄</span>
          <span class="mapeo-origen">${m.asig_origen}</span>
          <span class="mapeo-flecha">→</span>
          <span style="color:#718096;font-size:.85rem">transferida (sin equivalencia)</span>
          ${conf}
          <button class="btn-editar-mapeo" onclick="iniciarEdicion(this, '${r.id}', ${idx})">✏️ Editar</button>
        </div>`;
    }
  }).join('');

  return `
    <div class="detalle-box">
      <h4>📋 Precedente ${r.id} ${tipoChip}
        <small style="font-weight:400;color:#718096;margin-left:.5rem">
          Fuente: ${r.fuente} · Ingesta: ${r.fecha_ingesta}
        </small>
      </h4>
      ${mapeos}
    </div>`;
}

// ════════════════════════════════════════════════════════════════
//  MODO EDICIÓN / VALIDACIÓN
// ════════════════════════════════════════════════════════════════

function toggleModoEdicion(activo) {
  document.body.classList.toggle('modo-edicion', activo);
  document.getElementById('btn-guardar').style.display = activo ? '' : 'none';
}

function iniciarEdicion(btn, registroId, mapeoIdx) {
  const r = DB.find(x => x.id === registroId);
  const m = r.mapeos[mapeoIdx];
  const fila = btn.closest('.mapeo-fila');

  // Obtener asignaturas destino del grado correspondiente
  const asigsDest = obtenerAsigsDest(r.grado_destino.codigo);

  const opcionesSelect = asigsDest.map(a =>
    `<option value="${a.codigo}" ${m.asig_destino?.codigo === a.codigo ? 'selected' : ''}>${a.nombre} [${a.codigo}]</option>`
  ).join('');

  fila.innerHTML = `
    <span class="chip chip-reconocida">✏️</span>
    <span class="mapeo-origen">${m.asig_origen}</span>
    <span class="mapeo-flecha">→</span>
    <select class="edit-select" id="edit-select-${registroId}-${mapeoIdx}">
      <option value="">-- Transferida (sin equivalencia) --</option>
      ${opcionesSelect}
    </select>
    <button class="btn-confirmar-mapeo" onclick="confirmarEdicion('${registroId}', ${mapeoIdx})">✅ Confirmar</button>
    <button class="btn-rechazar-mapeo" onclick="cancelarEdicion('${registroId}')">✖ Cancelar</button>
  `;
}

function confirmarEdicion(registroId, mapeoIdx) {
  const r = DB.find(x => x.id === registroId);
  const m = r.mapeos[mapeoIdx];
  const select = document.getElementById(`edit-select-${registroId}-${mapeoIdx}`);
  const codigoSeleccionado = select.value;

  if (codigoSeleccionado) {
    const asigsDest = obtenerAsigsDest(r.grado_destino.codigo);
    const asig = asigsDest.find(a => a.codigo === codigoSeleccionado);
    m.asig_destino = { codigo: asig.codigo, nombre: asig.nombre };
    m.estado = 'reconocida';
  } else {
    m.asig_destino = null;
    m.estado = 'transferida';
  }

  m.tipo_mapeo = 'validado';
  m.confianza  = 1.0;
  delete m.revisar;

  CAMBIOS_PENDIENTES[registroId] = r;

  // Re-renderizar detalle
  const trDetalle = document.querySelector(`.fila-detalle td`);
  if (trDetalle) {
    const tdContenido = trDetalle.closest('tr').querySelector('td');
    if (tdContenido) tdContenido.innerHTML = renderDetalle(r);
  }

  mostrarStats();
}

function cancelarEdicion(registroId) {
  const r = DB.find(x => x.id === registroId);
  const trDetalle = document.querySelector('.fila-detalle td');
  if (trDetalle) trDetalle.innerHTML = renderDetalle(r);
}

function obtenerAsigsDest(codigoGrado) {
  // Extraer asignaturas destino únicas del grado desde la propia DB
  const mapaAsigs = {};
  DB.filter(r => r.grado_destino.codigo === codigoGrado).forEach(r => {
    r.mapeos.forEach(m => {
      if (m.asig_destino) mapaAsigs[m.asig_destino.codigo] = m.asig_destino;
    });
  });
  return Object.values(mapaAsigs).sort((a, b) => a.nombre.localeCompare(b.nombre));
}

// ════════════════════════════════════════════════════════════════
//  GUARDAR CAMBIOS
// ════════════════════════════════════════════════════════════════

async function guardarCambios() {
  if (!Object.keys(CAMBIOS_PENDIENTES).length) {
    alert('No hay cambios pendientes.');
    return;
  }

  const jsonActualizado = JSON.stringify(DB, null, 2);
  const blob = new Blob([jsonActualizado], { type: 'application/json' });

  // Intentar File System Access API primero (Chrome/Edge)
  if (FILE_HANDLE) {
    try {
      const writable = await FILE_HANDLE.createWritable();
      await writable.write(blob);
      await writable.close();
      CAMBIOS_PENDIENTES = {};
      alert('✅ Base de datos guardada correctamente.');
      return;
    } catch (e) { /* fallback */ }
  }

  // Fallback: descargar fichero
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = 'precedentes_db.json';
  a.click();
  URL.revokeObjectURL(a.href);
  CAMBIOS_PENDIENTES = {};
  alert('✅ Descargado "precedentes_db.json". Reemplaza el fichero original con este.');
}

// ════════════════════════════════════════════════════════════════
//  EXPORTACIÓN EXCEL
// ════════════════════════════════════════════════════════════════

function exportarExcel() {
  if (!RESULTADOS.length) { alert('Realiza una búsqueda primero.'); return; }

  const filas = [];
  for (const r of RESULTADOS) {
    for (const m of r.mapeos) {
      filas.push({
        'ID Precedente':       r.id,
        'Grado destino':       r.grado_destino.codigo,
        'Nombre grado':        r.grado_destino.nombre,
        'Universidad origen':  r.universidad_origen,
        'Titulación origen':   r.titulacion_origen,
        'Asignatura origen':   m.asig_origen,
        'Cód. destino':        m.asig_destino?.codigo || '',
        'Asignatura destino':  m.asig_destino?.nombre || '',
        'Estado':              m.estado,
        'Tipo mapeo':          m.tipo_mapeo,
        'Confianza (%)':       m.confianza !== null && m.confianza !== undefined
                                 ? Math.round(m.confianza * 100) : '',
        'Revisar':             m.revisar ? 'SÍ' : '',
        'Fuente':              r.fuente,
        'Fecha ingesta':       r.fecha_ingesta,
      });
    }
  }

  const ws = XLSX.utils.json_to_sheet(filas);
  // Ajustar anchos de columna
  ws['!cols'] = [
    {wch:14},{wch:12},{wch:40},{wch:40},{wch:40},
    {wch:35},{wch:12},{wch:35},{wch:12},{wch:12},{wch:14},{wch:8},{wch:20},{wch:12}
  ];
  const wb = XLSX.utils.book_new();
  XLSX.utils.book_append_sheet(wb, ws, 'Precedentes');
  XLSX.writeFile(wb, `precedentes_${new Date().toISOString().slice(0,10)}.xlsx`);
}

// ════════════════════════════════════════════════════════════════
//  EXPORTACIÓN WORD
// ════════════════════════════════════════════════════════════════

async function exportarWord() {
  if (!RESULTADOS.length) { alert('Realiza una búsqueda primero.'); return; }
  if (typeof docx === 'undefined') { alert('Librería Word no cargada. Comprueba la conexión a Internet.'); return; }

  const { Document, Paragraph, Table, TableRow, TableCell, TextRun, WidthType,
          BorderStyle, AlignmentType, HeadingLevel } = docx;

  const children = [
    new Paragraph({
      text: 'Informe de Precedentes de Reconocimiento',
      heading: HeadingLevel.HEADING_1,
    }),
    new Paragraph({
      children: [new TextRun({ text: `Fecha: ${new Date().toLocaleDateString('es-ES')}`, italics: true })],
    }),
    new Paragraph({ text: '' }),
  ];

  for (const r of RESULTADOS) {
    const reconocidas  = r.mapeos.filter(m => m.estado === 'reconocida');
    const transferidas = r.mapeos.filter(m => m.estado === 'transferida');

    children.push(
      new Paragraph({
        text: `Precedente ${r.id}`,
        heading: HeadingLevel.HEADING_2,
      }),
      new Paragraph({
        children: [
          new TextRun({ text: 'Universidad de origen: ', bold: true }),
          new TextRun(r.universidad_origen),
        ],
      }),
      new Paragraph({
        children: [
          new TextRun({ text: 'Titulación de origen: ', bold: true }),
          new TextRun(r.titulacion_origen),
        ],
      }),
      new Paragraph({
        children: [
          new TextRun({ text: 'Grado destino: ', bold: true }),
          new TextRun(`${r.grado_destino.nombre} (${r.grado_destino.codigo})`),
        ],
      }),
    );

    if (reconocidas.length) {
      children.push(
        new Paragraph({ text: 'Asignaturas reconocidas:', heading: HeadingLevel.HEADING_3 }),
        new Table({
          width: { size: 100, type: WidthType.PERCENTAGE },
          rows: [
            new TableRow({
              children: [
                new TableCell({ children: [new Paragraph({ children: [new TextRun({ text: 'Origen', bold: true })] })] }),
                new TableCell({ children: [new Paragraph({ children: [new TextRun({ text: 'Destino', bold: true })] })] }),
                new TableCell({ children: [new Paragraph({ children: [new TextRun({ text: 'Código', bold: true })] })] }),
                new TableCell({ children: [new Paragraph({ children: [new TextRun({ text: 'Tipo mapeo', bold: true })] })] }),
              ],
            }),
            ...reconocidas.map(m => new TableRow({
              children: [
                new TableCell({ children: [new Paragraph(m.asig_origen)] }),
                new TableCell({ children: [new Paragraph(m.asig_destino?.nombre || '')] }),
                new TableCell({ children: [new Paragraph(m.asig_destino?.codigo || '')] }),
                new TableCell({ children: [new Paragraph(m.tipo_mapeo || '')] }),
              ],
            })),
          ],
        }),
      );
    }

    if (transferidas.length) {
      children.push(
        new Paragraph({ text: 'Asignaturas transferidas (sin equivalencia):', heading: HeadingLevel.HEADING_3 }),
        ...transferidas.map(m => new Paragraph({
          children: [new TextRun({ text: `• ${m.asig_origen}`, color: '744210' })],
        })),
      );
    }

    children.push(new Paragraph({ text: '' }));
  }

  const doc = new Document({ sections: [{ children }] });
  const buffer = await docx.Packer.toBlob(doc);
  const a = document.createElement('a');
  a.href = URL.createObjectURL(buffer);
  a.download = `precedentes_${new Date().toISOString().slice(0,10)}.docx`;
  a.click();
  URL.revokeObjectURL(a.href);
}
</script>
</body>
</html>
```

- [ ] **Step 3: Commit**

```bash
git add visor_precedentes.html
git commit -m "feat: visor HTML completo con búsqueda dual, detalle y exportaciones"
```

---

## Task 8: Lanzadores y fichero de integración reconv11

**Files:**
- Create: `start.bat`
- Create: `start.sh`
- Create: `reconv11_api.js`

- [ ] **Step 1: Crear start.bat (Windows)**

```bat
@echo off
echo ============================================
echo  Visor de Precedentes - Recon Fer
echo ============================================
echo.

REM Verificar si Python está disponible
python --version >nul 2>&1
if errorlevel 1 (
    echo Python no encontrado. Abre visor_precedentes.html
    echo directamente en Chrome y usa "Seleccionar fichero".
    pause
    start visor_precedentes.html
    exit /b
)

REM Obtener IP local para acceso desde móvil
echo Iniciando servidor local...
for /f "tokens=2 delims=:" %%a in ('ipconfig ^| findstr /i "IPv4"') do (
    set IP=%%a
    goto :found
)
:found
set IP=%IP: =%

echo.
echo  Acceso local:  http://localhost:8080/visor_precedentes.html
echo  Acceso movil:  http://%IP%:8080/visor_precedentes.html
echo.
echo  Pulsa Ctrl+C para detener el servidor.
echo.

start "" http://localhost:8080/visor_precedentes.html
python -m http.server 8080
```

- [ ] **Step 2: Crear start.sh (Linux/Mac)**

```bash
#!/bin/bash
echo "============================================"
echo " Visor de Precedentes - Recon Fer"
echo "============================================"

IP=$(hostname -I 2>/dev/null | awk '{print $1}' || ipconfig getifaddr en0 2>/dev/null || echo "desconocida")

echo ""
echo " Acceso local:  http://localhost:8080/visor_precedentes.html"
echo " Acceso movil:  http://$IP:8080/visor_precedentes.html"
echo ""
echo " Pulsa Ctrl+C para detener el servidor."
echo ""

python3 -m http.server 8080 &
sleep 1
open http://localhost:8080/visor_precedentes.html 2>/dev/null || \
  xdg-open http://localhost:8080/visor_precedentes.html 2>/dev/null
wait
```

```bash
chmod +x start.sh
```

- [ ] **Step 3: Crear reconv11_api.js — módulo de integración**

Este fichero documenta y exporta las funciones que reconv11 necesita para leer y escribir en la base de datos. No es ejecutable por sí solo; se copia a reconv11 cuando llegue el momento.

```javascript
/**
 * reconv11_api.js
 * API de integración con la base de datos de precedentes.
 *
 * Funciones disponibles para reconv11:
 *   - buscarPrecedentes(asigOrigen, codigoGrado)  → top-5 más similares
 *   - guardarPrecedente(expediente)               → añade nuevo registro relacional
 *
 * Requiere: precedentes_db.json y precedentes_embeddings.json en la misma carpeta.
 * Para la búsqueda semántica, usa la Claude API para generar el embedding de consulta.
 */

const UMBRAL_BUSQUEDA = 0.60;

/**
 * Carga la DB y los embeddings desde fichero.
 * Llamar una vez al arrancar reconv11.
 */
async function cargarBaseDatos(rutaDB = 'precedentes_db.json', rutaEmb = 'precedentes_embeddings.json') {
  const [db, emb] = await Promise.all([
    fetch(rutaDB).then(r => r.json()),
    fetch(rutaEmb).then(r => r.json()),
  ]);
  return { db, emb };
}

/**
 * Similitud coseno entre dos vectores normalizados.
 */
function cosineSim(v1, v2) {
  let dot = 0;
  for (let i = 0; i < v1.length; i++) dot += v1[i] * v2[i];
  return dot;
}

/**
 * Genera embedding de texto usando Claude API.
 * Requiere que reconv11 tenga configurada la API key de Voyage/embeddings.
 *
 * NOTA: Anthropic recomienda Voyage AI para embeddings.
 * Endpoint: https://api.voyageai.com/v1/embeddings
 * Modelo: voyage-large-2-instruct
 */
async function generarEmbedding(texto, apiKey) {
  const resp = await fetch('https://api.voyageai.com/v1/embeddings', {
    method: 'POST',
    headers: { 'Authorization': `Bearer ${apiKey}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ input: [texto], model: 'voyage-large-2-instruct' }),
  });
  const data = await resp.json();
  return data.data[0].embedding;
}

/**
 * Busca los precedentes más relevantes para una asignatura de origen.
 *
 * @param {string} textoConsulta - Texto semántico de búsqueda (universidad + titulación + asig)
 * @param {string} codigoGrado   - Grado destino (ej: "05TI")
 * @param {Array}  db            - Base de datos cargada
 * @param {Object} emb           - Embeddings cargados {id: [...floats]}
 * @param {string} apiKey        - API key de Voyage AI
 * @returns {Array} Top-5 precedentes ordenados por similitud
 */
async function buscarPrecedentes(textoConsulta, codigoGrado, db, emb, apiKey) {
  const embConsulta = await generarEmbedding(textoConsulta, apiKey);

  return db
    .filter(r => r.grado_destino.codigo === codigoGrado)
    .map(r => ({
      ...r,
      similitud: emb[r.id] ? cosineSim(embConsulta, emb[r.id]) : 0,
    }))
    .filter(r => r.similitud >= UMBRAL_BUSQUEDA)
    .sort((a, b) => b.similitud - a.similitud)
    .slice(0, 5);
}

/**
 * Añade un nuevo precedente relacional a la base de datos.
 * Llamar al cerrar un expediente de reconocimiento en reconv11.
 *
 * @param {Object} expediente - {
 *   id: string,              // ID del expediente en reconv11
 *   grado: {codigo, nombre},
 *   universidad: string,
 *   titulacion: string,
 *   asignaturas: [{          // Una entrada por asignatura de origen
 *     nombre_origen: string,
 *     reconocida: boolean,
 *     codigo_destino?: string,
 *     nombre_destino?: string,
 *   }],
 *   textoSemantico: string,  // Para el embedding (univ + tit + asigs)
 * }
 * @param {Array}  db         - DB cargada (se modifica in-place)
 * @param {Object} emb        - Embeddings cargados (se modifica in-place)
 * @param {string} apiKey     - API key de Voyage AI
 */
async function guardarPrecedente(expediente, db, emb, apiKey) {
  const hoy = new Date().toISOString().slice(0, 10);

  // Generar ID secuencial
  const prefijo = expediente.grado.codigo;
  const ultimoIdx = db.filter(r => r.grado_destino.codigo === prefijo).length;
  const nuevoId = `${prefijo}-${String(ultimoIdx + 1).padStart(4, '0')}`;

  function normalizar(t) {
    if (!t) return '';
    return t.toLowerCase().normalize('NFD').replace(/\p{Mn}/gu, '').replace(/[^a-z0-9\s]/g, ' ').replace(/\s+/g, ' ').trim();
  }

  const registro = {
    id: nuevoId,
    grado_destino: expediente.grado,
    universidad_origen: expediente.universidad,
    universidad_origen_norm: normalizar(expediente.universidad),
    titulacion_origen: expediente.titulacion,
    titulacion_origen_norm: normalizar(expediente.titulacion),
    generacion: 'reconv11',
    fuente: `expediente-${expediente.id}`,
    fecha_ingesta: hoy,
    origen: 'reconv11',
    mapeos: expediente.asignaturas.map(a => ({
      asig_origen: a.nombre_origen,
      asig_origen_norm: normalizar(a.nombre_origen),
      asig_destino: a.reconocida
        ? { codigo: a.codigo_destino, nombre: a.nombre_destino }
        : null,
      estado: a.reconocida ? 'reconocida' : 'transferida',
      tipo_mapeo: 'relacional',
      confianza: 1.0,
    })),
  };

  // Calcular embedding y guardar
  const embedding = await generarEmbedding(expediente.textoSemantico, apiKey);
  db.push(registro);
  emb[nuevoId] = embedding;

  return { registro, nuevoId };
}

// Exportar para uso en reconv11 (módulo ES o CommonJS según contexto)
if (typeof module !== 'undefined') {
  module.exports = { cargarBaseDatos, buscarPrecedentes, guardarPrecedente };
}
```

- [ ] **Step 4: Commit**

```bash
git add start.bat start.sh reconv11_api.js
git commit -m "feat: lanzadores multiplataforma y API de integración con reconv11"
```

---

## Task 9: Prueba de extremo a extremo

- [ ] **Step 1: Ejecutar suite de tests completa**

```bash
pytest tests/ -v
```
Esperado: todos los tests en verde.

- [ ] **Step 2: Verificar que el JSON generado existe y es válido**

```bash
python -c "
import json
db = json.load(open('precedentes_db.json', encoding='utf-8'))
emb = json.load(open('precedentes_embeddings.json', encoding='utf-8'))
print(f'DB: {len(db)} registros')
print(f'Embeddings: {len(emb)} entradas')
# Verificar que todos los IDs de DB tienen embedding
ids_db  = {r['id'] for r in db}
ids_emb = set(emb.keys())
missing = ids_db - ids_emb
print(f'IDs sin embedding: {len(missing)} (debe ser 0)')
# Verificar estructura de un registro
r = db[0]
campos_req = ['id','grado_destino','universidad_origen','mapeos','generacion','fuente','fecha_ingesta']
for c in campos_req:
    assert c in r, f'Falta campo: {c}'
print('Estructura OK')
# Estadísticas de mapeos
rec = sum(1 for r in db for m in r['mapeos'] if m['estado']=='reconocida')
tra = sum(1 for r in db for m in r['mapeos'] if m['estado']=='transferida')
rev = sum(1 for r in db for m in r['mapeos'] if m.get('revisar'))
print(f'Reconocidas: {rec} | Transferidas: {tra} | A revisar: {rev}')
"
```

- [ ] **Step 3: Lanzar el visor y verificar carga**

```bash
start.bat
```

Abrir `http://localhost:8080/visor_precedentes.html`. Pulsar "Cargar automáticamente".
Verificar que aparecen las estadísticas (total precedentes, universidades, etc.).

- [ ] **Step 4: Verificar búsqueda desde origen**

Buscar universidad: "EPFL" o "LAUSANNE". Verificar que aparecen resultados con chips de estado reconocida/transferida.

- [ ] **Step 5: Verificar búsqueda desde destino**

Cambiar a pestaña "Desde destino". Seleccionar grado "05TI", buscar asignatura "CALCULO I". Verificar resultados.

- [ ] **Step 6: Verificar exportación Excel**

Con resultados en pantalla, pulsar "📊 Excel". Verificar que se descarga un `.xlsx` con las columnas correctas.

- [ ] **Step 7: Verificar modo edición**

Activar "✏️ Modo revisión/edición". Abrir detalle de un precedente. Pulsar "✏️ Editar" en un mapeo. Cambiar asignatura destino. Confirmar. Verificar que el chip cambia a ✅ relacional. Pulsar "💾 Guardar cambios".

- [ ] **Step 8: Commit final**

```bash
git add .
git commit -m "feat: base de datos unificada de precedentes v1 — build + visor + API reconv11"
```

---

## Referencia rápida

| Acción | Comando |
|--------|---------|
| Construir/reconstruir DB | `python build_db.py` |
| Ejecutar tests | `pytest tests/ -v` |
| Abrir visor (Windows) | `start.bat` |
| Abrir visor (Mac/Linux) | `./start.sh` |
| Añadir nuevo grado | Editar `planes_estudio.json` → `python build_db.py` |

## Añadir un nuevo grado destino en el futuro

1. Editar `planes_estudio.json`: añadir entrada en el array `grados` con `activo: true`
2. Colocar el JSON fuente en `Base de datos/prec_XXXX.json`
3. Añadir la entrada en `FUENTES` de `build_db.py`
4. Ejecutar `python build_db.py`
5. El visor carga el nuevo grado automáticamente al recargar la DB
