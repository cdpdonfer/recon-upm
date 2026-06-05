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
