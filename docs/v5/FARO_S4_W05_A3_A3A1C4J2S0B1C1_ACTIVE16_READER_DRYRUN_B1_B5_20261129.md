# FARO V5 — W05-A3A1C4J2S0B1C1 · B1–B5 lector SQL16 WAL-aware compatible con ACTIVE (DEV-only)

Fecha local 2026-11-29; rama `work/s3-night-20261102`; HEAD base `92e2c1770b52d1eba4aad0417de5370110002191`.
Unidad exacta: `S4_W05_A3A1C4J2S0B1C1_SQL16_ACTIVE_COMPAT_READ_PROFILE_DEV`.
**B1–B5 DOCUMENTALES, NO READY hasta guard propia, B6/B7 NOT_RUN.** No se selecciona SQL16: sólo prueba previa de que el mismo archivo físico canónico puede abrirse con perfil que *sería compatible* con el lector ACTIVE. Este documento NO da autorización para `GenerationPreSwitchAdmissionPort.canOpenAsActive`, cambio de puntero, bootstrap SWITCH_PREPARED o S1.

## B1 — evidencias y brecha concreta
1. S0B1C0 cerrado B7 PASS scoped: código `bd04d1d14229643dbd1b5a56cf40e175be5ad6a6`, CI JVM `46306269123` SUCCESS (XML JUnit original 12/12, artifact `15328066365`), guard funcional `46306269058` y cierre documental `46306772255` SUCCESS; checkpoint `92e2c1770b52d1eba4aad0417de5370110002191`; writer remoto RELEASED epoch2384; permiso BLOCKED. No repetir S0A/S0B0/S0B1A/S0B1B/S0B1C0.
2. `RealityStore.kt` blob `601239cfc80e73de1f7220cd3a734bbd47d602c2`: `householdStage16ReadOnly` usa URI `immutable=1`, no apto para archivos ACTIVE con WAL. Existe `householdActive15DevReadOnly` con `SQLITE_OPEN_READONLY|NOFOLLOW`, fence y material gate, pero NO `householdActive16DevReadOnly`. `isPlanningBackupSchemaMounted` no reconoce ACTIVE16.
3. `RealityHousehold16KitchenRowsPort.kt` blob `9e322de15026507c4aa082b2987a72c1a9030c5a` ya valida seis secciones, recibos COMMITTED, integridad de filas, caps; su `capture` es privado, por lo que RealityStore no puede fotografiar las seis secciones EN SU MISMA transacción activa.
4. `FaroV5GenerationStoreGraph.kt` blob `cbd9490621c4e66e8a519cc53d3f834aa866e74d` tiene una ventana S0B1C0 de ledger+root lease+recibo+cinco DB, sin nueva autoridad. Se puede extender con otra ruta DEV-only sin modificar la función ya certificada. `ActiveSqlitePreflight.requireAll` abre cinco archivos con READONLY+NOFOLLOW y valida schemas exactos, FK y quick_check.
5. `SingleProcessMaterialWriteGate` (`MaterialWriteGate.kt`, blob `27dac274e63e228204e444a36b890a53c4572ff5`) usa ReentrantReadWriteLock; el mismo thread que sostiene mantenimiento exclusivo puede anidar una lectura con `withMaterialWrite`. La ruta debe seguir fence y cerrar RealityStore dentro de la ventana de INTENT; no prolongar sesiones.

## B2 — comparación y activos reutilizables
V4.4 sólo referencia UX Cocina; su SQL y migración NO se portan. Reutilizar S0B1C0, `FileSql16WalIntentLedger`, S0B1B receipt original, `RealityHousehold16KitchenRowsPort.capture` (exponer únicamente método interno para una conexión ya validada), `RealityStore` activo SQL15 para el patrón read-only, `ActiveSqlitePreflight`, `KitchenSchema.requireDefinitions`, y la fixture J1/SQL15/SQL16 existente. No crear segundo actor de Reality/Evidence ni nuevas APIs pagas.

## B3 — alternativas y decisión
Fuente técnica: SQLite WAL `https://www.sqlite.org/wal.html`, URI `https://www.sqlite.org/uri.html`, WAL format `https://www.sqlite.org/walformat.html`. En WAL, `immutable=1` omite detección de cambios y no sirve para un ACTIVE mutable; abrir readonly puede crear `-wal/-shm` y exigir lease/fingerprint.
- A) Reusar la apertura sealed16 `immutable=1`: DESCARTAR (WAL ignorado).
- B) Convertir S0B1C0 en un booleano `true` de preSwitch: DESCARTAR (no valida host activo ni operación en puerto).
- C) Añadir un modo **exclusivo** `householdActive16DevReadOnly` en RealityStore, lectura con WAL+NOFOLLOW y `query_only`, ninguna opción writable; snapshot Kitchen en la MISMA conexión/BEGIN DEFERRED; verificar estado en constructor y snapshot; combinar con recibo S0B1B y lectura cinco DB en **una sola ventana de ledger**: ADAPTAR sujeto a JVM y negativos.
- D) Implementar S1 switch/start/recover/rollback en la misma unidad: DESCARTAR (fuera de alcance).

## B4 — unidad mínima y cinco rutas exactas propuestas
**NO READY previo a guard; rutas B6 cerradas para una sola unidad:**
1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`: nuevo parámetro `householdActive16DevReadOnly: (() -> Boolean)? = null` por defecto OFF. Validación mutua con stage16/active15 y todos los writers, modo driver `SQLITE_OPEN_READONLY|NOFOLLOW` con gate/fence, `PRAGMA foreign_keys=ON`, `PRAGMA query_only=ON`, esquema16 exacto+Kitchen; método `snapshotActiveHousehold16KitchenForTrustedHost` con BEGIN DEFERRED/ROLLBACK bajo fence, sin otro puerto de escritura.
2. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenRowsPort.kt`: exponer `internal fun captureConnectionForActiveReadOnly(db:SQLiteConnection)` con cuerpo existente `capture(db)`; sólo misma conexión, sin nuevo SQLite opener ni API Apply.
3. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`: nuevo `internal inspectSql16ActiveCompatibleReaderDryRunDevOnly` con mismo root lease de ledger, inspect-only recibo antes/después, preflight cinco archivos físicos y Kitchen, abrir/cerrar `RealityStore` en modo ACTIVE16 read-only (no seleccionado), comparar snapshot con Kitchen ya leída, mantener SQL15 pointer/journal VALIDATED, retornar enum DEV_ONLY y nunca bool.
4. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16ActiveCompatibleReaderTest.kt` NUEVO: fixture J1 de S0B1B, pruebas positivas de seis secciones y negativos bajo root lease; no reejecutar históricos.
5. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c1-active-compatible-reader.yml` NUEVO: permiso READY exact5 parent, preflight protocolo, JVM dirigido + XML original, artifact y guard.

## B5 — adversariales, límites y STOP
- P01 lector real sin immutable=1: pruebe `SQLITE_OPEN_READONLY` y seis secciones Kitchen en misma transacción; carpeta original sin scratch y cinco schemas exactos; SQL15 sigue puntero seleccionado, journal VALIDATED y sin replay-fence.
- P02 falta/alteración de recibo J1/INTENT, operationId extraño, origin full pointer ABA, target cambiado, sidecar WAL >32 bytes, enlace simbólico en BD/sidecar y root lease ocupado => rechazo, sin nuevo recibo/puntero.
- P03 revocación `ownerAdmission` antes y después del constructor ACTIVE16, durante snapshot o después; contrato retornará excepción, no PASS.
- P04 intento de activar flag ACTIVE16 simultáneo con flag STAGED16, ACTIVE15 o cualquier writer => rechazo al construir; sin ruta SQL16 READWRITE; `query_only` y SQLite readonly físico rechazan mutación.
- P05 crash inyectado antes y después de la sesión: sin journal nuevo ni modificaciones durables a cinco main DB; recuperación obliga a volver a leer con lease, nunca confiar en sesión vieja o `true` almacenado.
- P06 CI dirigida contra SHA exacto, XML original sin skipped/fallos, guard independiente; no confiar en CI históricas red por triggers ajenos. Si ocurre regresión, RED_FIX de esta misma unidad.
- P07 **NO-GO explícito** para autorización de `GenerationPreSwitchAdmissionPort`: su interfaz `canOpenAsActive(kind,target)` no liga operationId ni full pointer. Aunque esta lectura pase, debe haber unidad posterior S0B1C2 (puerto ligado a operación y recovery) y S1 independiente.

V2 productiva, SQL16 ACTIVE real, stock real, pagos, S1, Auto/Noche, Android API35/G15, main y V4.4 se mantienen OFF/intactos. Esta preauditoría no otorga READY; una guardia documental SUCCESS autoriza evaluar el permiso exact5, NO autoriza switch.