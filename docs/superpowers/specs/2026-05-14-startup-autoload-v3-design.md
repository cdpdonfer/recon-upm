# Startup Auto-load — V3

**Fecha:** 2026-05-14  
**Estado:** Aprobado por usuario  
**Archivo objetivo:** `Recon v3.html` (archivo único)

---

## Contexto

Al abrir la app, siempre aparece un modal con tres opciones: "Abrir base de datos", "Reconectar archivo" y "Continuar sin archivo". El botón "Reconectar" solo es visible si hay un handle guardado, pero sigue siendo manual. El usuario quiere que, si hay un archivo de sesión anterior, se cargue automáticamente sin intervención — y que, cuando sea necesario mostrar el modal, la opción de la sesión anterior aparezca siempre la primera.

---

## Requisitos

1. Si FSA está disponible, hay un handle guardado y el permiso ya es 'granted' → cargar el archivo silenciosamente, sin mostrar el modal.
2. Si el permiso es 'prompt' (permisos caducados, nueva sesión de navegador) → mostrar el modal con el botón de reconexión como primera opción, visualmente prominente (fondo azul).
3. Si no hay handle o FSA no está disponible → mostrar el modal tal como ahora (Abrir / Sin archivo).
4. Si la carga automática falla (archivo movido, eliminado, error de lectura) → mostrar el modal con un mensaje de error en lugar de fallar en silencio.
5. El modal nunca muestra el botón de reconexión si no hay handle.

---

## Árbol de decisión

```
initApp()
  └─► tryAutoLoad()
        ├─ ¿FSA disponible?           NO → showStartupModal()
        ├─ ¿handle guardado?          NO → showStartupModal()
        └─ queryPermission({ mode: 'readwrite' })
              ├─ 'granted' → loadFromFSAHandle(handle)
              │               OK  → (sin modal, carga silenciosa)
              │               ERR → showStartupModal({ error: msg })
              └─ 'prompt'  → showStartupModal({ hasHandle: handle })
```

`queryPermission()` no necesita gesto del usuario, por eso puede llamarse en `initApp()` sin esperar interacción.

---

## Cambios en la UI

### Modal — variante A (sin handle conocido)

Sin cambios respecto al estado actual:

```
┌─────────────────────────────────────┐
│ Base de datos                        │
│ [📂 Abrir base de datos]             │
│ [🆕 Continuar sin archivo]           │
└─────────────────────────────────────┘
```

El botón "Reconectar archivo" existente desaparece (sustituido por el nuevo flujo).

### Modal — variante B (handle conocido, permisos caducados)

```
┌─────────────────────────────────────┐
│ Base de datos                        │
│ [🔄 Cargar sesión anterior]          │  ← nuevo, fondo azul, PRIMERO
│      recon-db.json · guardado antes  │
│ [📂 Abrir otra base de datos]        │
│ [🆕 Continuar sin archivo]           │
└─────────────────────────────────────┘
```

### Modal — variante C (error al auto-cargar)

```
┌─────────────────────────────────────┐
│ Base de datos                        │
│ ⚠ No se pudo cargar recon-db.json    │  ← texto de error, color warn
│ [📂 Abrir base de datos]             │
│ [🆕 Continuar sin archivo]           │
└─────────────────────────────────────┘
```

---

## Modelo de datos / estado

No hay cambios en el modelo de datos. El handle FSA ya se persiste en IndexedDB config bajo `FSA_HANDLE_KEY`. No se añaden nuevos campos.

---

## Cambios en el código

### HTML del modal

Añadir, **antes** del botón "Abrir base de datos":

```html
<!-- Variante B: reconexión prominente (oculto por defecto) -->
<button class="startup-btn startup-btn-primary" id="startup-reconnect-btn"
        onclick="startupReconnect()" style="display:none">
  <span class="icon">🔄</span>
  <div>
    <div class="label">Cargar sesión anterior</div>
    <div class="desc" id="startup-reconnect-desc">recon-db.json</div>
  </div>
</button>

<!-- Variante C: error de auto-carga (oculto por defecto) -->
<div id="startup-error-notice" style="display:none;
     background:var(--warn-bg,#fff7ed);border:1px solid var(--warn,#f59e0b);
     border-radius:6px;padding:8px 12px;font-size:12px;color:var(--tx2);
     margin-bottom:8px">
</div>
```

Cambiar el label de "Abrir base de datos" → "Abrir otra base de datos" (solo visible cuando hay handle); o mantener "Abrir base de datos" cuando no hay handle. Implementación: siempre "Abrir base de datos", el texto del botón no cambia — es suficiente.

**Clase nueva** `.startup-btn-primary`:
```css
.startup-btn-primary {
  border-color: var(--blue, #3b82f6) !important;
  background: rgba(59,130,246,.08);
  color: var(--blue, #3b82f6);
}
.startup-btn-primary .label { color: var(--blue, #3b82f6); }
```

### Nueva función `tryAutoLoad()`

```javascript
async function tryAutoLoad() {
  if (!FSA_AVAILABLE) { showStartupModal(); return; }
  const handle = await retrieveFSAHandle();
  if (!handle) { showStartupModal(); return; }

  let perm;
  try { perm = await handle.queryPermission({ mode: 'readwrite' }); }
  catch(_) { showStartupModal(); return; }

  if (perm === 'granted') {
    try {
      await loadFromFSAHandle(handle);
      // Carga silenciosa — no mostrar modal
    } catch(e) {
      showStartupModal({ error: 'No se pudo cargar "' + handle.name + '": ' + e.message });
    }
    return;
  }

  // perm === 'prompt' → mostrar modal con reconexión prominente
  showStartupModal({ hasHandle: handle });
}
```

### Modificar `showStartupModal(opts = {})`

```javascript
async function showStartupModal(opts = {}) {
  showSection('nueva');
  const overlay = document.getElementById('startup-overlay');
  overlay.classList.remove('hidden');

  // Variante B: handle conocido
  if (opts.hasHandle) {
    const btn  = document.getElementById('startup-reconnect-btn');
    const desc = document.getElementById('startup-reconnect-desc');
    btn.style.display = 'flex';
    desc.textContent  = opts.hasHandle.name + ' · guardado anteriormente';
    btn._handle = opts.hasHandle;
  }

  // Variante C: error de auto-carga
  if (opts.error) {
    const notice = document.getElementById('startup-error-notice');
    notice.style.display = 'block';
    notice.textContent   = '⚠ ' + opts.error;
  }

  // Datos de sesión anterior (V2 migration notice — sin cambios)
  try {
    const sols = await getAllSolicitudes();
    if (sols.length > 0) {
      document.getElementById('startup-v2-notice').style.display = 'block';
    }
  } catch(_) {}
}
```

### Modificar `startupReconnect()`

Sin cambios en la función — sigue usando `btn._handle`. Solo se elimina la lógica de `showStartupModal()` que antes condicionalmente mostraba el botón (eso ahora lo hace `tryAutoLoad`).

### Modificar `initApp()`

Sustituir la última línea:
```javascript
// Antes:
showStartupModal();

// Después:
tryAutoLoad();
```

---

## Compatibilidad

- **Firefox / navegadores sin FSA**: `FSA_AVAILABLE = false` → `tryAutoLoad()` llama `showStartupModal()` directamente. Sin cambios de comportamiento.
- **Primera vez (sin handle)**: `retrieveFSAHandle()` devuelve `null` → `showStartupModal()`. Sin cambios.
- **Datos existentes en IndexedDB**: no se tocan.

---

## Fuera de scope

- Auto-guardado periódico
- Indicador de "último guardado hace X minutos"
- Soporte multi-archivo
- Cambios en V4
