# FARO V5 — B3C3C1A original SQL15 ticket + RESTORE fence, B7 PASS XML72
Fecha 2026-12-01. Unidad: `S4_W05_A3A1C4J2S1B1D2B0B3C3C1A_HISTORICAL_SQL15_TICKET_FENCE_READONLY_DEV`. Rama `work/s3-night-20261102`.
**B7 PASS ACOTADO Linux/JDK21 DEV inerte, NO B3C3C1 global ni SQL16 ACTIVE.**

## B7 — procedencia original
- Auditoría B1–B5 corregida `docs/v5/FARO_S4_W05_A3_B3C3C1A_ORIGINAL_SQL15_TICKET_FENCE_B1_B5_20261201.md` blob cbd688afae7c06b5ce8c955a4d4cdd600312dbaf; el ticket SQL15 original usa exactamente `FARO_SQL15_EVIDENCE2_CUTOVER_V1`, constatado en código histórico. B5 GO sólo para lectura previa/actual original de ticket y replay fence bajo owner Maintenance. Preauditoría inicial guard 46676647283 SUCCESS, corrección  a7c93b628ffc45f0f8fcb1d3dc50160d4ec5e251 y permiso READY final `81fdb826a674e25746f6edc8a520b98550b124e1` guard 46677631070 SUCCESS.
- B6 commit `958060324a166d1be84d3009ffce5fa9a808f028`, padre READY exact4 y mensaje FARO-UNIT exacto. Rutas y blobs: reader `66240236640f75aec8ff6a845c4a89f50fc03746`, owner `80dd69580fae2bac3a1c80f5cf603dd47c1b90ad`, test `a09cc5a57a4b17a74cbd50959c71acfabd369166`, workflow `227b6aa0e158edfccdfaf9de74c9d7b79b9bb748`. Sin otras rutas, sin alteración de C4J1/ledger/store/generation ni schemas.
- Guardia código run `46678591179`: completed SUCCESS SHA exacto `958060324a166d1be84d3009ffce5fa9a808f028`; workflows históricos SKIPPED no se convierten en PASS.
- CI original `46678591593`: completed SUCCESS SHA exacto `958060324a166d1be84d3009ffce5fa9a808f028`, job `142753296162`, preflight exact4 PASS, Gradle/JDK21 SUCCESS y verificador XML original PASS.
- ZIP original artifact `15503682733`, nombre `faro-b3c3c1a-sql15-ticket-fence-xml72`, ZIP SHA256 `7ff966898de4431e57e246f45e9a70977f4e2b444a5bb4a38195b7e9e0c05c08`; descargado y hasheado independientemente. Contiene exactamente un XML `TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml`, SHA256 `7ed5d17db7ce520ff4de54fbe756e767be89525c967e6c954d33ca4da770abbf`.
- XML independiente: tests=72, failures=0, errors=0, skipped=0, 72 nombres únicos. Distribución B3B2 16, B3C0 12, B3C1 12, B3C3A 9, B3C3B 8, B3C3C0 8, **B3C3C1A 7 nuevos**. No 72 tests nuevos.

## Alcance y fallos que ahora niega
Siete tests nuevos caracterizan ticket SQL15 original compatible, owner vivo, origen FULL y fence RESTORE; rechazan ticket ausente, checksum corrupto, hash previo del J1/INTENT coherentemente falso, fence ausente, MIGRATION que intenta hacerse pasar por RESTORE, target SQL15 ajeno incluso con hash coherente. La lectura no crea carpetas ni modifica árbol en el test positivo. Owner conserva FileLock, SDS+NOFOLLOW y comparaciones de ticket/journal/fence antes/después sin exportar canal ni grant. Los cinco DB sintéticos del fixture NO prueban SQLite físico, integridad historical SQL14 ni WAL semántico real.

## Límites, NO-GO y siguiente secuencia
Falta SQL14 predecessor ticket/fence histórico completo, verificación de WAL físico source SQL15+target SQL16 con sidecars reales, host no cooperativo, puente intransferible C4J1, root CAS full y Android. El experimento S0A XML3 de sidecars ya B7 PASS, NO repetir. B3C3C1B debe tratar antecedentes SQL14 y después B3C3C1C lectura SQLite/WAL owner-bound sin mkdir/CREATE/lease crudo; cada delta tendrá B1–B5, permiso y B7 propios. D2B1/C4J1, PRE/POST real y SQL16 ACTIVE continúan NO-GO.
**Cerrar este READY a BLOCKED; writer RELEASED al final, sin activar V2 productiva, pagos, stock real, Apply, Auto/Noche, sin tocar main/V4.4.**
