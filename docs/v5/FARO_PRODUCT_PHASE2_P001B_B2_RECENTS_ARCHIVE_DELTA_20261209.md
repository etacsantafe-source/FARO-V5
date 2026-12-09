# FARO V5 · Producto Primero · P0-01B/B2 · Recientes y recuperación
**B1–B5 diferencial documental, NO READY.** Baseline `28710e021ca11331b309aa6f0abb61d747395808`, [guardia SUCCESS](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48219100276). B6, CI funcional y B7 de B2 NOT_RUN. B1 11/11 cerrado y no se repite.

## B1 · Comprobación por lectura
- P00-D05 exige hasta siete no fijados, fijados fuera del cupo, expansión y archivados recuperables sin duplicados. P00-D07 exige selección canónica y acciones contextuales. `ConversationWorkspaceProjector` ya divide listas disjuntas; usa actividad descendente e ID ascendente. El drawer ya muestra las listas y expande anteriores+archivados, pero desactiva explícitamente la fila archivada. El contrato de selección no puede restaurar, y `Activate` rechaza un archivado. El comentario sobre recuperabilidad de la proyección no prueba un recorrido operativo.
- Workspace ya tiene `SetArchived(false)` bajo transacción y receipt; conserva ID, actividad, historial y no selecciona. El host ProductFirst ya usa gate, comparación del puntero completo y fence de foreground al COMMIT para operaciones específicas. Lectura y verificación de código no son un PASS de interfaz.
- No se observó un flujo ProductFirst de alta de fijados ni archivo dentro del drawer: esta unidad acredita proyección de fixtures y recuperación, no agrega controles de fijar, archivar, borrar ni renombrar. No promete texto no guardado.

## B2 · Reutilización
D-493 de V4.4 y decisiones D05–D07 como referencia UX; sin vincular runtime o persistencia V4.4. Reutilizar proyector, búsqueda, dueño Workspace, SQLite, recibos y drawer. No cambiar la selección legada ni repetir D08, el arranque virgen o W11.

## B3 · Alternativas y evidencia
No habilitar click de archivados como si Activate los admitiera. No copiar chat/draft, editar SQLite desde UI o hacer restore+select independientes bajo una sola etiqueta de éxito. Elegida operación explícita «Desarchivar», que conserva foco; abrir después es una acción separada. [Semántica Compose](https://developer.android.com/develop/ui/compose/testing/semantics) para verificar grupos, expansión, botón y estado accesible; [SQLite](https://www.sqlite.org/lang_transaction.html) para la unidad transaccional, sin atribuirle las garantías de sesión.

## B4 · Alcance propuesto
Puerto estrecho de recuperación en una extensión del contrato de selección que sólo se exponga en la sesión ProductFirst autenticada; sus métodos de selección delegan a la sesión vigente, no al store desnudo. La superficie muestra acción contextual y accesible sólo cuando existe ese puerto; W11/LEGACY no lo obtienen. No hace falta tocar Activity, SurfaceHost, AdaptiveShell, esquema, principal ni permisos de otros owners.
Usar SetArchived(false) en Workspace con receipt de dominio separado, intención ligada a ID y generación completa, gate, lease y fence real justo antes de COMMIT. Verificar replay/colisión antes de mutar; una nueva intención sólo admite un archivado. Conservar actividad, orden canónico, draft, historial y selección; éxito refresca la proyección sin abrir otra conversación. Denegación requiera lectura canónica para refrescar; estado incierto bloquea reintento ciego y una sesión nueva no hereda permisos. Si un mecanismo adicional exige otra ruta, STOP y reauditar antes de tocarla.

### Siete rutas candidatas exactas, NO READY
1. `v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/kernel/contracts/ConversationWorkspace.kt`
2. `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
3. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
4. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt`
5. `v5/workspace/src/test/kotlin/ar/com/faro/v5/workspace/ConversationRestoreProductTest.kt`
6. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P001BRecentsArchiveAndroidTest.kt`
7. `.github/workflows/faro-v5-product-first-p001b-recents-archive-android.yml`

## B5 · Pruebas diferenciales propuestas, NOT_RUN
- Fixture aislado en ProductFirst, sólo datos sintéticos: preparar 9 no fijados, un fijado y un archivado con borrador/historial mediante las transiciones del owner (puente de tests privado, precedencia de fixture ya existente; sin exponer setter general ni SQL a UI). Verificar siete filas, pin fuera del cupo, orden, exclusión/no duplicación, «Ver todos»/«Ocultar», y abrir anterior con borrador por su ID (no envío implícito). Verificar que el archivado no abre directo, que «Desarchivar» no cambia foco y que después es seleccionable con los mismos datos. Validar semántica y al menos una configuración de fuente grande.
- JVM real del owner: éxito/replay y misma clave con otra identidad/generación; fallo inyectado y revocación antes de COMMIT sin cambio/receipt; rechazo de ID inválido/no archivado; acciones simultáneas con una sola mutación; no altera actividad, activeId, borrador, historial ni permisos. Verificar ruta default sin disponibilidad nueva con el fixture de host pertinente, no suite W11 histórica.
- CI dirigida API35 y XML originales por SHA; no instrumentación física, producción, W11, Auto/Noche, Work/Codex, nuevos owners ni servicios pagos. Exactamente esta propuesta requiere autorización humana por rutas, guard documental SUCCESS, READY independiente, preflight y writer verificado. No certificar B2 sólo por esta auditoría.

## Cola independiente
P0-02 Inicio/Radar conserva la separación ya descrita en `FARO_PRODUCT_PHASE2_P002_P003_P004_INTEGRATION_DELTA_20261209.md`: no arrastrar permisos de lectura de otro launcher ni representar una fuente ausente como dato cero. READ_ONLY hasta su propio alcance. P0-03/P0-04 separados; el lector de Finanzas no debe provocar reconciliación de UNKNOWN.
