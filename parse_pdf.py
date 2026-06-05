#!/usr/bin/env python3
"""
parse_pdf.py — Extrae todos los precedentes de los PDFs oficiales de la escuela
y regenera la base de datos unificada.

Fuente:
  Base de datos/05TI-prec-ABRIL2026.pdf
  Base de datos/05IR-prec-ABRIL2026.pdf
  Base de datos/05IQ-prec-ABRIL2026.pdf

Uso:
  python parse_pdf.py

Genera precedentes_db.json y precedentes_embeddings.json desde cero.
"""
import json
import re
import sys
import datetime
from pathlib import Path

try:
    import pdfplumber
except ImportError:
    print("Instalando pdfplumber...")
    import subprocess
    subprocess.check_call([sys.executable, "-m", "pip", "install", "pdfplumber", "-q"])
    import pdfplumber

from build.normalizer import normalizar
from build.embedder import calcular_embedding
from build.mapper import inferir_mapeos

# ── Configuración ─────────────────────────────────────────────────────────────
PDFS = {
    "05TI": Path("Base de datos/05TI-prec-ABRIL2026.pdf"),
    "05IQ": Path("Base de datos/05IQ-prec-ABRIL2026.pdf"),
    "05IR": Path("Base de datos/05IR-prec-ABRIL2026.pdf"),
}
FICHERO_PLANES = Path("planes_estudio.json")
SALIDA_DB      = Path("precedentes_db.json")
SALIDA_EMB     = Path("precedentes_embeddings.json")

NOMBRES_GRADO = {
    "05TI": "Grado en Ingeniería en Tecnologías Industriales",
    "05IR": "Grado en Ingeniería en Robótica",
    "05IQ": "Grado en Ingeniería Química",
}

# ── Extracción del texto del PDF ───────────────────────────────────────────────

def extraer_texto_pdf(ruta_pdf: Path) -> str:
    """Extrae todo el texto del PDF concatenando todas las páginas."""
    partes = []
    with pdfplumber.open(str(ruta_pdf)) as pdf:
        total = len(pdf.pages)
        print(f"  Páginas: {total}")
        for i, page in enumerate(pdf.pages):
            if i % 100 == 0:
                print(f"  Leyendo página {i+1}/{total}...", end="\r")
            texto = page.extract_text()
            if texto:
                partes.append(texto)
    print()
    return "\n".join(partes)


# ── Parser de registros ────────────────────────────────────────────────────────

# Separador de registros: "Reconocimiento Número: N" (con o sin tildes, variantes)
RE_NUM = re.compile(
    r'Reconocimiento\s+N[úu]mero\s*:?\s*(\d+)',
    re.IGNORECASE
)

RE_CURSO = re.compile(
    r'Curso\s+Acad[eé]mico\s*:?\s*(\d{4}-\d{2,4})',
    re.IGNORECASE
)

# Titulación origen: (INSTITUCIÓN - UNIVERSIDAD - TITULACIÓN) — puede ocupar varias líneas
RE_TITULO_ORIGEN = re.compile(
    r'\(([^)]{5,})\)',
    re.DOTALL
)

# Asignatura de origen con tipo: "NOMBRE ASIGNATURA (Reconocimiento|Transferencia)"
RE_ASIG_ORIGEN = re.compile(
    r'^(.{3,}?)\s+\((Reconocimiento|Transferencia)\)\s*$',
    re.MULTILINE | re.IGNORECASE
)

# Inicio de sección reconocidas/transferidas
RE_SEC_RECONOCIDAS = re.compile(
    r'ASIGNATURAS\s+OBLIGATORIAS\s+RECONOCIDAS',
    re.IGNORECASE
)
RE_SEC_OPTATIVAS_REC = re.compile(
    r'ASIGNATURAS\s+OPTATIVAS\s+RECONOCIDAS',
    re.IGNORECASE
)
RE_SEC_TRANSFERIDAS = re.compile(
    r'ASIGNATURAS\s+(?:OBLIGATORIAS\s+)?TRANSFERIDAS',
    re.IGNORECASE
)
RE_SEC_OTROS = re.compile(
    r'OTROS\s+REQUISITOS',
    re.IGNORECASE
)
RE_SEC_ORIGEN = re.compile(
    r'ASIGNATURAS\s+OR[IÍ]GEN',
    re.IGNORECASE
)

# Asignatura reconocida/transferida: "55000001 CALCULO I (Básica-Curso 1)"
RE_ASIG_DEST = re.compile(
    r'^(\d{5,8})\s+(.+?)\s+\([^)]+\)\s*$',
    re.MULTILINE
)

# También sin tipo entre paréntesis: "55000001 CALCULO I"
RE_ASIG_DEST_SIMPLE = re.compile(
    r'^(\d{5,8})\s+([A-ZÁÉÍÓÚÜÑ][A-ZÁÉÍÓÚÜÑa-záéíóúüñ0-9\s\-\.,:]+)$',
    re.MULTILINE
)


def _parsear_header_tit(lineas_header: list[str]) -> tuple[str, str, str]:
    """
    Extrae universidad, centro y titulación del encabezado de una titulación.

    Formato del PDF: (UNIVERSIDAD - CENTRO/ESCUELA - TITULACIÓN)
      - P0: Universidad o institución principal (siempre la más amplia)
      - P1: Centro, escuela o campus específico
      - P2+: Titulación / grado

    Devuelve: (universidad, centro, titulacion)
    """
    texto = ' '.join(lineas_header).strip().strip('()')
    partes = [p.strip() for p in texto.split(' - ')]
    if len(partes) >= 3:
        universidad = partes[0]
        centro      = partes[1]
        titulacion  = ' - '.join(partes[2:])
    elif len(partes) == 2:
        universidad = partes[0]
        centro      = partes[0]   # mismo valor: no hay distinción
        titulacion  = partes[1]
    else:
        universidad = texto
        centro      = texto
        titulacion  = ''
    return universidad.strip(), centro.strip(), titulacion.strip()


def parsear_bloque_origen(texto_origen: str) -> list[dict]:
    """
    Extrae las titulaciones de origen línea a línea (robusto ante paréntesis anidados).
    Devuelve lista de { universidad, titulacion, asigs_origen: [{nombre, tipo}] }
    """
    lineas = [l.strip() for l in texto_origen.split('\n') if l.strip()]
    titulaciones = []
    header_actual: list[str] = []
    asigs_actuales: list[dict] = []

    def guardar_titulacion():
        if not header_actual:
            return
        univ, centro, tit = _parsear_header_tit(header_actual)
        if univ:
            titulaciones.append({
                "universidad":  univ.strip(),
                "centro":       centro.strip(),
                "titulacion":   tit.strip(),
                "asigs_origen": list(asigs_actuales),
            })

    for linea in lineas:
        m = RE_ASIG_ORIGEN.match(linea)
        if m:
            # Es una asignatura de origen
            nombre = m.group(1).strip()
            tipo   = m.group(2).strip().lower()
            if len(nombre) > 2:
                asigs_actuales.append({"nombre": nombre, "tipo": tipo})
        else:
            # Es parte del encabezado de titulación
            # Si ya teníamos asignaturas acumuladas → es una nueva titulación
            if asigs_actuales:
                guardar_titulacion()
                header_actual = []
                asigs_actuales = []
            header_actual.append(linea)

    # Guardar la última titulación
    guardar_titulacion()
    return titulaciones


def parsear_asigs_destino(texto_seccion: str) -> list[dict]:
    """Extrae asignaturas destino con código y nombre."""
    asigs = []
    vistos = set()
    for m in RE_ASIG_DEST.finditer(texto_seccion):
        codigo = m.group(1).strip()
        nombre = m.group(2).strip()
        if codigo not in vistos and len(nombre) > 1:
            vistos.add(codigo)
            asigs.append({"codigo": codigo, "nombre": nombre})
    # Fallback: sin paréntesis de tipo
    if not asigs:
        for m in RE_ASIG_DEST_SIMPLE.finditer(texto_seccion):
            codigo = m.group(1).strip()
            nombre = m.group(2).strip()
            if codigo not in vistos and len(nombre) > 1:
                vistos.add(codigo)
                asigs.append({"codigo": codigo, "nombre": nombre})
    return asigs


def parsear_texto(texto_completo: str, codigo_grado: str) -> list[dict]:
    """
    Parsea el texto completo de un PDF y devuelve lista de registros.
    """
    # Dividir por número de reconocimiento
    posiciones = [(m.start(), int(m.group(1))) for m in RE_NUM.finditer(texto_completo)]

    if not posiciones:
        print("  ⚠️  No se encontraron registros con el patrón 'Reconocimiento Número'")
        return []

    registros_raw = []
    for i, (pos, num) in enumerate(posiciones):
        fin = posiciones[i+1][0] if i+1 < len(posiciones) else len(texto_completo)
        bloque = texto_completo[pos:fin]
        registros_raw.append((num, bloque))

    print(f"  Registros encontrados: {len(registros_raw)}")
    registros = []

    for num, bloque in registros_raw:
        # Curso académico
        m_curso = RE_CURSO.search(bloque)
        curso = m_curso.group(1) if m_curso else ""

        # Localizar secciones
        m_origen     = RE_SEC_ORIGEN.search(bloque)
        m_oblig_rec  = RE_SEC_RECONOCIDAS.search(bloque)
        m_opt_rec    = RE_SEC_OPTATIVAS_REC.search(bloque)
        m_transferid = RE_SEC_TRANSFERIDAS.search(bloque)
        m_otros      = RE_SEC_OTROS.search(bloque)

        if not m_origen or not m_oblig_rec:
            continue  # bloque incompleto

        # Texto de la sección origen
        inicio_origen = m_origen.end()
        fin_origen    = m_oblig_rec.start()
        texto_origen  = bloque[inicio_origen:fin_origen]

        # Texto de las secciones de reconocidas (obligatorias + optativas)
        inicio_rec = m_oblig_rec.end()
        # Fin: transferidas, otros requisitos, o siguiente reconocimiento
        candidatos_fin = [
            m_transferid.start() if m_transferid else None,
            m_otros.start() if m_otros else None,
            len(bloque),
        ]
        fin_rec = min(c for c in candidatos_fin if c is not None)

        texto_reconocidas = bloque[inicio_rec:fin_rec]

        # Añadir optativas reconocidas si existen
        if m_opt_rec and m_opt_rec.start() < fin_rec:
            # ya incluidas en el rango
            pass

        # Asignaturas destino reconocidas
        asigs_destino = parsear_asigs_destino(texto_reconocidas)

        # Asignaturas destino transferidas (si hay sección)
        asigs_transferidas = []
        if m_transferid:
            inicio_tra = m_transferid.end()
            fin_tra    = m_otros.start() if m_otros else len(bloque)
            texto_transferidas = bloque[inicio_tra:fin_tra]
            asigs_transferidas = parsear_asigs_destino(texto_transferidas)

        # Titulaciones origen
        titulaciones = parsear_bloque_origen(texto_origen)

        registros.append({
            "num": num,
            "curso": curso,
            "titulaciones": titulaciones,
            "reconocidas":  asigs_destino,
            "transferidas": asigs_transferidas,
        })

    return registros


# ── Construcción de registros unificados ──────────────────────────────────────

def construir_registros(registros_raw: list[dict], codigo_grado: str, offset: int) -> tuple[list[dict], dict]:
    """
    Convierte registros parseados al formato unificado con mapeos e embeddings.
    Devuelve (lista_registros_sin_embedding, dict_embeddings).
    """
    nombre_grado = NOMBRES_GRADO.get(codigo_grado, codigo_grado)
    hoy = datetime.date.today().isoformat()
    registros = []
    embeddings = {}
    indice = offset

    total = sum(len(r["titulaciones"]) for r in registros_raw)
    procesados = 0

    for raw in registros_raw:
        num       = raw["num"]
        curso     = raw["curso"]
        reconocidas  = raw["reconocidas"]
        transferidas = raw["transferidas"]

        for tit in raw["titulaciones"]:
            universidad = tit["universidad"]
            centro      = tit.get("centro", universidad)
            titulacion  = tit["titulacion"]
            asigs_info  = tit["asigs_origen"]  # [{nombre, tipo}]

            # Separar las asigs de origen por tipo declarado en el PDF
            asigs_rec_nombres  = [a["nombre"] for a in asigs_info if a["tipo"] == "reconocimiento"]
            asigs_tra_nombres  = [a["nombre"] for a in asigs_info if a["tipo"] == "transferencia"]
            todas_asigs_orig   = [a["nombre"] for a in asigs_info]

            # Construir mapeos: para reconocidas, usar el mapper IA
            # Para transferidas declaradas explícitamente, marcarlas directamente
            mapeos_reconocidas = inferir_mapeos(asigs_rec_nombres, reconocidas)

            # Las transferidas declaradas en el PDF → estado transferida directo
            mapeos_transferidas_orig = [
                {
                    "asig_origen":      a,
                    "asig_origen_norm": normalizar(a),
                    "asig_destino":     None,
                    "estado":           "transferida",
                    "tipo_mapeo":       "inferido",
                    "confianza":        None,
                }
                for a in asigs_tra_nombres
            ]

            # Las asigs de destino transferidas del PDF como registros adicionales
            mapeos_destino_transferidas = [
                {
                    "asig_origen":      None,
                    "asig_origen_norm": None,
                    "asig_destino":     d,
                    "estado":           "transferida",
                    "tipo_mapeo":       "inferido",
                    "confianza":        None,
                }
                for d in transferidas
            ]

            todos_mapeos = mapeos_reconocidas + mapeos_transferidas_orig + mapeos_destino_transferidas

            # Embedding de titulación
            texto_sem = f"{universidad} {titulacion} {' '.join(todas_asigs_orig)}"
            embedding = calcular_embedding(texto_sem)

            rec_id = f"{codigo_grado}-{indice:04d}"
            registro = {
                "id":                    rec_id,
                "num_reconocimiento":    num,
                "curso_academico":       curso,
                "grado_destino":         {"codigo": codigo_grado, "nombre": nombre_grado},
                "universidad_origen":    universidad,
                "universidad_origen_norm": normalizar(universidad),
                "centro_origen":         centro,
                "centro_origen_norm":    normalizar(centro),
                "titulacion_origen":     titulacion,
                "titulacion_origen_norm": normalizar(titulacion),
                "generacion":            "legacy",
                "fuente":                f"{codigo_grado}-prec-ABRIL2026.pdf",
                "fecha_ingesta":         hoy,
                "origen":                "pdf",
                "mapeos":                todos_mapeos,
            }

            registros.append(registro)
            embeddings[rec_id] = embedding
            indice += 1
            procesados += 1

            if procesados % 50 == 0:
                print(f"  Construyendo embeddings: {procesados}/{total}...", end="\r")

    print()
    return registros, embeddings


# ── Main ───────────────────────────────────────────────────────────────────────

def main():
    print("=" * 62)
    print("  parse_pdf.py — Construcción DB desde PDFs oficiales")
    print("=" * 62)

    todos_registros = []
    todos_embeddings = {}
    offset = 0

    for codigo_grado, ruta_pdf in PDFS.items():
        print(f"\n📄 Procesando {ruta_pdf.name} ({codigo_grado})...")

        if not ruta_pdf.exists():
            print(f"  ⚠️  Fichero no encontrado: {ruta_pdf}")
            continue

        print(f"  Extrayendo texto del PDF...")
        texto = extraer_texto_pdf(ruta_pdf)
        print(f"  Texto extraído: {len(texto):,} caracteres")

        registros_raw = parsear_texto(texto, codigo_grado)
        if not registros_raw:
            print(f"  ⚠️  No se extrajeron registros de {ruta_pdf.name}")
            continue

        print(f"  Construyendo registros con embeddings...")
        registros, embeddings = construir_registros(registros_raw, codigo_grado, offset)

        # Estadísticas
        total_rec = sum(1 for r in registros for m in r["mapeos"] if m["estado"] == "reconocida")
        total_tra = sum(1 for r in registros for m in r["mapeos"] if m["estado"] == "transferida")
        total_rev = sum(1 for r in registros for m in r["mapeos"] if m.get("revisar"))
        univs     = len(set(r["universidad_origen"] for r in registros))

        print(f"  ✅ {len(registros)} registros | {univs} universidades")
        print(f"  📊 {total_rec} reconocidas · {total_tra} transferidas · {total_rev} a revisar")

        todos_registros.extend(registros)
        todos_embeddings.update(embeddings)
        offset += len(registros)

    if not todos_registros:
        print("\n❌ No se generaron registros. Revisa los PDFs.")
        return

    # Guardar JSON principal (sin embeddings)
    with open(SALIDA_DB, "w", encoding="utf-8") as f:
        json.dump(todos_registros, f, ensure_ascii=False, indent=2)
    print(f"\n💾 Base de datos: {SALIDA_DB} ({len(todos_registros)} registros)")

    # Guardar embeddings
    with open(SALIDA_EMB, "w", encoding="utf-8") as f:
        json.dump(todos_embeddings, f, ensure_ascii=False)
    print(f"💾 Embeddings: {SALIDA_EMB} ({len(todos_embeddings)} entradas)")

    # Resumen global
    grados = {}
    for r in todos_registros:
        g = r["grado_destino"]["codigo"]
        grados[g] = grados.get(g, 0) + 1
    print(f"\n📊 Por grado: {grados}")

    total_rev = sum(1 for r in todos_registros for m in r["mapeos"] if m.get("revisar"))
    print(f"⚠️  Mapeos a revisar: {total_rev}")
    print("\n✅ Listo. Recarga el visor para ver los nuevos datos.")


if __name__ == "__main__":
    main()
