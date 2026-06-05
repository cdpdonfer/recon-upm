# Backup Universal — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Unificar la importación de backups en un único flujo tolerante con todas las versiones, con diálogo de elección Sustituir/Fusionar, y botón en el header principal.

**Architecture:** Todo el cambio reside en el único archivo `Recon v7.1.html`. Se añaden 4 funciones nuevas (`parseBackupAny`, `showImportDialog`, `doReplace`, `doMerge`) y una función de entrada `importBackupFromFile` que orquesta el flujo. La función antigua `importBackup` se elimina. Se actualiza el header para añadir el botón ↑ Importar y se elimina el botón duplicado en Ajustes.

**Tech Stack:** Vanilla JS, IndexedDB (funciones `dbAdd`, `dbPut`, `dbGetAll` ya existentes), Web Crypto (función `decryptDB` ya existente), HTML `<dialog>` nativo.

---

### Contexto del archivo

El archivo de trabajo es:
`C:\Users\djfer\Desktop\Recon Fer\Recon v7\Recon v7.1.html`

Funciones relevantes existentes (no tocar a menos que se indique):
- `decryptDB(text)` — descifra el texto del backup cifrado; lanza excepción si falla
- `dbAdd(store, obj)` / `dbPut(store, obj)` / `dbGetAll(store)` / `dbGet(store, key)` — wrappers IndexedDB
- `renderSolicitudes()` — re-renderiza la lista principal
- `importDecryptedBackup(backup)` — sustitución total existente (se reutiliza en Task 3)
- `importBackup(file)` — antigua función de fusión (se elimina en Task 5)
- `loadDBFromText(text)` — carga FSA; se simplifica en Task 4

Líneas de referencia:
- Header buttons: línea ~376
- Sección BACKUP (funciones): línea ~2174
- `importBackup` (antigua): línea ~2209–2250
- Settings import button: línea ~9331–9334

---

### Task 1: Añadir `parseBackupAny`

**Files:**
- Modify: `Recon v7.1.html` — insertar función después de `importDecryptedBackup` (~línea 747)

- [ ] **Step 1: Localizar el punto de inserción**

  Busca la línea que contiene `let _savedAgoTimer = null;` (~línea 748). La nueva función va **justo antes** de esa línea.

- [ ] **Step 2: Insertar `parseBackupAny`**

  Inserta este bloque entre el cierre `}` de `importDecryptedBackup` y `let _savedAgoTimer`:

  ```javascript
  // Parsea cualquier formato de backup (cifrado o no, cualquier versión).
  // Devuelve un objeto normalizado con todos los campos necesarios.
  async function parseBackupAny(text) {
    let raw;

    // 1. Intentar descifrar primero (formato v7+)
    try {
      const jsonStr = await decryptDB(text);
      raw = JSON.parse(jsonStr);
    } catch (_) {
      // 2. Fallback: JSON plano (v1–v6)
      try {
        raw = JSON.parse(text);
      } catch (_2) {
        throw new Error('El archivo no es un backup de Recon válido (no es JSON ni está cifrado correctamente).');
      }
    }

    // 3. Debe tener al menos solicitudes
    if (!raw || (!raw.solicitudes && !raw.solicituds)) {
      throw new Error('Formato no reconocido: el archivo no contiene solicitudes de Recon.');
    }

    // 4. Normalizar campos para compatibilidad con todas las versiones
    let solicitudes = raw.solicitudes || raw.solicituds || [];
    if (!Array.isArray(solicitudes)) solicitudes = Object.values(solicitudes);

    return {
      version:           raw.version           ?? 0,
      fecha:             raw.fecha              ?? null,
      solicitudes,
      convocatorias:     Array.isArray(raw.convocatorias)     ? raw.convocatorias     : [],
      precedentes_cache: Array.isArray(raw.precedentes_cache) ? raw.precedentes_cache : [],
      planes_cache:      Array.isArray(raw.planes_cache)      ? raw.planes_cache      : [],
      config:            Array.isArray(raw.config)            ? raw.config            : [],
    };
  }
  ```

- [ ] **Step 3: Verificar que el archivo carga en el navegador**

  Abre `Recon v7.1.html` en el navegador (doble clic o `file://`). No debe aparecer ningún error en la consola. La app debe arrancar con normalidad.

---

### Task 2: Añadir `showImportDialog`

**Files:**
- Modify: `Recon v7.1.html` — insertar función justo después de `parseBackupAny`

- [ ] **Step 1: Insertar `showImportDialog` después de `parseBackupAny`**

  Añade este bloque justo después del cierre `}` de `parseBackupAny`:

  ```javascript
  // Muestra el diálogo de elección Sustituir/Fusionar/Cancelar.
  // Devuelve: 'replace' | 'merge' | null (cancelar)
  function showImportDialog(backup) {
    return new Promise(resolve => {
      const fecha = backup.fecha
        ? new Date(backup.fecha).toLocaleDateString('es-ES')
        : 'desconocida';
      const nSols  = backup.solicitudes.length;
      const nConvs = backup.convocatorias.length;
      const convTxt = nConvs > 0 ? ` · ${nConvs} convocatoria${nConvs > 1 ? 's' : ''}` : '';

      // Reutilizar el sistema de modales del proyecto si existe,
      // de lo contrario crear un <dialog> nativo.
      const dlg = document.createElement('dialog');
      dlg.style.cssText = 'border:none;border-radius:12px;padding:28px 32px;max-width:420px;width:90%;box-shadow:0 8px 32px rgba(0,0,0,.25);font-family:inherit';
      dlg.innerHTML = `
        <div style="font-size:20px;margin-bottom:6px">📦 Backup detectado</div>
        <div style="color:#666;margin-bottom:18px;font-size:14px">
          Fecha: <strong>${fecha}</strong><br>
          <strong>${nSols}</strong> solicitud${nSols !== 1 ? 'es' : ''}${convTxt}
        </div>
        <div style="display:flex;flex-direction:column;gap:10px">
          <button id="imp-replace" style="padding:10px 16px;border-radius:8px;border:none;background:#2563eb;color:#fff;cursor:pointer;font-size:14px;text-align:left">
            🔄 <strong>Sustituir todo</strong><br>
            <span style="font-size:12px;opacity:.85">Borra lo actual y restaura el backup completo</span>
          </button>
          <button id="imp-merge" style="padding:10px 16px;border-radius:8px;border:1px solid #ddd;background:#f8f9fa;cursor:pointer;font-size:14px;text-align:left">
            ➕ <strong>Fusionar</strong><br>
            <span style="font-size:12px;opacity:.75">Añade lo que no existe (sin duplicar por DNI)</span>
          </button>
          <button id="imp-cancel" style="padding:8px 16px;border-radius:8px;border:1px solid #ddd;background:transparent;cursor:pointer;font-size:13px;color:#666">
            Cancelar
          </button>
        </div>`;

      document.body.appendChild(dlg);
      dlg.showModal();

      const cleanup = (result) => {
        dlg.close();
        dlg.remove();
        resolve(result);
      };
      dlg.querySelector('#imp-replace').onclick = () => cleanup('replace');
      dlg.querySelector('#imp-merge').onclick   = () => cleanup('merge');
      dlg.querySelector('#imp-cancel').onclick  = () => cleanup(null);
      dlg.addEventListener('cancel', () => cleanup(null)); // tecla Escape
    });
  }
  ```

- [ ] **Step 2: Verificar en navegador**

  Abre la app. Abre la consola y ejecuta:
  ```javascript
  showImportDialog({ fecha: new Date().toISOString(), solicitudes: Array(5), convocatorias: Array(2) }).then(console.log);
  ```
  Debe aparecer el modal. Al pulsar cada botón debe loguear `'replace'`, `'merge'` o `null`. Pulsa Escape → debe loguear `null`.

---

### Task 3: Añadir `doReplace` y `doMerge`

**Files:**
- Modify: `Recon v7.1.html` — insertar dos funciones después de `showImportDialog`

- [ ] **Step 1: Insertar `doReplace` después de `showImportDialog`**

  ```javascript
  // Sustitución total: limpia la BD e importa todo el backup.
  async function doReplace(backup) {
    const db = await openDB();

    // Limpiar y restaurar solicitudes
    await new Promise((res, rej) => {
      const tx = db.transaction(['solicitudes'], 'readwrite');
      tx.objectStore('solicitudes').clear();
      tx.oncomplete = res;
      tx.onerror    = e => rej(e.target.error);
    });
    for (const s of backup.solicitudes) {
      const { id, ...rest } = s;
      await dbAdd('solicitudes', rest);
    }

    // Limpiar y restaurar convocatorias (solo si el backup las incluye)
    if (backup.convocatorias.length > 0) {
      await new Promise((res, rej) => {
        const tx = db.transaction(['convocatorias'], 'readwrite');
        tx.objectStore('convocatorias').clear();
        tx.oncomplete = res;
        tx.onerror    = e => rej(e.target.error);
      });
      for (const c of backup.convocatorias) {
        const { id, ...rest } = c;
        await dbAdd('convocatorias', rest);
      }
    }

    // Restaurar caches
    for (const item of backup.precedentes_cache) await dbPut('precedentes_cache', item);
    for (const item of backup.planes_cache)      await dbPut('planes_cache', item);

    // Restaurar config (sin apikey ni handle FSA)
    for (const c of backup.config) {
      if (c.key !== 'apikey' && c.key !== FSA_HANDLE_KEY) {
        await dbPut('config', c);
      }
    }

    renderSolicitudes();
    alert(`✅ Backup restaurado: ${backup.solicitudes.length} solicitudes cargadas.`);
  }
  ```

- [ ] **Step 2: Insertar `doMerge` después de `doReplace`**

  ```javascript
  // Fusión: añade lo que no existe sin borrar nada.
  async function doMerge(backup) {
    let solImportadas = 0, solOmitidas = 0;

    for (const s of backup.solicitudes) {
      const { id, ...rest } = s;
      const dni = rest.personalData?.pasaporte_nie_dni?.trim();
      if (dni) {
        const existing = await dbGetByIndex('solicitudes', 'dni', dni);
        if (existing) { solOmitidas++; continue; }
      }
      await dbAdd('solicitudes', rest);
      solImportadas++;
    }

    // Convocatorias: omitir si ya existe misma nombre + curso_academico
    let convsImportadas = 0;
    const convsExistentes = await dbGetAll('convocatorias');
    for (const c of backup.convocatorias) {
      const { id, ...rest } = c;
      const duplicada = convsExistentes.some(e =>
        e.nombre === rest.nombre && e.curso_academico === rest.curso_academico
      );
      if (!duplicada) {
        await dbAdd('convocatorias', rest);
        convsImportadas++;
      }
    }

    // Caches: solo insertar si la key no existe
    for (const item of backup.precedentes_cache) {
      const existing = await dbGet('precedentes_cache', item.key);
      if (!existing) await dbPut('precedentes_cache', item);
    }
    for (const item of backup.planes_cache) {
      const existing = await dbGet('planes_cache', item.key);
      if (!existing) await dbPut('planes_cache', item);
    }

    renderSolicitudes();
    const convMsg = convsImportadas ? `\n✅ ${convsImportadas} convocatoria${convsImportadas > 1 ? 's' : ''} importada${convsImportadas > 1 ? 's' : ''}` : '';
    alert(`Fusión completada:\n✅ ${solImportadas} solicitudes importadas\n⏭ ${solOmitidas} omitidas (DNI duplicado)${convMsg}`);
  }
  ```

- [ ] **Step 3: Verificar en navegador**

  Abre la app. Consola → no debe haber errores de sintaxis. La app arranca normal.

---

### Task 4: Añadir `importBackupFromFile` y simplificar `loadDBFromText`

**Files:**
- Modify: `Recon v7.1.html` — insertar `importBackupFromFile` y actualizar `loadDBFromText`

- [ ] **Step 1: Insertar `importBackupFromFile` después de `doMerge`**

  ```javascript
  // Punto de entrada único para importar un backup desde un <input type="file">.
  async function importBackupFromFile(file) {
    try {
      const text    = await file.text();
      const backup  = await parseBackupAny(text);
      const action  = await showImportDialog(backup);
      if (!action) return;
      if (action === 'replace') await doReplace(backup);
      else                      await doMerge(backup);
    } catch (e) {
      alert('Error al importar el backup:\n' + e.message);
    }
  }
  ```

- [ ] **Step 2: Simplificar `loadDBFromText` para usar `parseBackupAny`**

  Localiza la función `loadDBFromText` (~línea 678). Reemplaza **toda la función** por:

  ```javascript
  async function loadDBFromText(text) {
    const backup = await parseBackupAny(text);
    await importDecryptedBackup(backup);
  }
  ```

  > Nota: `loadDBFromText` se usa en el flujo FSA (abrir archivo de base de datos), donde la acción es siempre sustitución total sin preguntar. Por eso sigue llamando a `importDecryptedBackup` directamente, sin mostrar el diálogo.

- [ ] **Step 3: Verificar en navegador**

  Abre la app y usa el flujo FSA (botón "Abrir archivo" en el modal de inicio si existe). No debe cambiar comportamiento observable.

---

### Task 5: Actualizar UI — header y ajustes

**Files:**
- Modify: `Recon v7.1.html` — línea ~376 (header) y línea ~9331 (ajustes)

- [ ] **Step 1: Añadir botón ↑ Importar en el header**

  Localiza en el header (~línea 376):
  ```html
  <button class="btn btn-secondary" style="font-size:11px;padding:4px 10px" onclick="exportBackup()">↓ Backup</button>
  ```

  Reemplaza por:
  ```html
  <button class="btn btn-secondary" style="font-size:11px;padding:4px 10px" onclick="exportBackup()">↓ Backup</button>
  <label class="btn btn-secondary" style="font-size:11px;padding:4px 10px;cursor:pointer" title="Importar backup JSON (cualquier versión)">
    ↑ Importar
    <input type="file" accept=".json" style="display:none" onchange="importBackupFromFile(this.files[0]);this.value=''">
  </label>
  ```

  > El `this.value=''` al final del `onchange` resetea el input para que seleccionar el mismo archivo dos veces funcione.

- [ ] **Step 2: Eliminar botón de importar en Ajustes**

  Localiza en la sección de Ajustes (~línea 9331):
  ```html
  <label class="btn btn-secondary" style="cursor:pointer">
    ↑ Importar backup JSON
    <input type="file" accept=".json" style="display:none" onchange="importBackup(this.files[0])">
  </label>
  ```

  Elimina esas 4 líneas completas (el `<label>` y su `<input>` interior).

- [ ] **Step 3: Eliminar la función `importBackup` antigua**

  Localiza `async function importBackup(file)` (~línea 2209). Elimina la función entera hasta su `}` de cierre (~línea 2250). El bloque a eliminar es:

  ```javascript
  async function importBackup(file) {
    try {
      const text = await file.text();
      const backup = JSON.parse(text);
      if (!backup.version || !backup.solicitudes) throw new Error('Formato de backup inválido.');
      const ok = window.confirm(
        `Importar backup del ${formatDate(backup.fecha)}?\n` +
        `${backup.solicitudes.length} solicitudes serán AÑADIDAS (no borra las existentes).\n\nContinuar?`
      );
      if (!ok) return;
      let importadas = 0, omitidas = 0;
      for (const s of backup.solicitudes) {
        const {id, ...rest} = s;
        const dni = rest.personalData?.pasaporte_nie_dni?.trim();
        if (dni) {
          const existing = await dbGetByIndex('solicitudes', 'dni', dni);
          if (existing) { omitidas++; continue; }
        }
        await dbAdd('solicitudes', rest);
        importadas++;
      }
      if (backup.precedentes_cache) {
        for (const item of backup.precedentes_cache) {
          const existing = await dbGet('precedentes_cache', item.key);
          if (!existing) await dbPut('precedentes_cache', item);
        }
      }
      let convsImportadas = 0;
      if (Array.isArray(backup.convocatorias)) {
        for (const c of backup.convocatorias) {
          const { id, ...rest } = c;
          await dbAdd('convocatorias', rest);
          convsImportadas++;
        }
      }
      const convMsg = convsImportadas ? `\n✅ ${convsImportadas} convocatorias importadas` : '';
      alert(`Importación completada:\n✅ ${importadas} solicitudes importadas\n⏭ ${omitidas} omitidas (DNI duplicado)${convMsg}`);
      renderSolicitudes();
    } catch(e) {
      alert('Error importando backup: ' + e.message);
    }
  }
  ```

- [ ] **Step 4: Verificar en navegador**

  1. Recarga la app.
  2. El header debe mostrar: `💾 Guardar · ↓ Backup · ↑ Importar · ☀`
  3. Ajustes → sección "Base de datos" → solo debe aparecer `↓ Exportar backup JSON` y `⚠ Borrar todo`.
  4. Pulsa `↑ Importar` en el header → abre el selector de archivo.
  5. Selecciona un backup JSON → aparece el modal con fecha y número de solicitudes.
  6. Pulsa "Cancelar" → no cambia nada.
  7. Pulsa "Sustituir todo" con un backup válido → la app recarga las solicitudes.
  8. Pulsa "Fusionar" con un backup donde el DNI ya existe → mensaje "X omitidas".
  9. Selecciona un JSON que no sea un backup → aparece alert de error claro.

---

### Task 6: Verificación final y commit

- [ ] **Step 1: Prueba con backup de versión antigua (sin `version` field)**

  En la consola del navegador, ejecuta:
  ```javascript
  const fakeOldBackup = JSON.stringify({
    solicitudes: [
      { personalData: { pasaporte_nie_dni: 'TEST123', nombre: 'Juan', apellidos: 'Prueba' }, asignaturas: [] }
    ]
  });
  const blob = new Blob([fakeOldBackup], {type:'application/json'});
  const file = new File([blob], 'backup-v1.json', {type:'application/json'});
  importBackupFromFile(file);
  ```
  Esperado: aparece el modal (fecha "desconocida", 1 solicitud). Al fusionar → "1 importadas".

- [ ] **Step 2: Prueba con backup de `solicitudes` como objeto (no array)**

  ```javascript
  const fakeObjBackup = JSON.stringify({
    version: 1,
    solicitudes: {
      'a1': { personalData: { pasaporte_nie_dni: 'OBJ001' }, asignaturas: [] },
      'a2': { personalData: { pasaporte_nie_dni: 'OBJ002' }, asignaturas: [] }
    }
  });
  const blob2 = new Blob([fakeObjBackup], {type:'application/json'});
  const file2 = new File([blob2], 'backup-obj.json', {type:'application/json'});
  importBackupFromFile(file2);
  ```
  Esperado: modal muestra "2 solicitudes". Al fusionar → ambas se importan.

- [ ] **Step 3: Prueba con archivo no válido**

  ```javascript
  const badFile = new File(['esto no es json'], 'bad.json', {type:'application/json'});
  importBackupFromFile(badFile);
  ```
  Esperado: alert con mensaje de error claro, sin excepción no capturada en consola.

- [ ] **Step 4: Commit**

  ```bash
  git add "Recon v7.1.html" docs/
  git commit -m "feat: backup universal con selector sustituir/fusionar en header"
  ```
