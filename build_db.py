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
