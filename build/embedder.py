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
