"""
Genera recon-data.js a partir de los PDFs de precedentes de UPM.
Uso: python build_prec_data.py
"""

import re, json, gzip, base64, sys, textwrap
import pdfplumber

# ── Rutas ────────────────────────────────────────────────────────────────────
PDF_FILES = {
    '05IQ': r'C:\Users\djfer\Downloads\05IQ-precedentes-ABRIL-2026-1.pdf',
    '05IR': r'C:\Users\djfer\Downloads\05IR-precedentes-ABRIL-2026-1.pdf',
    '05TI': r'C:\Users\djfer\Downloads\05TI-precedentes-ABRIL-2026-1.pdf',
}
OUTPUT_JS  = r'C:\Users\djfer\Desktop\Recon Fer\recon-data.js'

# ── Encoding fix ──────────────────────────────────────────────────────────────
def fix(text):
    """Los PDFs de UPM usan Latin-1; pdfplumber devuelve str con bytes latin-1."""
    try:
        return text.encode('latin-1').decode('utf-8')
    except Exception:
        try:
            return text.encode('latin-1', errors='replace').decode('latin-1')
        except Exception:
            return text

# ── Parser ────────────────────────────────────────────────────────────────────
SECTION_RE = re.compile(
    r'^(ASIGNATURAS ORIGEN|ASIGNATURAS OBLIGATORIAS RECONOCIDAS|OTROS REQUISITOS|'
    r'ASIGNATURAS RECONOCIDAS|REQUISITOS ADICIONALES)$'
)
UPM_CODE_RE = re.compile(r'^(\d{7,8})\s+(.+?)\s*\((?:B[áa]sica|Obligatoria|Optativa|Libre|Troncal)[^)]*\)\s*$')
ORIG_SUBJ_RE = re.compile(r'^(.+?)\s+\((Reconocimiento|Transferencia|Pendiente)\)\s*$')
NUM_RE       = re.compile(r'Reconocimiento N[úu]mero:\s*(\d+)')
NTIT_RE      = re.compile(r'N[úu]mero Titulaciones Origen:\s*(\d+)')
CURSO_RE     = re.compile(r'Curso Acad[eé]mico:\s*(\d{4}-\d{2})')
HEADER_RE    = re.compile(
    r'RECONOCIMIENTO DE CR[ÉE]DITOS\s*\n?\s*05[A-Z]+\s+GRADO EN [^\n]*\n?',
    re.IGNORECASE
)


def parse_inst_line(raw):
    """Parse '(UNIV - ESCUELA - TITULACION)' handling nested parens and wraps."""
    # Strip outer parens (may be incomplete if multi-line — caller handles that)
    s = raw.strip()
    if s.startswith('('):
        s = s[1:]
    if s.endswith(')'):
        s = s[:-1]
    parts = [p.strip() for p in re.split(r'\s+-\s+', s)]
    if len(parts) >= 3:
        return parts[0], parts[-1]          # universidad, titulacion
    elif len(parts) == 2:
        return parts[0], parts[1]
    elif len(parts) == 1 and parts[0]:
        return parts[0], ''
    return '', ''


def parse_pdf(path, grado_code):
    pages_text = []
    with pdfplumber.open(path) as pdf:
        print(f'  {grado_code}: {len(pdf.pages)} páginas', flush=True)
        for page in pdf.pages:
            t = page.extract_text() or ''
            pages_text.append(fix(t))

    full = '\n'.join(pages_text)

    # Eliminar cabeceras repetidas
    full = HEADER_RE.sub('', full)

    # Dividir en bloques de precedente
    chunks = re.split(r'(?=Reconocimiento N[úu]mero:\s*\d)', full)

    records = []
    for chunk in chunks:
        chunk = chunk.strip()
        if not chunk:
            continue

        m = NUM_RE.match(chunk)
        if not m:
            continue
        numero = m.group(1)

        m_c  = CURSO_RE.search(chunk)
        curso = m_c.group(1) if m_c else ''

        m_n  = NTIT_RE.search(chunk)
        n_tit = int(m_n.group(1)) if m_n else 1

        no_procede = bool(re.search(r'NO PROCEDE RECONOCER', chunk))

        # ── Parsear línea a línea ─────────────────────────────────────────────
        titulaciones = []
        reconocidas  = []

        section = None          # 'origen' | 'reconocidas' | 'otros'
        inst_buf = ''           # buffer para inst multi-línea
        cur_inst = None         # {'universidad': ..., 'titulacion': ..., 'asigs': []}
        inst_depth = 0          # contador de paréntesis para multi-línea

        def flush_inst():
            nonlocal cur_inst
            if cur_inst:
                titulaciones.append({
                    'universidad':  cur_inst['universidad'],
                    'titulacion':   cur_inst['titulacion'],
                    'asigs_origen': cur_inst['asigs'],
                })
                cur_inst = None

        lines = chunk.split('\n')
        for raw_line in lines:
            line = raw_line.strip()
            if not line:
                continue

            # ── Gestión de inst multi-línea ──────────────────────────────────
            if inst_depth > 0:
                inst_buf += ' ' + line
                inst_depth += line.count('(') - line.count(')')
                if inst_depth <= 0:
                    # Línea cerrada
                    flush_inst()
                    u, t2 = parse_inst_line(inst_buf)
                    cur_inst = {'universidad': u, 'titulacion': t2, 'asigs': []}
                    inst_buf = ''
                    inst_depth = 0
                continue

            # ── Cabeceras de sección ─────────────────────────────────────────
            if SECTION_RE.match(line):
                if line in ('ASIGNATURAS OBLIGATORIAS RECONOCIDAS', 'ASIGNATURAS RECONOCIDAS'):
                    flush_inst()
                    section = 'reconocidas'
                elif line == 'ASIGNATURAS ORIGEN':
                    flush_inst()
                    section = 'origen'
                elif line in ('OTROS REQUISITOS', 'REQUISITOS ADICIONALES'):
                    flush_inst()
                    section = 'otros'
                continue

            # ── Metadatos del precedente (skip) ──────────────────────────────
            if re.match(r'Reconocimiento N', line): continue
            if re.match(r'N[úu]mero Titulaciones', line): continue
            if re.match(r'Curso Acad', line): continue
            if re.match(r'^\d{4}-\d{2}$', line): continue
            if re.match(r'^\d{1,3}$', line): continue

            # ── Línea de institución (empieza con '(') ────────────────────────
            if line.startswith('(') and ' - ' in line and section in ('origen', None):
                depth = line.count('(') - line.count(')')
                if depth <= 0:
                    # Línea completa
                    flush_inst()
                    u, t2 = parse_inst_line(line)
                    cur_inst = {'universidad': u, 'titulacion': t2, 'asigs': []}
                else:
                    # Multi-línea: esperar cierre
                    flush_inst()
                    inst_buf   = line
                    inst_depth = depth
                continue

            # ── Asignatura reconocida (con código UPM) ────────────────────────
            if section == 'reconocidas':
                m_upm = UPM_CODE_RE.match(line)
                if m_upm:
                    reconocidas.append({
                        'codigo': m_upm.group(1),
                        'nombre': m_upm.group(2).strip(),
                    })
                continue

            # ── Asignatura de origen (del alumno) ────────────────────────────
            if cur_inst and section in ('origen', None):
                m_orig = ORIG_SUBJ_RE.match(line)
                if m_orig:
                    cur_inst['asigs'].append({'nombre': m_orig.group(1).strip(), 'tipo': m_orig.group(2)})

        flush_inst()

        records.append({
            'numero':      numero,
            'curso':       curso,
            'titulaciones': titulaciones,
            'reconocidas': reconocidas,
        })

    records.sort(key=lambda r: int(r['numero']))
    print(f'    -> {len(records)} precedentes', flush=True)
    return records


# ── Main ──────────────────────────────────────────────────────────────────────
def main():
    print('Extrayendo precedentes de PDFs…')
    data = {}
    for grado, path in PDF_FILES.items():
        data[grado] = parse_pdf(path, grado)

    # Verificación rápida
    for grado, recs in data.items():
        nums = [r['numero'] for r in recs]
        print(f'  {grado}: nums {nums[:5]}…{nums[-5:]}')
        # Mostrar un ejemplo con reconocidas
        sample = next((r for r in recs if r['reconocidas']), None)
        if sample:
            print(f'    ejemplo #{sample["numero"]}: '
                  f'{len(sample["reconocidas"])} reconocidas, '
                  f'{len(sample["titulaciones"])} instituciones')
            for t in sample['titulaciones']:
                print(f'      univ={t["universidad"][:50]}')
                print(f'      tit ={t["titulacion"][:50]}')

    # Comprimir a gzip+b64
    raw = json.dumps(data, ensure_ascii=False, separators=(',', ':'))
    compressed = gzip.compress(raw.encode('utf-8'), compresslevel=9)
    b64 = base64.b64encode(compressed).decode('ascii')

    print(f'\nJSON: {len(raw):,} bytes -> gzip+b64: {len(b64):,} chars')

    # Leer recon-data.js actual para conservar EXCEL_*_B64
    with open(OUTPUT_JS, 'r', encoding='utf-8') as f:
        original = f.read()

    # Reemplazar las tres variables PREC_PDF_XX (sin _B64 — así se llaman en recon-data.js)
    # Todas apuntan al mismo blob combinado de los tres grados
    new_content = re.sub(
        r'(const PREC_PDF_(?:IQ|IR|TI)\s*=\s*")([^"]+)(")',
        lambda m: m.group(1) + b64 + m.group(3),
        original
    )

    if new_content == original:
        print('ADVERTENCIA: no se encontraron variables PREC_PDF_IQ/IR/TI en recon-data.js')
        new_content = original.rstrip() + f'\nconst PREC_PDF_IQ = "{b64}";\n'
        new_content += f'const PREC_PDF_IR = "{b64}";\n'
        new_content += f'const PREC_PDF_TI = "{b64}";\n'

    with open(OUTPUT_JS, 'w', encoding='utf-8') as f:
        f.write(new_content)

    print(f'[OK] recon-data.js actualizado ({len(new_content):,} bytes)')
    print(f'  Total precedentes: IQ={len(data["05IQ"])} IR={len(data["05IR"])} TI={len(data["05TI"])}')


if __name__ == '__main__':
    main()
