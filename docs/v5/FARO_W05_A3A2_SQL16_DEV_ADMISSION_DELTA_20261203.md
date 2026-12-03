# W05-A3A2 · Revalidación de entrada SQL16 DEV (NO-GO para el CRUD)

Fecha: 2026-12-03. HEAD auditado: `bf8c33d1c7913e7ef0649e69dcef451d639635d9`, rama `work/s3-night-20261102`. No se modifica el permiso consumido de P2 ni se abre B6.

## B1 — Evidencia vigente
- Guardia del HEAD 47161899497 SUCCESS; permiso funcional BLOCKED y rutas vacías. P1 y P2 no se reabren: P2 21/21 y hardening 4/4, en Linux/JDK21, mantenimiento DEV aislado sin Apply.
- `Sql16DevBootstrapCutover.kt`: START_OR_RESUME termina en SWITCHED_NO_WRITES; readState exige materialWritesAccepted=false y árbol sellado exacto más registros de transición. Un CRUD no puede usar esa imagen como almacén activo ni se puede considerar un recibo de activación el resultado SWITCHED.
- `FaroV5GenerationStoreGraph.kt` ofrece inspecciones SQL16 WAL-aware, no un grafo SQL16 de Apply autorizado. `RealityStore.kt` tiene lector SQL16 y writers DEV de stock anteriores. `S4W05StockConsumptionDevApplyHost.kt` abre la ruta SQL15; no puede transferir su autoridad a SQL16.
- Los cuatro IDs N-037 (recipe.save, recipe.delete, meal.plan, meal.cancel) existen en contract-baseline.tsv. Son declarativos, no ejecutores. Las seis tablas SQL16 existen; `RealityHousehold16KitchenRowsPort.kt` restaura bajo fence de staging inactivo o captura en lectura. No es un writer de negocio.

## B2 — Reutilización
Conservar A3A2 B1–B5 histórico, catálogo existente, Review/Workspace, AtomicApply, recibos, Undo, recovery y ownership Household. Reusar el cierre verificado y la cuarentena de los hosts con lease raíz de P1. No importar V4.4 ni repetir P2.

## B3 — Alternativas
No usar el port de restore como CRUD, copiar SQL15 cambiando sólo la versión, fabricar COMPLETED/materialWritesAccepted ni permitir que un flag de runtime simule la barrera durable. Siguiente unidad candidata: puente de admisión material SQL16 DEV explícito, separado del CRUD. Extender por contrato las garantías vigentes; no relajar la verificación del sello de P2 ni abrir la autoridad para otros owners, stock o producción.

## B4 — Dependencia mínima para reanudar
Diseñar y preauditar el puente antes de fijar rutas READY: root lease auténtico y revocable; puntero completo, ticket y fences del mismo root; transición durable que impida rollback antes de exponer un writer; reinicio coherente tras la transición; grafo de cinco almacenes con cierre verificable; primera transacción de aceptación DEV con recibo auténtico y sin tocar los originales. Las rutas a confrontar son el dueño `FileSql16DevRootLeaseOwner.kt`, la máquina `Sql16DevBootstrapCutover.kt`, el grafo de generaciones y la entrada RealityStore; esta lista no otorga permiso. Revisar por separado el alcance Android/API35, porque P2 no certifica ese host.
A3B0 READ_ONLY: el escalado determinista de `HouseholdRecipePreview.kt` es reutilizable; no convierte disponibilidad UNKNOWN en cero. La integración debe reconciliar inventario recibido menos reservas desde una lectura coherente y pinneada a la misma generación. No publicar A3B0 antes de A3A2 B7: así lo exige el roadmap.

## B5 — Dictamen
NO-GO para el paquete CRUD en este HEAD. La primera prueba faltante es una apertura material SQL16 DEV real y recuperable, que no pueda retornar a SQL15 desde el primer instante en que permite escribir. Probar caída antes/después de la barrera, ABA/puntero ajeno, revocación, rechazo cuando el cierre es incierto y aislamiento de originales. Sólo después de B5 GO del puente, guardia, READY exacto y B7 propio se revalida el READY del CRUD.
No se ejecutó B6 ni CI funcional nueva. Mantener BLOCKED sin rutas; W05 no está cerrado. SQL16 productivo, V2, pagos, stock real, Auto/Noche y Apply automático OFF.
