# FARO V5 — W05-A3A1C4J2S0 · auditoría técnica de transición física SQL16/WAL

Fecha local: 2026-11-29. Rama: `work/s3-night-20261102`. Base auditada: `4b1c0a2587f9026f0cc4605552402fd16d7f1f6b`.
**Resultado: B1–B5 DELTA DOCUMENTAL, NO READY.** B6 NOT_RUN, B7 NOT_RUN. Esta pieza complementa —no sustituye ni repite— `FARO_S4_W05_A3_A3A1C4J2S_SQL16_REAL_HOST_JOURNALED_CUTOVER_B1_B5_20261129.md`. Las C3B2, C4P, C4J1 y C4J2R mantienen sus B7 PASS acotados.

## B1 — prueba de dependencia exacta y negativa

- El journal SQL16 `FaroV5Household16Evidence2DevJournaledCutover.kt` (blob `dc76380e38ec8d779a265bcf57ca2f5d5234e286`) ofrece solo `authorize`/`inspectPrepared`; en `requireBacking` vuelve a comparar `fingerprint(target, false)` con el hash firmado en el ticket de J1 y exige fase `VALIDATED`, puntero SQL15 original y ausencia de material writes. No existe un recibo durable separado de admisión física pre-switch.
- `FaroV5Household13Evidence2DevJournaledCutover.fingerprint` (blob `53551831015c4711c90dba58b266d747d3d76f19`, líneas 407–432) con `allowEmptyActiveWal=false` **rechaza cualquier `-wal`/`-shm`/`-journal`**. La opción true solo permite WAL sin frames (`-wal` hasta 32 bytes) y `-shm` regular con nlink=1; no acredita, por sí sola, procedencia ni journal.
- `FaroV5GenerationStoreGraph.inspectSql16CandidateReadinessDevReadOnly` (blob `7cdc8963b90984ab155dfef0e2417e42db87dbeb`, líneas 1303–1418) conserva el original SEALED y realiza WAL-aware sobre un *scratch* privado: **no satisface la admisión del archivo canónico físico**. Solo verifica existencia/propiedades de ticket, no reabre semánticamente el ticket con todos sus anclajes.
- `RealityStore.kt` (blob `601239cfc80e73de1f7220cd3a734bbd47d602c2`): `householdStage16ReadOnly` abre con `immutable=1`; el equivalente read-only ACTIVE15 es separado. **No existe ACTIVE16 read-only tipado**. `ActiveSqlitePreflight.kt` (blob `6a4e910ffc12414188649c22f45f32e0da5ea2ab`) abre el original con READONLY sin `immutable`; esto puede crear sidecars.
- Evidencia experimental histórica, NO repetir: CI C4J2R inicial `46258811666` falló 4/5 porque el driver produjo sidecars en original; corrección por scratch y cierre C4J2R `46259822160` XML 5/5, código `6ce4b8f2...`. No extrapolar ese PASS a S0.

## B2 — integración con código existente y V4.4

V4.4 orienta exclusivamente UX de Cocina; no aporta motor de transición WAL/SQLite. Reusar los cinco stores, gate único, lease `finance9-dev-root.lock`, puntero completo `(generationId, sequence)`, J1 ticket, predecessor SQL15 COMPLETED, fingerprint de datos SEALED, `FileBootstrapJournal`, `GenerationSwitchCoordinator` y `ActiveSqlitePreflight`. No reconstruir ticket de J1, no tocar el archivo V13 fuente, no duplicar Apply. S0 prueba acceso físico; S1 (futuro) decide switch/recovery y requiere su propia autorización.

## B3 — alternativas contrastadas (primarias y observación local)

Documentación primaria SQLite:
- https://www.sqlite.org/wal.html — desde 3.22 las bases WAL READONLY pueden necesitar `-wal`/`-shm` existentes, creables o perfil immutable; el modo WAL no hace atómica una operación multi-DB.
- https://www.sqlite.org/uri.html — `mode=ro` y `immutable=1` no son equivalentes: immutable supone que el archivo no cambia y evita locking.
- https://www.sqlite.org/walformat.html — lifecycle real de sidecars, cleanup al cierre y persistencia posible tras cliente read-only.

Alternativas:
1. **Adoptar el scratch R como preSwitch** — DESCARTADA: no prueba el mismo target físico ni su semántica después del CAS.
2. **Abrir el SEALED con immutable o borrar manualmente los sidecars** — DESCARTADA: ignora frames legítimos o altera evidencia y puede borrar metadatos vivos.
3. **Permitir sidecars sin recibo usando `fingerprint(target,true)` indiscriminado** — DESCARTADA: debilita el ticket J1 y no atribuye el cambio al host autorizado.
4. **Registrar de forma durable y ligada a ticket/puntero una fase de admisión a WAL, ANTES de abrir el target original; comprobar solo sidecars y main DB admitidos bajo root lease y gate** — CANDIDATA A ADAPTAR, NO CERTIFICADA. Si el driver modifica bytes de las cinco DB, genera WAL con frames o rompe los invariantes de J1, detener y rediseñar. El diseño debe resistir crash entre escritura del recibo y apertura del primer archivo.

## B4 — contrato mínimo S0 propuesto, condicionado a pruebas

**Separar dos huellas**: `sealedFingerprint` del stage auténtico previo a toda apertura y `physicalAdmission` validada/atribuida mediante nuevo estado durable vinculado a `ticketHash + operationId + prior full pointer + targetId + sealedFingerprint`. Se exige un protocolo idempotente de recuperación: si queda recibo sin lectura, repetir solo la validación; si quedan sidecars vacíos tras caída, comprobar firma, links, headers, origen y ausencia de frames antes de continuar; nunca borrar/quitar sidecars de una DB abierta.

Orden S0 propuesto, sin mutación de puntero: (1) lease raíz y host cerrado; (2) J1 `VALIDATED`, ticket real íntegro, SQL15 COMPLETED, V13 original y source/target certificados, pointer exacto; (3) persistir recibo/estado de preadmisión fsync + parent; (4) abrir el mismo path canónico real de cinco SQLite con READONLY NOFOLLOW y lectura WAL real, no `immutable`; (5) comprobar cinco schemas exactos, integrity/foreign keys, Cocina seis secciones, huella de cada DB, sidecars regulares/nlink=1 y ausencia de nuevos frames materiales; (6) publicar constancia de S0 bajo el mismo lease, revalidar pointer y journal, cerrar conexiones; (7) devolver solo resultado read-only y mantener SQL15 seleccionado. Si no es posible distinguir seguridad de forma verificable: **NO-GO**, no permiso READY.

Las rutas candidatas son **cinco**, NO exact5 ni autorizadas hasta congelar semántica de estado durable:
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt` — validación real de ticket y recibo durable/phase-aware.
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt` — admisión del mismo target canónico bajo lease/pointer.
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt` — perfil SQL16 READONLY WAL-aware tipado sin permisos de escritura.
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16RealPreSwitchHostTest.kt` NUEVO — prueba física exacta y fallas por fase.
- `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0-real-preswitch-host.yml` NUEVO — JVM/XML original y protocolo.

No crear un nuevo `BootstrapPhase` global sin demostrar compatibilidad de `BootstrapTransitionPolicy` y recuperación histórica; preferir constancia scoped si puede probarse sin debilitar el inmutable ticket. El recibo no concede READY para S1 ni sustituye el preSwitchAdmissionPort del coordinador.

## B5 — verificaciones adversariales que faltan antes de READY

- T00 real target SQL16 canónico vs copia: test debe fallar si inspecciona solo scratch o usa `immutable=1`.
- T01 ticket ausente, hash cambiado, operación foránea, predecessor SQL15 no COMPLETED, origen V13 distinto, puntero sequence ABA, target cambiado: **STOP sin side effects**.
- T02 stage SEALED original con cero sidecars; después de una apertura RO real, inventariar bytes de cada DB/sidecar y demostrar identidad durable. Sidecar `-wal` con frames, `-journal`, symlink, hardlink, ACL host falso o journal no reconciliado: **STOP**.
- T03 crash ANTES del recibo, DESPUÉS del recibo y entre aperturas de cinco DB; recuperación idempotente **sin segundo ticket, sin CAS y sin borrado de sidecars vivas**.
- T04 lease ajeno, revocación durante lectura, material write concurrente, pointer cambio temporal y regreso, filesystem error, WAL corrupto, SQLite readonly error: **STOP**.
- T05 cinco stores originales, schemas exactos, quick_check/foreign_key_check y seis secciones Kitchen; sin conexiones escapadas ni stock writes/pagos/Apply.
- T06 CI exacta SHA, XML original, protocolo guard SUCCESS; writer CAS liberado. Android API35/APK/G15 posteriores si corresponden.

**DECISIÓN DEL TURNO:** B1–B5 delta de S0 documentado con causa reproducible y diseño condicionado. **B5 NO-GO para READY hasta demostrar contrato de transición física/recuperación bajo fallo**. B6/B7 NOT_RUN, J2S1 NOT_READY. V2 productiva, stock real, pagos, Auto/Noche y SQL16 ACTIVE/cutover permanecen OFF. Próximo: validar la semántica del recibo durable contra el código exacto y diseñar fixture de prueba S0; solo entonces emitir READY individual por rutas cerradas.
