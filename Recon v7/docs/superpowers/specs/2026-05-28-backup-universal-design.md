# Backup Universal — Design Spec

## Objetivo
Unificar y hacer robusta la importación de backups JSON en Recon v7.1, soportando cualquier versión anterior (v1–v7) tanto cifrada como sin cifrar, con elección explícita de comportamiento al importar.

## Problema actual
Existen dos funciones de importación con comportamientos distintos e inconsistencias:
- `loadDBFromText` (modal inicio / FSA): sustitución total, sabe descifrar, falla si falta `version` o `solicitudes` no es array.
- `importBackup` (ajustes): fusión por DNI, **no** sabe descifrar, misma validación estricta.

Ambas lanzan error con backups de versiones antiguas que pueden tener estructura diferente.

## Diseño

### 1. Función `parseBackupAny(text) → backup`
Parsea cualquier formato de backup de forma tolerante:
1. Intenta `decryptDB(text)` → JSON parse. Si falla…
2. Intenta JSON parse directo.
3. Si falla todo → lanza error claro: "El archivo no es un backup de Recon válido."
4. Normalización defensiva del objeto resultante:
   - `backup.solicitudes`: si es objeto `{}` → `Object.values()`, si falta → `[]`
   - `backup.version`: si falta → `0`
   - `backup.convocatorias`, `backup.planes_cache`, `backup.precedentes_cache`, `backup.config`: si faltan → `[]`
   - `backup.fecha`: si falta → `null`

### 2. Diálogo de elección (`showImportDialog(backup) → 'replace' | 'merge' | null`)
Modal informativo antes de tocar la base de datos:

```
📦 Backup detectado
   Fecha: 2025-01-10  (o "desconocida")
   47 solicitudes · 3 convocatorias

¿Qué quieres hacer?
  [🔄 Sustituir todo]   Borra lo actual y restaura el backup completo
  [➕ Fusionar]          Añade lo que no existe (sin duplicar por DNI)
  [Cancelar]
```

Implementado como `<dialog>` nativo o modal existente del proyecto. Devuelve una promesa con la elección.

### 3. Acción `doReplace(backup)` — sustitución total
Equivalente al actual `importDecryptedBackup`:
- Limpia `solicitudes` y `convocatorias` en IndexedDB.
- Inserta todo del backup.
- Restaura `planes_cache`, `precedentes_cache`, `config` (sin `apikey` ni FSA handle).
- Llama `renderSolicitudes()`.

### 4. Acción `doMerge(backup)` — fusión
Equivalente al actual `importBackup` pero mejorada:
- Por cada solicitud: si ya existe un registro con mismo DNI → omite, sino → inserta.
- Por cada convocatoria: omite si ya existe una con mismo `nombre` + `curso_academico`.
- `planes_cache` y `precedentes_cache`: inserta si la key no existe.
- `config`: no toca (el usuario no quiere que un backup antiguo sobreescriba su config).
- Muestra resumen al final: "X importadas, Y omitidas".

### 5. Punto de entrada único: `importBackupFromFile(file)`
```javascript
async function importBackupFromFile(file) {
  const text = await file.text();
  const backup = await parseBackupAny(text);
  const action = await showImportDialog(backup);
  if (!action) return;
  if (action === 'replace') await doReplace(backup);
  else await doMerge(backup);
}
```

### 6. Cambios en UI
- **Header** (línea ~376): añadir `↑ Importar` con `<input type="file" hidden>` entre `↓ Backup` y `☀ Tema`.
- **Ajustes** (línea ~9330): eliminar el botón "↑ Importar backup JSON" y su `<input>` asociado (queda redundante).
- La función `importBackup` antigua puede eliminarse; `loadDBFromText` sigue usándose para la carga FSA (no muestra el diálogo — en ese contexto siempre es sustitución total).

## Compatibilidad entre versiones
| Campo ausente | Comportamiento |
|---|---|
| `version` | Se acepta (versión 0 implícita) |
| `solicitudes` como objeto | `Object.values()` |
| `convocatorias` ausente | Array vacío, no toca convocatorias existentes |
| `planes_cache` ausente | Se ignora |
| Backup cifrado (v7+) | `decryptDB` primero |
| Backup sin cifrar (v1–v6) | JSON directo |

## Criterios de éxito
- Cargar un backup de cualquier versión (v1–v7) sin error.
- El diálogo aparece siempre antes de modificar la BD.
- "Sustituir" deja la app en el mismo estado que si se hubiera creado desde cero con esos datos.
- "Fusionar" no duplica solicitudes con el mismo DNI.
- El botón de importar en Ajustes desaparece (consolidado en el header).
