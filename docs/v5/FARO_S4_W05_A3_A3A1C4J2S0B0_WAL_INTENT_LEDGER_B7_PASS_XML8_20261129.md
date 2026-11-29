# FARO V5 — S0B0 B7 PASS · registro durable de intención SQL16 WAL

Fecha local: 2026-11-29. Unidad `S4_W05_A3A1C4J2S0B0_SQL16_WAL_INTENT_LEDGER_DEV`. Código final exacto `7c503e26cfcb233f4fb545b8f399de4af8f17f5a`.

## B7 — auditoría final de la unidad S0B0
- Preauditoría B1–B5 documental `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B0_WAL_INTENT_LEDGER_B1_B5_20261129.md` blob `ac2c9aa03b59ea7b8bbf641860147122ab9c3ad8`, guard `46279962829` SUCCESS, permiso original READY exact3 (main maintenance, test generation y workflow).
- B6 base `856926590e335997e4b2c9a1d2fbdc0093af152d` no pasó compilación, CI `46280262717` FAILURE `maintenance:compileKotlin` por dos companions. Guardia del código `46280262639` SUCCESS; B7 RED_FIX1 documentado (NO XML).
- B6 RED_FIX1 `2926584ddb367763d213d14a43f4e4a05daf6f8e` corrigió Kotlin y tuvo guard `46280665764` SUCCESS, pero workflow incluyó test fuera de permiso exact2: CI `46280665739` FAILURE preflight STOP; B7 RED_FIX2 documentado (NO XML).
- B6 RED_FIX2 final `7c503e26cfcb233f4fb545b8f399de4af8f17f5a` modificó **solo workflow** con preflight exact1, conservando fuente y los ocho tests; CI dirigida `46280939179` **COMPLETED SUCCESS** job `141402716634` **SUCCESS**. Log confirma `FARO_PROTOCOL_PREFLIGHT_PASS` contra padre READY exact1, `BUILD SUCCESSFUL` y `S0B0_WAL_INTENT_XML_PASS (8, 0, 0, 0)`.
- XML JUnit ORIGINAL (8 tests, 0 failure, 0 error, 0 skipped) preservado como artifact ID `15318277137` de GitHub Actions. No convertir intentos previos sin XML en PASS.
- Guardia código final `46280939198`: **COMPLETED SUCCESS** en código SHA exacto `7c503e26cfcb233f4fb545b8f399de4af8f17f5a`. Writer liberado entre cada publicación y CI; epoch 2369 RELEASED antes de B7, liberar 2370 al cerrar checkpoint.

## Contratos efectivamente certificados
1. `FileSql16WalIntentLedger` nuevo (maintenance) produce exclusivamente `Status.INTENT_ONLY`, bajo root lease exclusivo + material gate; no contiene `start`, `recover` switch, `markVerified`, `GenerationPreSwitchAdmissionPort`, stock writer, pagos ni Apply.
2. Liga un recibo seq=1 inmutable a J1 ticket con comprobación de SHA payload/datos, identidad op+full SQL15 pointer+source+SQL16 target, archiveHash y predecessor; exige SQL16 SEALED en primera intención, J1 journal RESTORE VALIDATED, sin material writes, no replay fence y 5 stores con fingerprint original.
3. Tras crash/reinicio, permite reabrir solo el mismo INTENT bajo root lock, sin duplicar registro; admite únicamente sidecars vacíos/metadata con `-wal` de hasta 32 bytes y sin `-journal`, impide sidecar symlink/hardlink y cambios de bytes de DB, ticket, journal o puntero.
4. Ocho pruebas JVM certifican persistencia+idempotencia/restart, crash inyectado tras publicación, ticket alterado, full pointer ABA, symlink y hardlink, WAL frames materiales, root lease ocupado y journal no VALIDATED. Estas son pruebas del ledger sintético con fixture J1 auténtico, NO del proceso Android físico.

## Límites y siguiente gate
**B7 PASS SCOPED DEV INTENT_ONLY**, no B7 de S0B global. Este registro NO demuestra que una conexión de SQLite haya inspeccionado el host físico después del INTENT ni que la transición `VERIFIED` soporte crash entre cinco DB y sidecars. La futura **S0B1** debe hacer B1–B5 independientes de admisión física real, usar el mismo original J1 y ticket, inspeccionar 5 schemas y Kitchen 6 secciones, emitir constancia durable solo si la lectura realmente ocurrió, rechazar WAL con frames, fallas de interrupción o ABA y mantener SQL15 seleccionado. S0B1 no tiene READY; S0B0 permiso se consume a BLOCKED.
V2 productiva, SQL16 ACTIVE/switch, stock real, pagos, Auto/Noche, G15, main/V4.4 y datos reales intactos.

**Resultado final: S0B0 B7 PASS scoped 8/8**. Cerrar puntero documental, confirmar guard de checkpoint y writer RELEASED.
