# FARO V5 — W05-A3A1C4J1 · B7 PASS SQL16 ticket/journal VALIDATED, XML original 8/8

## B7 — PASS SCOPED DEV, NO SQL16 ACTIVE/CUTOVER

**Unidad** `S4_W05_A3A1C4J1_SQL16_TICKET_VALIDATED_ONLY_DEV`. B1–B5 revalidados contra C4J0 certificado en `docs/v5/FARO_S4_W05_A3_A3A1C4J1_REVALIDATED_SQL16_TICKET_JOURNAL_B1_B5_20261128.md`, blob `18f6326152c3f5244055676c5af4bc97278cd3ec`; guard `46212805593` SUCCESS. Permiso READY exact3 publicado en `8e3d999512b965148e8a17df1771e7cc17fcb770`, guard `46212891069` SUCCESS.

### Secuencia técnica y pruebas sin ocultar fallos
- B6 inicial `22321fbb79f20d83a5dfa79d782efa2e956ebfac`, guard `46213085924` SUCCESS, CI `46213085945` FAILURE en compilación de producción: `BootstrapJournalEntry?` nullable (código original, 0/8 tests NOT_RUN, sin XML).
- RED_FIX1 doc `docs/v5/FARO_S4_W05_A3_A3A1C4J1_B7_RED_FIX1_NULLABLE_JOURNAL_20261128.md`, blob `cadd0bfe5ad32436b0afa43b6cba6c768f61da71`, guard `46213337711` SUCCESS. Código `4b6e5628212afdc645a9569d5b7d98870c16c58a` corrige la nullabilidad sin cambiar semántica; guard `46213436409` SUCCESS; CI `46213436337` FAILURE en compileTestKotlin por import faltante de `CanonicalPreparedPlanEnvelopeVerifier` del runtime, todavía 0/8 tests NOT_RUN, sin XML.
- RED_FIX2 doc `docs/v5/FARO_S4_W05_A3_A3A1C4J1_B7_RED_FIX2_TEST_VERIFIER_IMPORT_20261128.md`, blob `271d4cbe727bfc53f91d91a591d2b3e9d75bc5b7`, guard `46213648702` SUCCESS. Código final `2b4fef300e3d1c292d50316c9bfc2c6d5584cc57` agrega **únicamente** el import al test; fuente SQL16 igual que en RED_FIX1 y workflow exact3 intacto.
- **Guardia del código final `46213754329` — SUCCESS**.
- **CI dirigida `46213754188` — COMPLETED SUCCESS**, code SHA exacto `2b4fef300e3d1c292d50316c9bfc2c6d5584cc57`, preflight exact3 PASS, `:store:generation:test` con ocho casos, y paso `Verify original JUnit XML exact8` SUCCESS.
- **Prueba XML original independiente**: ZIP descargado de GitHub Actions artifact `15290454429` `w05-a3a1c4j1-sql16-validated-ticket-journal-original-xml`, SHA-256 `cbb485879f2b55dbde9fb519f78a7e4050d6c7f84e96598e743be22eba1e412d` (hash local coincide). XML `TEST-ar.com.faro.v5.generation.FaroV5Household16TicketJournalPrepareTest.xml`: **8 tests, 0 failures, 0 errors, 0 skipped**, ocho testcase names únicos, todos empiezan `c4j1`.

### Qué quedó probado
- Selección SQL15 anterior realmente journaled con ticket COMPLETED y testigo C4J0, FBS2v13 original autenticado y pin, SQL16 STAGED SEALED, precedencia exacta de ticket/journal/hash + pointer.
- Ticket SQL16 `FARO_SQL16_EVIDENCE2_PREPARED_V1` publicado atómicamente con digest, op, pointer completo, hashes de archive/fuente/target y hash+op de ticket SQL15; creación/avance idempotente de journal RESTORE PREPARING→STAGED→VALIDATED; reopen y reintento tras crash de ticket o journal sin duplicaciones.
- Pruebas adversariales: passphrase/ciphertext corrupto, reseal, puntero falso/ABA, foreground denegado, journal ajeno, ticket SQL15 previo ausente, ticket SQL16 alterado, root lease ocupado; fail closed. Los tests comprueban que SQL16 no fue seleccionado y el puntero quedó SQL15.
- No se repite ni reclama nuevo Apply host real: ese eslabón está certificado aparte en C4P (2/2, run `46210262254`). El fixture de J1 no equivale a Apply productivo.

### Límites / próxima unidad
**C4J1 B7 PASS SOLO DEV**. NO se creó ningún método `start`, `switch`, `recover` activador, ni SQL16 ACTIVE read host, Apply Cocina o stock, dinero/pagos reales. Android API35 emulator, APK, G15 NOT_RUN. C4J2 global sigue OPEN y requiere nueva auditoría, posible separación entre read-only ACTIVE host y cutover/rollback; ninguno tiene READY heredado.

Consumir permiso actual a BLOCKED y registrar `last_code_review` PASS código final, con este documento/blob. Guard de checkpoint final y writer RELEASED son obligatorios; `main`, V4.4, S2, A1/A2, C3B2/C4P/C4J0 intactos. V2 productiva, stock real, pagos y Auto/Noche OFF.
