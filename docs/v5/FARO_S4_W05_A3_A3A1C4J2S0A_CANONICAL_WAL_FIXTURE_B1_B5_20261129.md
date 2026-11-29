# FARO V5 W05-A3A1C4J2S0A — experimento controlado de apertura SQLite física

Unidad: `S4_W05_A3A1C4J2S0A_SQL16_CANONICAL_RO_WAL_FIXTURE_DEV`. Fecha local 2026-11-29. Base HEAD: `149fe3986cda61c49ebffc56a991f0d83362833b`.
**B1–B5 PREAUDITADOS SOLO PARA DOS RUTAS TEST/CI. B6 NOT_RUN. B7 NOT_RUN. PERMIT BLOCKED; NO READY EN ESTE DOCUMENTO.**
Alcance explícito: prueba de factibilidad, NO solución de transición WAL ni certificación de C4J2S0, no host de producción.

## B1 — evidencia y criterio binario
- S0 está BLOQUEADO: `FARO_S4_W05_A3_A3A1C4J2S0_SQL16_PHYSICAL_WAL_TRANSITION_DEPENDENCY_AUDIT_20261129.md` blob `957fed64303e6b4f03302086c27cae73eb399732`, guard `46264873357` SUCCESS. Necesitamos medir el driver bundled en **el mismo path físico** del stage SQL16 de test, con una J1 real validada y puntero SQL15 intacto.
- C4J2R B7 PASS 5/5 XML CI `46259822160` ya certifica scratch, NO repetir. Reusar fixture J1 test ya certificado (`FaroV5Household16TicketJournalPrepareTest`, blob `06a267004665e6058af2c99d79fcbe966bac4000`) vía reflexión únicamente en test (el patrón existente en `FaroV5Household16WalReadinessTest`, blob `b91337f45592d567c809987f807dc87789dcafd1`).
- El ticket J1 exige `fingerprint(stage,false)`; éste rechaza sidecars. El preflight `ActiveSqlitePreflight.requireAll` lee WAL real con SQLITE_OPEN_READONLY NOFOLLOW, mientras `householdStage16ReadOnly` usa immutable=1. No confundir ambos.
- Microexperimento local Python SQLite 3.46.1 (no Android, ni BundledSQLiteDriver): WAL preexistente luego del cierre dejó solo main DB; la apertura `mode=ro` sobre el archivo real produjo `-wal` de 0 B y `-shm` de 32768 B, sin cambio de hash main DB. **No es B7 ni prueba de SQLite driver FARO.**

## B2 — comparación sin duplicaciones
- V4.4 solo es referencia de UX Cocina y no añade contrato de WAL. Mantener S2/S3, V4.4, main y J1/C4J2R sin modificación.
- Reutilizar cinco DB del fixture J1 y la apertura existente `ActiveSqlitePreflight`; no crear servicio, controller, ledger, ticket, backup o nuevo plan de transacción en S0A. Rutas SOLO test y workflow.

## B3 — fuentes y alternativas
- https://www.sqlite.org/wal.html : SQLite WAL READONLY puede generar o requerir sidecars.
- https://www.sqlite.org/walformat.html : SHM no es un archivo de datos durables; su contenido se recalcula, puede sobrevivir sin cierre limpio.
- https://www.sqlite.org/uri.html : `immutable=1` no es equivalente a `mode=ro`.
- https://sqlite.org/forum/info/85cbc242b1a3d801 : experiencia externa concreta de archivos WAL/SHM persistentes tras apertura readonly y cierre; referencia no prueba FARO.
- Alternativa A: usar datos de scratch de R: DESCARTAR para esta hipótesis, ya probado, no abre canónico.
- Alternativa B: hacer directamente S0 entero con recibo: POSPONER, falta medir sidecars con driver Bundled y sus postcondiciones.
- Alternativa C: **test limitado en canónico de @TempDir**: ADAPTAR, sin código funcional y sin permiso ACTIVE. El microexperimento Python es solo REFERENCIA.
- Hipótesis falsable H1: `BundledSQLiteDriver` abre la DB original WAL mode READONLY sin alterar main DB y crea sólo sidecars efímeras sin frames. H2: el ticket J1 deja de aceptar la etapa luego de aparición sidecar, aun con mismo puntero SQL15. H3: todo rechazo deja puntero/journal intacto.

## B4 — contrato exact2 TEST-ONLY y límites
Unidad S0A, paths fijos:
1. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16CanonicalWalProbeTest.kt` NUEVO. Tres casos independientes: (i) abrir realmente las cinco DB canónicas con `BundledSQLiteDriver SQLITE_OPEN_READONLY | SQLITE_OPEN_NOFOLLOW`, comprobar user_version, quick_check, foreign_key_check, Kitchen seis secciones y hashes main antes/después; validar WAL sin frames, sidecars regulares/no hardlinks, pointer SQL15 y J1 `VALIDATED`. Test demuestra que J1 no puede permanecer SEALED tras sidecars si aparecen; (ii) sidecar symlink/hardlink preexistente rechazada antes del primer open; (iii) pointer ABA y/o lease ocupado rechaza antes de tocar SQLite. Si driver no crea sidecars, H1 queda refutada y test reporta evidencia real, no forzar una salida.
2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0a-canonical-wal-probe.yml` NUEVO: GitHub Actions Java21 + Android SDK de Gradle, task `:store:generation:test` con el único test nuevo y XML original, gate de permiso HEAD^ READY exact2, fallo si suite/contador no corresponde; `FARO-UNIT` en commit de código.

El test no es API de producto, no edita `v5/**/main/**`; no activa SQL16, migraciones, cutover, rollback, stock, pagos, ni V2 productiva. El directorio `@TempDir` contiene solo fixtures sintéticos. La apertura WAL puede escribir sidecars en *ese fixture*: esto es el objeto explícito del experimento.

## B5 — adversarial antes de emitir READY
- Verificar HEAD exacto, root fixture privado temporal, J1 real VALIDATED, SQL15 COMPLETED, cinco main DB SEALED y ticket antes de probe.
- Verificar la misma ruta `stage.directory` a través del test; no aceptar `copy()`, `immutable=1` ni simulación.
- Tomar root lease real y gate; pin full pointer; rechazar symlink/hardlink de DB o sidecar y journaling ambiguo. Tras apertura, no borrar sidecars manualmente: dejar observado el estado para mostrar la brecha.
- Si el driver produce `-wal` con frames (>32 B), si se altera el hash de DB, hay fallo de integrity, o no pasa la lectura física: **RED/NO-GO**, no relajar assertions.
- Si falla runner por CI infra, detener y auditar B2/B3; no conceder B7 sin XML. No inventar pruebas Android API35 ni APK.
- El test positivo muestra **un fenómeno**, no autoriza el recibo durable ni S0B/S1. Nunca emitir S0 READY por PASS de este test; las fases durables/crash recovery siguen NOT_VERIFIED.

**Resultado B5: APTO PARA PERMISO EXCLUSIVAMENTE DE DOS ARCHIVOS DE PRUEBA, sujeto a guard documental SUCCESS. NO READY para código funcional de producción.** V2 productiva, Auto/Noche, SQL16 ACTIVE, cutover, stock real y pagos permanecen OFF.
