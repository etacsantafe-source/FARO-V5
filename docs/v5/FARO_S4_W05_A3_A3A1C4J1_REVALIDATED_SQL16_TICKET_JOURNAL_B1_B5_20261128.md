# FARO V5 · W05-A3A1C4J1 — SQL16 ticket + journal VALIDATED-only · B1–B5 revalidados

Fecha local: 2026-11-28. Rama: work/s3-night-20261102. Base verificada: `25ec3e32a6eb2089dd8574c6e3136d43ced49af7`.
Unidad propuesta: `S4_W05_A3A1C4J1_SQL16_TICKET_VALIDATED_ONLY_DEV`. PREAUDITORÍA DOCUMENTAL: B6/B7 NOT_RUN, no READY hasta guard documental y permiso posterior.
Documento precedente `docs/v5/FARO_S4_W05_A3_A3A1C4J1_SQL16_TICKET_JOURNAL_PREPARE_B1_B5_20261128.md` blob `2f4830f9e516fd62d1944e6f61e4bab2bd3a1df7`; conservado, aunque refleja C4J0 WAIT_CI al redactarse.

## B1 — Pruebas certificadas y brecha exacta

- C3B2 original FBS2v13 SQL16 SEALED STAGED EvidenceOnly 9/9 PASS, run `46207786723`. C4P genealogía real compra10/recepción7 por Review/Apply COMMITTED, SQL15 selected→original V13→SQL16 STAGED: 2/2 PASS run `46210262254`, guard `46210759891`.
- C4J0 certificado B7 PASS tras RED_FIX1 **14/14 PASS** en CI `46211900894`, original XML artifact `15289319497`, código `13fee385a404934f52454114775e55bbb1a6ed7e`, guard del código `46211900854` SUCCESS. Cierre documental en HEAD `25ec3e32a6eb2089dd8574c6e3136d43ced49af7`, guard final `46212365006` SUCCESS, permiso C4J0 consumido BLOCKED y writer RELEASED época2336.
- Puente C4J0 tipado `FaroV5Household15Evidence2DevJournaledCutover.attestCompletedPredecessorForSuccessor` es **read-only**, valida ticket/journal SQL15 COMPLETED, SQL14 previo, hash y pointer completo aunque el único pending sea el sucesor exacto. No reabrir tests SQL15.
- SQL16 `FaroV5Household16PreCutoverReadback.verifyOnly` exige escenario auténtico V13, bytes cifrados originales/pin, origen+sequence y equivalencia cinco stores + seis tablas Kitchen sobre stage SQL16 SEALED, sin cambio de puntero. Bloqueo vigente: no hay ticket SQL16 durable ni journal `VALIDATED` para pasar a la futura etapa C4J2.
- `AGENTS.md`: permiso BLOCKED actual prohíbe B6; este documento NO autoriza código ni SQL16 ACTIVE.

## B2 — Reutilizar sin duplicar

Reusar C4P como evidencia de Apply real sin simular nuevos COMMITTED ni reconstruir los módulos A1/A2, C3B2/C4P/J0. En J1 producción utilizar `FileStorageGenerationLayout`, `FileActiveGenerationPointer`, `FileBootstrapJournal`, `FileRestoreArchiveIdentity`, `MaterialWriteGateQuiescence`, root lock CAS, `FaroV5Household16PreCutoverReadback`, `FaroV5Household13Evidence2DevJournaledCutover.fingerprint`, `BootstrapTransitionPolicy` y el testigo C4J0. Solo tipar operación, ticket versionado durable y guardas estrictas; no copiar base SQLite V4.4, no servicios pagos y no segundo writer.

## B3 — Alternativas y elección

A: activar SQL16 directamente al ver un stage SQL16 sano: DESCARTAR (no ticket/journal/recovery).
B: inventar COMMITTED de Apply o usar ticket SQL15 sin full pointer y hash de ticket SQL14: DESCARTAR.
C: autorizar exclusivamente SQL16 `PREPARING → STAGED → VALIDATED` con ticket inmutable, archive V13 original y root lock, verificar repetición idempotente sin volver a publicar archivos ni cambiar pointer: APROBADO PARA DISEÑO (no B6 hasta READY).
D: SQLite `ATTACH` con WAL como atomicidad multiDB: DESCARTAR, según `https://www.sqlite.org/wal.html`.
Separar J1 journal PRE-SWITCH de C4J2 ACTIVE/recovery/rollback; en esta etapa el método **no puede exponer** `start`, `switch` ni `recover` activador.

## B4 — Contrato bounded exact3 y pruebas

Rutas únicas de futura unidad:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt` (NUEVO): owner root exclusivo, `authorize`/ `inspectPrepared`/ `close`, sin método de activación; ticket V1 SHA256 sobre payload y fields op/full-pointer/target/source/hash original V13/hashes stage+source/hash+op SQL15 predecessor. Ticket fsync + ATOMIC_MOVE + fsync parent, lectura estricta sin links. Journal CREAR/TRANSICIONAR hasta VALIDATED bajo confirmación foreground, sin materialWritesAccepted.
2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16TicketJournalPrepareTest.kt` (NUEVO): usar selección SQL15 por verdadero owner journaled desde el fixture DEV certificado, no ticket SQL15 sintetizado. FBS2v13 restaurado en SQL16 stage con reatado canónico de manifest y SIN fabricar Review/Apply COMMITTED. C4P ya prueba ese eslabón aparte; J1 prueba autoridad de ticket. Tests positivos de repetición/reapertura y negativos de clave/bytes, archive pin, ticket alterado, wrong SQL15 predecessor, pending ajeno, foreground y ABA, sin crear SQL16 ACTIVE.
3. `.github/workflows/faro-v5-s4-w05-a3a1c4j1-sql16-ticket-validated.yml` (NUEVO): Java21, Android SDK sólo para compilar módulo; `:store:generation:test` dirigido, preflight exact3 sobre permiso PADRE; XML JUnit ORIGINAL sin 0/skips/fail y artifact, guard por SHA. El test puede reutilizar fixture SQL15 existente dentro de test source; no exponer puertos fixture a producción.

Los tres son NUEVOS y separados de los flujos antiguos. No modificar `FaroV5GenerationStoreGraph`, parser SQL15, SQLite Reality, C4P ni A2E; no solucionar workflows históricos fuera de permiso. La antigua CI A2C0C2 falla en preflight de su permiso de unidad anterior tras tocar archivo histórico, sin ejecutar tests: no confundir con prueba funcional roja del nuevo J1.

## B5 — Matriz adversarial y puertas

J1-01: SQL15 selected real, ticket+COMPLETED original, stage SQL16 SEALED V13 original y planVerifier canónico; ticket SQL16 durable, journal VALIDATED, pointer SELECTED SQL15 intacto.
J1-02: mismo op, misma archive cifrada, mismo source full pointer/target → idempotencia y lectura del mismo ticket sin segundo journal.
J1-03: clave falsa, ciphertext malformado o resellado, pin ausente, Cocina/5 DB divergentes o sidecars extra → BLOCKED antes de autorizar.
J1-04: SQL15 ticket borrado/corrupto, ticket previo SQL14 distinto, fence/journal SQL15 no COMPLETED, source ABA → BLOCKED.
J1-05: pending de operación ajena, ticket SQL16 sustituido, journal foreign, target/source no coincidente, foreground revocado, host abierto o root lease ocupado → BLOCKED sin aceptar escrituras.
J1-06: crash entre ticket y PREPARING/STAGED/VALIDATED: revalidar identidad exacta, nunca cambiar pointer; introducir fallo después de ticket únicamente en fixture DEV, sin ocultar el journal pendiente.
J1-07: ni `GenerationSwitchCoordinator` ni un read host SQL16 ACTIVE ni plan Apply; esos forman otra unidad C4J2 y otra preauditoría B1–B5. Android API35/APK/G15 NOT_RUN; ni finanzas/pagos/stock real productivo.
J1-08: no emitir B7 PASS sin CI XML original, guard SUCCESS y release del writer.

Secuencia: publicar revalidación → guard docs SUCCESS → emitir READY exact3 con blob/markers B1–B5 y last_code_review C4J0 PASS en commit sólo docs → guard READY SUCCESS → B6 código exact3 con preflight parent y writer CAS → soltar writer antes CI → B7 PASS/RED_FIX documentado, permiso consumido. SQL16 ACTIVE y cutover, V2 productiva/pagos/stock real/Auto/Noche OFF. `main`, V4.4 y S2 intactos.
