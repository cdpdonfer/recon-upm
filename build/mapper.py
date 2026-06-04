"""
Inferencia de mapeos individuales origen→destino dentro de un bloque de precedente.
Usa similitud coseno sobre embeddings semánticos para asignar cada asignatura
de origen a la asignatura de destino más parecida (si supera el umbral).
"""
from build.normalizer import normalizar
from build.embedder import calcular_embedding, similitud_coseno

# Umbral mínimo para considerar un mapeo como "reconocida"
UMBRAL_RECONOCIDA: float = 0.60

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
    # KEY: use codigo as key to avoid duplicate nombre issues
    emb_destino_by_codigo = {
        d["codigo"]: (d, calcular_embedding(normalizar(d["nombre"])))
        for d in asigs_destino
    }

    # Construir matriz de similitudes: origen × destino (by codigo)
    similitudes: dict[str, dict[str, float]] = {}
    for ao in asigs_origen:
        similitudes[ao] = {}
        for cod, (dest_obj, emb_dest) in emb_destino_by_codigo.items():
            similitudes[ao][cod] = similitud_coseno(emb_origen[ao], emb_dest)

    # Asignación greedy óptima:
    # Ordenar todos los pares por similitud descendente y asignar sin reutilizar
    pares = sorted(
        [
            (similitudes[ao][cod], ao, cod)
            for ao in asigs_origen
            for cod in emb_destino_by_codigo
        ],
        reverse=True
    )

    asignados_origen: set[str] = set()
    asignados_destino: set[str] = set()
    asignaciones: dict[str, tuple[str, float]] = {}  # origen → (codigo_destino, confianza)

    for sim, ao, cod in pares:
        if ao in asignados_origen or cod in asignados_destino:
            continue
        if sim >= UMBRAL_RECONOCIDA:
            asignaciones[ao] = (cod, sim)
            asignados_origen.add(ao)
            asignados_destino.add(cod)

    # Construir lista de mapeos en el orden original de asigs_origen
    mapeos = []
    for ao in asigs_origen:
        if ao in asignaciones:
            cod_dest, confianza = asignaciones[ao]
            dest_obj, _ = emb_destino_by_codigo[cod_dest]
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
            if similitudes[ao]:
                mejor_sim = max(similitudes[ao].values())
            else:
                mejor_sim = None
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
