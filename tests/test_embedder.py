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
    assert sim > 0.55, f"Similitud esperada > 0.55, obtenida: {sim:.3f}"
