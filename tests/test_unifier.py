import sys, os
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
