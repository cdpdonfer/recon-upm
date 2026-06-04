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
