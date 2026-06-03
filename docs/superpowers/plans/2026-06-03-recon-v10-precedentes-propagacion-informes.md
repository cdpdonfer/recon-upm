# ReconUPM v10 — Precedentes, Propagación e Informes — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Corregir la lógica de matching de precedentes, añadir propagación de resoluciones bloqueadas con confirmación humana, y mejorar la gestión de informes de ponentes.

**Architecture:** Single HTML file (`Recon v9/Recon_v9.html`, ~12.300 líneas, Vanilla JS). El fix de datos toca `build_prec_data.py` → regenera `recon-data.js`. Los cambios JS se insertan en el HTML existente en secciones bien delimitadas. No hay tests automáticos: se valida con `node -e "..."` (sintaxis) y manual.

**Tech Stack:** Vanilla HTML/CSS/JS, IndexedDB, Python 3 (pdfplumber para regenerar datos), sin npm ni framework.

---

## Archivo de trabajo

- `Recon v9/Recon_v9.html` — archivo principal (todas las tareas JS/HTML)
- `build_prec_data.py` — pipeline de datos (Tarea 1)
- `recon-data.js` — generado por el script Python (Tarea 1)

## Comando de validación de sintaxis (usar tras cada tarea)

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Scripts:N Errores:0`

---

## Task 1: Fix pipeline de datos — `build_prec_data.py`

**Files:**
- Modify: `build_prec_data.py:184` (append con tipo)
- Modify: `build_prec_data.py:112` (campo asigs_origen)
- Regenerate: `recon-data.js` (ejecutar script)

- [ ] **Step 1.1: Modificar línea 184 — guardar tipo junto al nombre**

En `build_prec_data.py`, línea 184, cambiar:

```python
                    cur_inst['asigs'].append(m_orig.group(1).strip())
```

Por:

```python
                    cur_inst['asigs'].append({'nombre': m_orig.group(1).strip(), 'tipo': m_orig.group(2)})
```

- [ ] **Step 1.2: Modificar línea 112 — usar `asigs_origen` en lugar de `asigs_reconocimiento`**

En `build_prec_data.py`, líneas 109-113, cambiar:

```python
                titulaciones.append({
                    'universidad':        cur_inst['universidad'],
                    'titulacion':         cur_inst['titulacion'],
                    'asigs_reconocimiento': cur_inst['asigs'],
                })
```

Por:

```python
                titulaciones.append({
                    'universidad':  cur_inst['universidad'],
                    'titulacion':   cur_inst['titulacion'],
                    'asigs_origen': cur_inst['asigs'],
                })
```

- [ ] **Step 1.3: Regenerar `recon-data.js`**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
python build_prec_data.py
```

Resultado esperado: `recon-data.js` actualizado. Verificar que el fichero contiene `asigs_origen` y no solo `asigs_reconocimiento`:

```bash
node -e "const d=require('./recon-data.js'); console.log('ERROR: recon-data no es módulo');" 2>&1 || true
# En su lugar buscar en el fichero generado:
findstr /C:"asigs_origen" recon-data.js | head -3
```

- [ ] **Step 1.4: Verificar que un precedente tiene tipos correctos**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
node -e "
// Parsear el JS del recon-data.js para verificar estructura
const fs = require('fs');
const txt = fs.readFileSync('recon-data.js','utf8');
// Extraer primer objeto JSON de precedentes del blob (buscar asigs_origen)
const hasOrigen = txt.includes('asigs_origen');
const hasTransf = txt.includes('Transferencia');
console.log('asigs_origen presente:', hasOrigen);
console.log('Transferencia presente:', hasTransf);
"
```

Resultado esperado: ambas `true`.

- [ ] **Step 1.5: Commit**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add build_prec_data.py recon-data.js
git commit -m "fix(v10): pipeline precedentes — guardar tipo Reconocimiento/Transferencia/Pendiente"
```

---

## Task 2: Fix `enrichPrec()` — lógica de matching correcta

**Files:**
- Modify: `Recon v9/Recon_v9.html:2572-2619` (bucle de matching)

El problema actual: si `origenReconoc && !destinoReconocido` en todos los precedentes → queda `pendiente`. Debe ser `en_duda`. También `hayDuda` degrada demasiado agresivamente.

- [ ] **Step 2.1: Añadir variable de tracking `origenReconocSinDestino`**

Localizar en `Recon_v9.html` el bloque (aprox. línea 2572):

```js
    let estadoAsig = 'pendiente';
    let resolucion = '';
    const precsFinal = [];
```

Cambiar por:

```js
    let estadoAsig = 'pendiente';
    let resolucion = '';
    const precsFinal = [];
    let origenReconocSinDestino = false; // v10: origen existe en prec pero destino no coincide
```

- [ ] **Step 2.2: Marcar `origenReconocSinDestino` dentro del bucle**

Localizar (aprox. línea 2602-2615) el bloque:

```js
      if (destinoReconocido && origenReconoc) {
        estadoAsig = hayDuda ? 'en_duda' : 'automatico';
        resolucion = hayDuda ? '' : 'Favorable';
        precsFinal.length = 0; precsFinal.push(p);
        console.log(`[enrichPrec]   "${row.nombre_upm}" (${codigoUPM}) -> ${estadoAsig} (Nº${p.numero})`);
        break; // favorable encontrado → no seguir buscando
      }
      if (origenTransfer) {
        estadoAsig = 'desfavorable';
        resolucion = 'No procede';
        if (!precsFinal.includes(p)) precsFinal.push(p);
        console.log(`[enrichPrec]   "${row.nombre_upm}" (${codigoUPM}) -> desfavorable (transferencia, Nº${p.numero})`);
        // seguir buscando por si otro precedente lo reconoce favorablemente
      }
```

Cambiar por:

```js
      if (destinoReconocido && origenReconoc) {
        // v10: hayDuda solo degrada si similitud muy baja (<0.5); por encima → automatico
        const esConfianza = !hayDuda || (_univScore >= 0.5 && _titScore >= 0.5);
        estadoAsig = esConfianza ? 'automatico' : 'en_duda';
        resolucion = esConfianza ? 'Favorable' : '';
        precsFinal.length = 0; precsFinal.push(p);
        console.log(`[enrichPrec]   "${row.nombre_upm}" (${codigoUPM}) -> ${estadoAsig} (Nº${p.numero})`);
        break; // favorable encontrado → no seguir buscando
      }
      if (origenReconoc && !destinoReconocido) {
        origenReconocSinDestino = true; // v10: origen existe pero destino no coincide en este prec
      }
      if (origenTransfer) {
        estadoAsig = 'desfavorable';
        resolucion = 'No procede';
        if (!precsFinal.includes(p)) precsFinal.push(p);
        console.log(`[enrichPrec]   "${row.nombre_upm}" (${codigoUPM}) -> desfavorable (transferencia, Nº${p.numero})`);
        // seguir buscando por si otro precedente lo reconoce favorablemente
      }
```

- [ ] **Step 2.3: Aplicar `en_duda` tras el bucle cuando `origenReconocSinDestino`**

Localizar (aprox. línea 2617):

```js
    if (estadoAsig === 'pendiente') {
      console.log(`[enrichPrec]   "${row.nombre_upm}" (${codigoUPM}) -> pendiente (no figura textualmente en precedente)`);
    }
```

Cambiar por:

```js
    if (estadoAsig === 'pendiente' && origenReconocSinDestino) {
      // v10: el origen existía en un precedente como Reconocimiento, pero el destino UPM no coincidió
      // → en_duda para revisión humana (no pendiente de informe)
      estadoAsig = 'en_duda';
      console.log(`[enrichPrec]   "${row.nombre_upm}" (${codigoUPM}) -> en_duda (origen en prec pero destino no coincide)`);
    } else if (estadoAsig === 'pendiente') {
      console.log(`[enrichPrec]   "${row.nombre_upm}" (${codigoUPM}) -> pendiente (no figura en ningún precedente)`);
    }
```

- [ ] **Step 2.4: Validar sintaxis**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Errores:0`

- [ ] **Step 2.5: Commit**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "fix(v10): enrichPrec — nuevo caso en_duda + hayDuda menos agresivo"
```

---

## Task 3: Función compartida `buscarCasosSimilares()`

**Files:**
- Modify: `Recon v9/Recon_v9.html` — insertar función nueva justo antes de `toggleBloqueada` (línea ~5275)

Esta función busca en todas las solicitudes asignaturas que coincidan con la asig fuente (mismo grado, universidad similar, titulación similar, mismo código UPM destino, al menos un origen en común).

- [ ] **Step 3.1: Insertar función `buscarCasosSimilares`**

Localizar en `Recon_v9.html` la línea exacta:

```js
async function toggleBloqueada(solId, asigIdx) {
```

Insertar ANTES de esa línea:

```js
// ── v10: Búsqueda de casos similares para propagación de resoluciones ──────
// Devuelve array de { sol, asigIdx, asig, aplicar, tieneResolucion }
// soloEstados: si null, incluye todos; si array, filtra por estado_asig
async function buscarCasosSimilares(solId, asigIdx, { soloEstados = null } = {}) {
  const fuente = await dbGet('solicitudes', solId);
  if (!fuente) return [];
  const asigFuente = (fuente.asignaturas || [])[asigIdx];
  if (!asigFuente || !asigFuente.codigo_upm) return [];

  const gradoFuente = detectGradoFromSol(fuente);
  const univFuente  = fuente.personalData?.universidad_origen || '';
  const titFuente   = norm(fuente.personalData?.titulacion_origen || '');
  const codigoUPM   = String(asigFuente.codigo_upm).trim();
  const origenesFuente = (asigFuente.origen || []).filter(o => o.nombre_orig).map(o => norm(o.nombre_orig));

  const todasSols = await getAllSolicitudes();
  const candidatos = [];

  for (const sol of todasSols) {
    if (sol.id === solId) continue; // no comparar consigo misma
    const gradoSol = detectGradoFromSol(sol);
    if (gradoSol !== gradoFuente) continue;

    const univSol = sol.personalData?.universidad_origen || '';
    const titSol  = norm(sol.personalData?.titulacion_origen || '');
    if (univSimilarity(univSol, univFuente) < 0.6) continue;
    if (titSimilarity(titSol, titFuente)   < 0.6) continue;

    for (let i = 0; i < (sol.asignaturas || []).length; i++) {
      const a = sol.asignaturas[i];
      if (!a || a._bloqueada) continue;
      if (String(a.codigo_upm || '').trim() !== codigoUPM) continue;

      // Al menos un origen en común
      const origenesA = (a.origen || []).filter(o => o.nombre_orig).map(o => norm(o.nombre_orig));
      const hayOrigenComun = origenesFuente.some(of =>
        origenesA.some(oa => asigSimilarity(of, oa) >= ASIG_CONFIRM)
      );
      if (!hayOrigenComun) continue;

      const estadoActual = a.estado_asig || 'pendiente';
      const estadosLibres = ['pendiente', 'en_duda', 'correo_enviado'];
      const estadosYaResueltos = ['favorable', 'desfavorable', 'normativa', 'transferida', 'no_equivalente'];

      if (soloEstados && !soloEstados.includes(estadoActual) && !estadosYaResueltos.includes(estadoActual)) continue;

      candidatos.push({
        sol,
        asigIdx: i,
        asig: a,
        aplicar: estadosLibres.includes(estadoActual),       // true → marcar para aplicar
        tieneResolucion: estadosYaResueltos.includes(estadoActual), // true → mostrar aviso
      });
    }
  }
  return candidatos;
}

```

- [ ] **Step 3.2: Validar sintaxis**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Errores:0`

- [ ] **Step 3.3: Commit**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v10): función buscarCasosSimilares para propagación de resoluciones"
```

---

## Task 4: Modal de propagación compartido

**Files:**
- Modify: `Recon v9/Recon_v9.html` — insertar función `mostrarModalPropagacion` junto a `buscarCasosSimilares`

- [ ] **Step 4.1: Insertar función `mostrarModalPropagacion`**

Localizar justo después del cierre de `buscarCasosSimilares` (la línea que dice `// ── fin v10 búsqueda de casos similares`... o antes de `async function toggleBloqueada`).

Insertar este bloque:

```js
// ── v10: Modal de confirmación de propagación ────────────────────────────────
// candidatos: resultado de buscarCasosSimilares
// estadoFuente / resolucionFuente: valores a propagar
// onConfirmar(seleccionados): callback con el array de {sol,asigIdx} seleccionados
function mostrarModalPropagacion(candidatos, estadoFuente, resolucionFuente, onConfirmar) {
  if (!candidatos.length) return;

  const nombreEstado = {
    automatico: 'Automático', favorable: 'Favorable', desfavorable: 'Desfavorable',
    en_duda: 'En duda', pendiente: 'Pendiente', normativa: 'Normativa',
    transferida: 'Transferida', no_equivalente: 'No equivalente', correo_enviado: 'Correo enviado',
  };

  const filas = candidatos.map((c, ci) => {
    const alumno = `${c.sol.personalData?.apellidos||''} ${c.sol.personalData?.nombre||''}`.trim() || '—';
    const asigNom = c.asig.nombre_upm || '—';
    const estadoLabel = nombreEstado[c.asig.estado_asig] || c.asig.estado_asig || '—';
    if (c.tieneResolucion) {
      return `<tr style="background:rgba(251,191,36,.07)">
        <td style="padding:6px 8px"><input type="checkbox" id="prop-chk-${ci}" disabled></td>
        <td style="padding:6px 8px;font-size:12px">${alumno}</td>
        <td style="padding:6px 8px;font-size:12px">${asigNom}</td>
        <td style="padding:6px 8px;font-size:11px">
          <span style="color:var(--amber)">⚠ Ya tiene resolución: ${estadoLabel} — revisar manualmente</span>
        </td>
      </tr>`;
    }
    return `<tr>
      <td style="padding:6px 8px"><input type="checkbox" id="prop-chk-${ci}" checked></td>
      <td style="padding:6px 8px;font-size:12px">${alumno}</td>
      <td style="padding:6px 8px;font-size:12px">${asigNom}</td>
      <td style="padding:6px 8px">${statePill(c.asig.estado_asig||'pendiente')}</td>
    </tr>`;
  }).join('');

  const resDesc = resolucionFuente ? ` — "${resolucionFuente}"` : '';
  const overlay = document.createElement('div');
  overlay.style.cssText = 'position:fixed;inset:0;background:rgba(0,0,0,.55);z-index:9999;display:flex;align-items:center;justify-content:center;padding:20px;overflow-y:auto';
  overlay.innerHTML = `
    <div style="background:var(--surface);border:1px solid var(--border);border-radius:var(--rL);padding:24px;max-width:680px;width:100%;box-shadow:0 20px 60px rgba(0,0,0,.4)">
      <div style="display:flex;align-items:center;gap:10px;margin-bottom:14px">
        <span style="font-size:20px">📋</span>
        <h3 style="font-size:15px;font-weight:700;margin:0">Casos similares encontrados</h3>
      </div>
      <p style="font-size:13px;color:var(--tx2);margin-bottom:14px">
        La resolución <strong>${nombreEstado[estadoFuente] || estadoFuente}${resDesc}</strong>
        se puede aplicar a ${candidatos.filter(c=>!c.tieneResolucion).length} expediente(s) similares.
        Marca los que quieres actualizar:
      </p>
      <div style="overflow-x:auto;margin-bottom:16px">
        <table style="width:100%;border-collapse:collapse">
          <thead><tr style="background:var(--surface2)">
            <th style="padding:6px 8px;text-align:left;font-size:11px;font-weight:600">
              <input type="checkbox" id="prop-chk-all" checked
                onchange="document.querySelectorAll('[id^=prop-chk-]:not(#prop-chk-all):not(:disabled)').forEach(c=>c.checked=this.checked)">
            </th>
            <th style="padding:6px 8px;text-align:left;font-size:11px;font-weight:600">Alumno/a</th>
            <th style="padding:6px 8px;text-align:left;font-size:11px;font-weight:600">Asignatura</th>
            <th style="padding:6px 8px;text-align:left;font-size:11px;font-weight:600">Estado actual</th>
          </tr></thead>
          <tbody>${filas}</tbody>
        </table>
      </div>
      <div style="display:flex;gap:8px;justify-content:flex-end">
        <button class="btn btn-secondary" id="_prop-cancel">Cancelar</button>
        <button class="btn btn-primary" id="_prop-apply">✓ Aplicar seleccionados</button>
      </div>
    </div>`;
  document.body.appendChild(overlay);

  overlay.querySelector('#_prop-cancel').onclick = () => overlay.remove();
  overlay.querySelector('#_prop-apply').onclick = () => {
    const seleccionados = candidatos.filter((c, ci) => {
      const chk = document.getElementById(`prop-chk-${ci}`);
      return chk && chk.checked && !chk.disabled;
    });
    overlay.remove();
    if (seleccionados.length) onConfirmar(seleccionados);
  };
}

// ── v10: Aplica una resolución propagada a una lista de candidatos ───────────
async function aplicarPropagacion(seleccionados, solFuenteId, asigFuenteIdx, estadoFuente, resolucionFuente) {
  for (const c of seleccionados) {
    const s = await dbGet('solicitudes', c.sol.id);
    if (!s) continue;
    const newAsigs = (s.asignaturas || []).map((a, i) => {
      if (i !== c.asigIdx) return a;
      return {
        ...a,
        estado_asig:    estadoFuente,
        resolucion:     resolucionFuente || '',
        _resolucionRef: { solId: solFuenteId, asigIdx: asigFuenteIdx },
      };
    });
    const newClasif = autoClassify(newAsigs);
    await updateSolicitud(c.sol.id, { asignaturas: newAsigs, clasificacion: newClasif, estado: newClasif });
  }
  const toast = document.createElement('div');
  toast.style.cssText = 'position:fixed;bottom:20px;right:20px;z-index:9999;background:var(--green);color:#fff;padding:10px 18px;border-radius:8px;font-size:13px;font-weight:600;box-shadow:0 4px 12px rgba(0,0,0,.3)';
  toast.textContent = `✓ Resolución propagada a ${seleccionados.length} expediente(s)`;
  document.body.appendChild(toast);
  setTimeout(() => toast.remove(), 3200);
}

```

- [ ] **Step 4.2: Validar sintaxis**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Errores:0`

- [ ] **Step 4.3: Commit**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v10): modal de propagación de resoluciones + aplicarPropagacion"
```

---

## Task 5: Hook `toggleBloqueada` → propagación

**Files:**
- Modify: `Recon v9/Recon_v9.html:5275-5292` (función `toggleBloqueada`)

- [ ] **Step 5.1: Modificar `toggleBloqueada` para disparar propagación al bloquear**

Localizar la función completa (línea ~5275):

```js
async function toggleBloqueada(solId, asigIdx) {
  const s = await dbGet('solicitudes', solId);
  if (!s) return;
  // Capturar cambios pendientes de los selects ANTES de re-renderizar desde DB
  const asigs = (s.asignaturas || []).map((a, i) => {
    const estEl = document.querySelector(`[data-asig="${i}"][data-field="estado_asig"]`);
    const resEl = document.querySelector(`[data-asig="${i}"][data-field="resolucion"]`);
    return {
      ...a,
      estado_asig: (estEl && !estEl.disabled) ? estEl.value : a.estado_asig,
      resolucion:  (resEl && !resEl.disabled) ? resEl.value : a.resolucion,
    };
  });
  if (!asigs[asigIdx]) return;
  asigs[asigIdx] = { ...asigs[asigIdx], _bloqueada: !asigs[asigIdx]._bloqueada };
  await updateSolicitud(solId, { asignaturas: asigs });
  openSolicitudDetail(solId);
}
```

Reemplazar por:

```js
async function toggleBloqueada(solId, asigIdx) {
  const s = await dbGet('solicitudes', solId);
  if (!s) return;
  // Capturar cambios pendientes de los selects ANTES de re-renderizar desde DB
  const asigs = (s.asignaturas || []).map((a, i) => {
    const estEl = document.querySelector(`[data-asig="${i}"][data-field="estado_asig"]`);
    const resEl = document.querySelector(`[data-asig="${i}"][data-field="resolucion"]`);
    return {
      ...a,
      estado_asig: (estEl && !estEl.disabled) ? estEl.value : a.estado_asig,
      resolucion:  (resEl && !resEl.disabled) ? resEl.value : a.resolucion,
    };
  });
  if (!asigs[asigIdx]) return;
  const nuevoBloqueado = !asigs[asigIdx]._bloqueada;
  asigs[asigIdx] = { ...asigs[asigIdx], _bloqueada: nuevoBloqueado };
  await updateSolicitud(solId, { asignaturas: asigs });
  openSolicitudDetail(solId);

  // v10: al bloquear con estado manual → buscar y ofrecer propagación
  if (nuevoBloqueado) {
    const asigBloqueada = asigs[asigIdx];
    const estadosManual = ['favorable','desfavorable','normativa','transferida','no_equivalente','en_duda'];
    if (estadosManual.includes(asigBloqueada.estado_asig)) {
      const candidatos = await buscarCasosSimilares(solId, asigIdx, {
        soloEstados: ['pendiente','en_duda','correo_enviado'],
      });
      if (candidatos.length) {
        mostrarModalPropagacion(
          candidatos,
          asigBloqueada.estado_asig,
          asigBloqueada.resolucion,
          (seleccionados) => aplicarPropagacion(seleccionados, solId, asigIdx, asigBloqueada.estado_asig, asigBloqueada.resolucion)
        );
      }
    }
  }
}
```

- [ ] **Step 5.2: Validar sintaxis**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Errores:0`

- [ ] **Step 5.3: Commit**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v10): toggleBloqueada dispara modal de propagación al bloquear"
```

---

## Task 6: Hook `_confirmarInformeAsign` → propagación

**Files:**
- Modify: `Recon v9/Recon_v9.html` — función `_confirmarInformeAsign` (línea ~10812)

- [ ] **Step 6.1: Añadir llamada a propagación tras guardar informe**

Localizar en `_confirmarInformeAsign` el bloque final (aprox. línea 10853):

```js
  await updateSolicitud(solId, {
    asignaturas:   newAsig,
    clasificacion: autoClassify(newAsig),
    estado:        autoClassify(newAsig),
  });
  document.getElementById('modal-letter').classList.remove('on');
  renderInformes();
  // Toast
  const toast = document.createElement('div');
  toast.style.cssText = 'position:fixed;bottom:20px;right:20px;z-index:9999;background:var(--green);color:#fff;padding:10px 18px;border-radius:8px;font-size:13px;font-weight:600;box-shadow:0 4px 12px rgba(0,0,0,.3)';
  toast.textContent = `✓ Informe guardado · ${cambios.length} asignatura(s) actualizadas`;
  document.body.appendChild(toast);
  setTimeout(() => toast.remove(), 3000);
```

Reemplazar por:

```js
  await updateSolicitud(solId, {
    asignaturas:   newAsig,
    clasificacion: autoClassify(newAsig),
    estado:        autoClassify(newAsig),
  });
  document.getElementById('modal-letter').classList.remove('on');
  renderInformes();
  // Toast
  const toast = document.createElement('div');
  toast.style.cssText = 'position:fixed;bottom:20px;right:20px;z-index:9999;background:var(--green);color:#fff;padding:10px 18px;border-radius:8px;font-size:13px;font-weight:600;box-shadow:0 4px 12px rgba(0,0,0,.3)';
  toast.textContent = `✓ Informe guardado · ${cambios.length} asignatura(s) actualizadas`;
  document.body.appendChild(toast);
  setTimeout(() => toast.remove(), 3000);

  // v10: ofrecer propagación para cada asig a la que se aplicó el informe
  for (const c of cambios) {
    const asigIdx = (s.asignaturas||[]).findIndex(a => a.codigo_upm === c.codigo_upm);
    if (asigIdx < 0) continue;
    const asigAplicada = newAsig[asigIdx];
    if (!asigAplicada) continue;
    const candidatos = await buscarCasosSimilares(solId, asigIdx, {
      soloEstados: ['pendiente','en_duda','correo_enviado'],
    });
    if (candidatos.length) {
      mostrarModalPropagacion(
        candidatos,
        asigAplicada.estado_asig,
        asigAplicada.resolucion,
        (seleccionados) => aplicarPropagacion(seleccionados, solId, asigIdx, asigAplicada.estado_asig, asigAplicada.resolucion)
      );
      break; // un modal a la vez — el gestor decide uno por uno
    }
  }
```

- [ ] **Step 6.2: Validar sintaxis**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Errores:0`

- [ ] **Step 6.3: Commit**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v10): _confirmarInformeAsign dispara propagación tras guardar informe"
```

---

## Task 7: Fix pantalla Informes — contador + botón Recargar

**Files:**
- Modify: `Recon v9/Recon_v9.html:10220` (contador `nPend`)
- Modify: `Recon v9/Recon_v9.html:10277-10292` (tabla informes — añadir botón Recargar)
- Modify: `Recon v9/Recon_v9.html` — nueva función `recargarInforme`

- [ ] **Step 7.1: Fix contador `nPend`**

Localizar en `renderInformes` (línea ~10220):

```js
  const nPend  = solicitudes.flatMap(s=>(s.asignaturas||[])).filter(a=>a.estado_asig==='pendiente').length;
```

Cambiar por:

```js
  const nPend  = solicitudes.flatMap(s=>(s.asignaturas||[])).filter(a=>a.estado_asig==='correo_enviado').length;
```

- [ ] **Step 7.2: Añadir botón "🔄 Recargar" en tabla de informes recibidos**

Localizar en `renderInformes` el bloque de filas de la tabla (aprox. línea 10277):

```js
          ${allInformes.map(inf=>`<tr>
            <td style="font-size:11px;color:var(--tx2)">${inf.filename||'—'}</td>
            <td>${inf.alumno||'—'}</td>
            <td style="font-size:12px">${inf.nombre_upm||'—'}</td>
            <td>${statePill(inf.decision==='favorable'?'favorable':inf.decision==='desfavorable'?'desfavorable':'pendiente')}</td>
            <td style="font-size:11px;color:var(--tx3)">${formatDate(inf.fecha)||'—'}</td>
            <td style="display:flex;gap:4px">
              <button class="btn btn-secondary btn-sm" onclick="toggleInformeMotivo(this,'${encodeURIComponent(inf.motivo||'')}')">Ver motivo</button>
              <button class="btn btn-secondary btn-sm" onclick="corregirInforme(${inf.solId},${inf.asigIdx})">Corregir</button>
            </td>
          </tr>
```

Cambiar por:

```js
          ${allInformes.map(inf=>`<tr>
            <td style="font-size:11px;color:var(--tx2)">${inf.filename||'—'}</td>
            <td>${inf.alumno||'—'}</td>
            <td style="font-size:12px">${inf.nombre_upm||'—'}</td>
            <td>${statePill(inf.decision==='favorable'?'favorable':inf.decision==='desfavorable'?'desfavorable':'pendiente')}</td>
            <td style="font-size:11px;color:var(--tx3)">${formatDate(inf.fecha)||'—'}</td>
            <td style="display:flex;gap:4px">
              <button class="btn btn-secondary btn-sm" onclick="toggleInformeMotivo(this,'${encodeURIComponent(inf.motivo||'')}')">Ver motivo</button>
              <button class="btn btn-secondary btn-sm" onclick="corregirInforme(${inf.solId},${inf.asigIdx})">Corregir</button>
              <button class="btn btn-secondary btn-sm" onclick="recargarInforme(${inf.solId},${inf.asigIdx})" title="Subir nuevo informe para esta asignatura">🔄 Recargar</button>
            </td>
          </tr>
```

- [ ] **Step 7.3: Añadir función `recargarInforme`**

Localizar la función `cargarInformeDesdeSolicitud` (línea ~5509):

```js
function cargarInformeDesdeSolicitud(solId) {
```

Insertar ANTES de esa función:

```js
// v10: Recarga un informe ya guardado (permite subir nuevo fichero para la misma asig)
function recargarInforme(solId, asigIdx) {
  window._informePreselectedSolId  = solId;
  window._informePreselectedAsigIdx = asigIdx;
  // Hacer scroll al área de subida y abrir selector de archivo
  const dz = document.getElementById('informe-dz');
  const fi = document.getElementById('informe-file-in');
  if (dz) dz.scrollIntoView({ behavior: 'smooth', block: 'center' });
  if (fi) setTimeout(() => fi.click(), 400);
}

```

- [ ] **Step 7.4: Pasar `_informePreselectedAsigIdx` al modal de asignación**

Localizar en `openInformeAsignModal` (línea ~10601) el uso de `window._informePreselectedSolId`:

```js
  let autoSolId = window._informePreselectedSolId || null;
  window._informePreselectedSolId = null; // consume it
```

Cambiar por:

```js
  let autoSolId    = window._informePreselectedSolId   || null;
  let autoAsigIdx  = window._informePreselectedAsigIdx ?? -1;
  window._informePreselectedSolId   = null; // consume
  window._informePreselectedAsigIdx = null; // consume
```

Después, localizar en el mismo función el bloque de auto-match de asignatura (aprox. línea 10639):

```js
    let autoIdx = -1;
    if (autoSol) {
      if (det.codigo_destino) {
        autoIdx = (autoSol.asignaturas||[]).findIndex(a =>
          String(a.codigo_upm||'').trim() === String(det.codigo_destino).trim());
      }
```

Cambiar por:

```js
    let autoIdx = -1;
    // v10: si viene de recargarInforme, preseleccionar la asig exacta
    if (autoSol && autoAsigIdx >= 0 && ri === 0) {
      autoIdx = autoAsigIdx;
    } else if (autoSol) {
      if (det.codigo_destino) {
        autoIdx = (autoSol.asignaturas||[]).findIndex(a =>
          String(a.codigo_upm||'').trim() === String(det.codigo_destino).trim());
      }
```

Añadir cierre del `else if` al final de la cadena de auto-match (localizar el cierre del bloque `if (autoSol)` y asegurarse de que el `else if` queda correctamente cerrado).

- [ ] **Step 7.5: Validar sintaxis**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Errores:0`

- [ ] **Step 7.6: Commit**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v10): informes — fix contador correo_enviado + botón Recargar"
```

---

## Task 8: Mostrar referencia de propagación en vista de detalle

**Files:**
- Modify: `Recon v9/Recon_v9.html` — función `buildPrecCell` o la celda de estado en `openSolicitudDetail`

- [ ] **Step 8.1: Añadir indicador `_resolucionRef` en la tabla de asignaturas**

Localizar la función `buildPrecCell` (o el área donde se renderizan las celdas de asignatura en `openSolicitudDetail`). Buscar:

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "
const fs=require('fs');
const html=fs.readFileSync('Recon_v9.html','utf8');
const lines=html.split('\n');
const i=lines.findIndex(l=>l.includes('function buildPrecCell'));
console.log('buildPrecCell at line:', i+1);
for(let j=i;j<=i+20;j++) console.log((j+1)+':',lines[j]);
"
```

Después de identificar dónde se construye el HTML de la celda de precedentes/estado, localizar el área donde se genera el contenido de la celda de la columna "Precedentes / Ponente" (la que muestra `_precMatches`).

Añadir al final del HTML generado para esa celda, justo antes del cierre de la `td`:

```js
${a._resolucionRef ? `<div style="font-size:10px;color:var(--blue);margin-top:3px;cursor:pointer"
  onclick="event.stopPropagation();goToSolicitudDetail(${a._resolucionRef.solId})"
  title="Ver expediente fuente">📎 Propagada desde otro expediente</div>` : ''}
```

- [ ] **Step 8.2: Validar sintaxis**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Errores:0`

- [ ] **Step 8.3: Commit**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "feat(v10): mostrar referencia de propagación en detalle de asignatura"
```

---

## Task 9: Validación manual y bump de versión

- [ ] **Step 9.1: Abrir la app y verificar Pilar 1**
  - Abrir `Recon v9/Recon_v9.html` con doble clic (contraseña: `ETSIi`)
  - Ir a Configuración → Consultar precedentes → buscar un número con Transferencias
  - Verificar que aparecen badges R/T/P correctamente
  - Cargar una solicitud con precedentes → comprobar que asignaturas con origen Transferencia quedan `desfavorable` en lugar de `automatico`
  - Comprobar que si el origen existe en el precedente pero el destino no coincide → estado `en_duda`

- [ ] **Step 9.2: Verificar Pilar 2**
  - En una solicitud, cambiar manualmente el estado de una asignatura a `favorable`
  - Pulsar el candado 🔒
  - Verificar que aparece el modal de propagación si hay otras solicitudes similares
  - Cancelar → verificar que no se aplica nada
  - Confirmar → verificar que las asignaturas seleccionadas actualizan su estado
  - Ir a los expedientes modificados → verificar que aparece "📎 Propagada desde otro expediente" con enlace funcional

- [ ] **Step 9.3: Verificar Pilar 3**
  - Ir a Informes → verificar que el contador "Pendientes" muestra solo asignaturas con `correo_enviado`
  - En la tabla de informes recibidos → pulsar "🔄 Recargar" → verificar que abre el selector de archivo con el alumno preseleccionado
  - Subir un informe que tenga casos similares → verificar que aparece modal de propagación tras guardarlo

- [ ] **Step 9.4: Bump de versión en login**

Localizar en `Recon_v9.html` (línea ~326):

```html
<h1>🔒 ReconUPM v9.5</h1>
```

Cambiar por:

```html
<h1>🔒 ReconUPM v10</h1>
```

- [ ] **Step 9.5: Validar sintaxis final**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer\Recon v9"
node -e "const fs=require('fs');const vm=require('vm');const html=fs.readFileSync('Recon_v9.html','utf8');const re=/<script>([\s\S]*?)<\/script>/g;let m,i=0,errs=0;while((m=re.exec(html))){i++;try{new vm.Script(m[1]);}catch(e){errs++;console.log('Script #'+i+' ERROR:',e.message);}}console.log('Scripts:'+i+' Errores:'+errs);"
```

Resultado esperado: `Errores:0`

- [ ] **Step 9.6: Commit final**

```bash
cd "C:\Users\djfer\Desktop\Recon Fer"
git add "Recon v9/Recon_v9.html"
git commit -m "chore(v10): bump versión login v9.5 → v10"
```

---

## Resumen de cambios por archivo

| Archivo | Tipo | Tarea |
|---|---|---|
| `build_prec_data.py` | Modificar 2 líneas | Task 1 |
| `recon-data.js` | Regenerar | Task 1 |
| `Recon v9/Recon_v9.html` | enrichPrec — 2 bloques | Task 2 |
| `Recon v9/Recon_v9.html` | Nueva función `buscarCasosSimilares` | Task 3 |
| `Recon v9/Recon_v9.html` | Nuevas funciones `mostrarModalPropagacion` + `aplicarPropagacion` | Task 4 |
| `Recon v9/Recon_v9.html` | Modificar `toggleBloqueada` | Task 5 |
| `Recon v9/Recon_v9.html` | Modificar `_confirmarInformeAsign` | Task 6 |
| `Recon v9/Recon_v9.html` | Fix `nPend` + botón Recargar + `recargarInforme` + `openInformeAsignModal` | Task 7 |
| `Recon v9/Recon_v9.html` | Indicador `_resolucionRef` en tabla | Task 8 |
| `Recon v9/Recon_v9.html` | Bump versión | Task 9 |
