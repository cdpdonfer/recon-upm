/**
 * reconv11_api.js
 * API de integración con la base de datos de precedentes para reconv11.
 *
 * Funciones disponibles:
 *   - cargarBaseDatos(rutaDB, rutaEmb)   → {db, emb}
 *   - buscarPrecedentes(texto, grado, db, emb, apiKey) → top-5 más similares
 *   - guardarPrecedente(expediente, db, emb, apiKey)   → añade registro relacional
 *
 * Requiere: precedentes_db.json y precedentes_embeddings.json en la ruta indicada.
 * Usa Voyage AI para embeddings (recomendado por Anthropic):
 *   https://api.voyageai.com/v1/embeddings
 *   Modelo: voyage-large-2-instruct
 */

const UMBRAL_BUSQUEDA = 0.60;
const VOYAGE_MODEL = 'voyage-large-2-instruct';

/**
 * Carga la DB y los embeddings desde fichero.
 * Llamar una vez al arrancar reconv11.
 *
 * @param {string} rutaDB  - Ruta a precedentes_db.json
 * @param {string} rutaEmb - Ruta a precedentes_embeddings.json
 * @returns {{ db: Array, emb: Object }}
 */
async function cargarBaseDatos(rutaDB = 'precedentes_db.json', rutaEmb = 'precedentes_embeddings.json') {
  const [db, emb] = await Promise.all([
    fetch(rutaDB).then(r => { if (!r.ok) throw new Error('No se pudo cargar ' + rutaDB); return r.json(); }),
    fetch(rutaEmb).then(r => { if (!r.ok) throw new Error('No se pudo cargar ' + rutaEmb); return r.json(); }),
  ]);
  return { db, emb };
}

/**
 * Similitud coseno entre dos vectores normalizados.
 * Como los vectores están normalizados (norma=1), es el producto escalar.
 *
 * @param {number[]} v1
 * @param {number[]} v2
 * @returns {number} Similitud entre -1.0 y 1.0
 */
function cosineSim(v1, v2) {
  let dot = 0;
  for (let i = 0; i < v1.length; i++) dot += v1[i] * v2[i];
  return dot;
}

/**
 * Genera embedding usando Voyage AI (recomendado por Anthropic para embeddings).
 *
 * @param {string} texto  - Texto a vectorizar
 * @param {string} apiKey - API key de Voyage AI
 * @returns {number[]} Vector de embedding
 */
async function generarEmbedding(texto, apiKey) {
  const resp = await fetch('https://api.voyageai.com/v1/embeddings', {
    method: 'POST',
    headers: {
      'Authorization': `Bearer ${apiKey}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      input: [texto],
      model: VOYAGE_MODEL,
    }),
  });
  if (!resp.ok) {
    const err = await resp.text();
    throw new Error(`Voyage AI error ${resp.status}: ${err}`);
  }
  const data = await resp.json();
  return data.data[0].embedding;
}

/**
 * Busca los precedentes más relevantes para una consulta semántica.
 *
 * @param {string} textoConsulta - Texto de búsqueda (univ + titulación + asig)
 * @param {string} codigoGrado   - Grado destino (ej: "05TI")
 * @param {Array}  db            - Base de datos cargada
 * @param {Object} emb           - Embeddings cargados {id: number[]}
 * @param {string} apiKey        - API key de Voyage AI
 * @returns {Array} Top-5 precedentes ordenados por similitud (con campo .similitud)
 */
async function buscarPrecedentes(textoConsulta, codigoGrado, db, emb, apiKey) {
  const embConsulta = await generarEmbedding(textoConsulta, apiKey);
  return db
    .filter(r => r.grado_destino.codigo === codigoGrado)
    .map(r => ({ ...r, similitud: emb[r.id] ? cosineSim(embConsulta, emb[r.id]) : 0 }))
    .filter(r => r.similitud >= UMBRAL_BUSQUEDA)
    .sort((a, b) => b.similitud - a.similitud)
    .slice(0, 5);
}

/**
 * Normaliza texto (equivalente a build/normalizer.py).
 * Minúsculas, sin tildes, sin caracteres especiales.
 *
 * @param {string|null} t
 * @returns {string}
 */
function _normalizar(t) {
  if (!t) return '';
  return t.toLowerCase()
    .normalize('NFD').replace(/\p{Mn}/gu, '')
    .replace(/[^a-z0-9\s]/g, ' ')
    .replace(/\s+/g, ' ').trim();
}

/**
 * Genera un ID único para un nuevo precedente.
 *
 * @param {string} codigoGrado - Ej: "05TI"
 * @param {Array}  db          - DB actual (para contar registros del grado)
 * @returns {string} Ej: "05TI-1393"
 */
function _generarId(codigoGrado, db) {
  const count = db.filter(r => r.grado_destino.codigo === codigoGrado).length;
  return `${codigoGrado}-${String(count + 1).padStart(4, '0')}`;
}

/**
 * Añade un nuevo precedente relacional a la base de datos.
 * Llamar al cerrar un expediente de reconocimiento en reconv11.
 *
 * El registro generado tiene generacion="reconv11", tipo_mapeo="relacional",
 * confianza=1.0 — máxima calidad, sin ambigüedad.
 *
 * @param {Object} expediente - {
 *   id: string,              // ID del expediente en reconv11
 *   grado: {codigo, nombre},
 *   universidad: string,
 *   titulacion: string,
 *   asignaturas: [{
 *     nombre_origen: string,
 *     reconocida: boolean,
 *     codigo_destino?: string,  // solo si reconocida=true
 *     nombre_destino?: string,  // solo si reconocida=true
 *   }],
 *   textoSemantico: string,  // Para el embedding: univ + titulación + asigs
 * }
 * @param {Array}  db    - DB cargada (se modifica in-place)
 * @param {Object} emb   - Embeddings cargados (se modifica in-place)
 * @param {string} apiKey - API key de Voyage AI
 * @returns {{ registro: Object, nuevoId: string }}
 */
async function guardarPrecedente(expediente, db, emb, apiKey) {
  const hoy = new Date().toISOString().slice(0, 10);
  const nuevoId = _generarId(expediente.grado.codigo, db);

  const registro = {
    id: nuevoId,
    grado_destino: expediente.grado,
    universidad_origen: expediente.universidad,
    universidad_origen_norm: _normalizar(expediente.universidad),
    titulacion_origen: expediente.titulacion,
    titulacion_origen_norm: _normalizar(expediente.titulacion),
    generacion: 'reconv11',
    fuente: `expediente-${expediente.id}`,
    fecha_ingesta: hoy,
    origen: 'reconv11',
    mapeos: expediente.asignaturas.map(a => ({
      asig_origen: a.nombre_origen,
      asig_origen_norm: _normalizar(a.nombre_origen),
      asig_destino: a.reconocida
        ? { codigo: a.codigo_destino, nombre: a.nombre_destino }
        : null,
      estado: a.reconocida ? 'reconocida' : 'transferida',
      tipo_mapeo: 'relacional',
      confianza: 1.0,
    })),
  };

  const embedding = await generarEmbedding(expediente.textoSemantico, apiKey);

  db.push(registro);
  emb[nuevoId] = embedding;

  return { registro, nuevoId };
}

// ── Export ────────────────────────────────────────────────────────────────────
// Compatible con ES modules y CommonJS
if (typeof module !== 'undefined' && module.exports) {
  module.exports = { cargarBaseDatos, buscarPrecedentes, guardarPrecedente, cosineSim };
}
// Para uso como ES module: import { buscarPrecedentes, guardarPrecedente } from './reconv11_api.js'
