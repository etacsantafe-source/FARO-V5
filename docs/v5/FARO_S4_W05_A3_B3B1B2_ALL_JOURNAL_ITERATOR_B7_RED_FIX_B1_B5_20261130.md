# FARO V5 — W05-A3 B3B1B2 — B7 RED_FIX y B1–B5 diferencial de corrección

Fecha 2026-11-30 Argentina; rama `work/s3-night-20261102`; B6 fallido `e2cc7ce2907a80cc4b4f1a83a026e3309cd47452` unidad `S4_W05_A3A1C4J2S1B1D2B0B3B1B2_ALL_JOURNALS_READONLY_DEV`. Esta es una **auditoría de incidente**, no un PASS ni un nuevo READY.

## B1 — reproducción y causa exacta
- B1–B5 original B3B1B2 `FARO_S4_W05_A3_S1B1D2B0B3B1B2_ALL_JOURNAL_OPERATIONS_READONLY_B1_B5_20261130.md` blob `75a4e88d93bbb41d335d01b7f0f4354ed29211b0`, guard `46552538831` SUCCESS; READY exact3 en `6475013f2ffcd88fa2c773ba0572db230acf3e1b`, guard `46552707158` SUCCESS.
- B6 commit `e2cc7ce2907a80cc4b4f1a83a026e3309cd47452`, exact3 paths, `FARO-UNIT` válido; guard `46553074164` **SUCCESS**, workflow histórico B3B0/B3B1B0/B3B1B1 `SKIPPED` esperado.
- CI `46553074354` **FAILURE**, módulo `:maintenance:test` compiló pero dejó **77 PASS, 2 FAIL de 79**. Archivo original `faro-b3b1b2-all-journal-original-xml-79`, artifact ID `15441204182`, SHA-256 ZIP `8fb4035d84081c15ea0eb740d6557b93bda923c827099a67b1404d1245b5aa34`. XML original `Sql16DevAllJournalOperationsReadOnlyT2Test` tests21 failures2; las cuatro clases históricas 14+14+12+18=58 PASS.
- Casos fallidos `b3b1b2AllFourOperationsIncludesTerminalPhasesAndPreservesTree` (línea 73) y `b3b1b2SelectsLatestOfEveryOperationAndSortsById` (línea 96): excepción **java.lang.IllegalStateException: Iterator already obtained** en `sun.nio.fs.UnixDirectoryStream.iterator`, invocada por `readRelative()` sobre el `SecureDirectoryStream` del journal ya iterado una vez por el scan. No es corrupción de journal ni problema de SQL16/owner, es un bug de consumo del iterador al reutilizar el mismo descriptor.
- Writer comprobado `RELEASED` epoch 2534 antes de verificar CI; no hubo segundo commit funcional con fallo rojo.

## B2 — reutilización sin repetir historia
Mantener `FileSql16DevExistingRecordSnapshotReader.readRelative`, `BootstrapJournalCodec`, `MaintenancePathIdentity`, guard B3B0/B3B1B0/B3B1B1 y el esquema binario previo. No reabrir C4J1, V4.4, Ledger, SQL16 ACTIVE o las auditorías B1–B5 integrales. Este fallo es **solo** de iterador SDS Linux/JDK21 y tiene corrección localizada.

## B3 — alternativa técnica
La documentación Java21 de `SecureDirectoryStream`/UnixDirectoryStream no garantiza repetir iteradores para el mismo stream; el provider observado lanza `Iterator already obtained`. Opción **ADAPTAR**: después de descubrir nombres con un descriptor SDS, abrir para **cada prefijo** un NUEVO `bootstrap.newDirectoryStream(Path.of("journal"), NOFOLLOW_LINKS)`, comprobar fileKey de directorio igual al descriptor inicial y pathname, invocar `readRelative` una sola vez en ese descriptor nuevo y cerrarlo; conservar chequeo de bootstrap/journal, cap4096, hash, secuencia, hardlinks, corruptos y demás tests. El coste de múltiples iteraciones es acotado por 4096 files; la API sigue siendo DEV/inert y no reclama snapshot atómico ante writers concurrentes. Descartar `iterator()` dos veces en mismo objeto, reemplazar SDS por Path, omitir preflight, o tragar excepción y devolver lista parcial. Refactor amplio para mover lectura interna a otro helper se descarta aquí por radio de regresión innecesario.

## B4 — red fix exacto y aceptación
Red-fix B6 en **mismas tres rutas**, no se agregan rutas:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt`: reabrir SDS journal por prefijo, verificar fileKey anterior y posterior; mantener operaciones inertes.
2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevAllJournalOperationsReadOnlyT2Test.kt`: agregar adversarial genuinamente nuevo de tres operaciones y latest intercalado, evidencia anti regresión del bug (de 21 a 22 tests nuevos).
3. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b1b2-all-journal-readonly.yml`: actualizar verificador XML (22 nuevos +58 impactados = **80**), archivo original y marcador/artefacto nuevos; conservar preflight exact3 y FARO-UNIT. Tests históricos 58 impactados deben volver a pasar pues cambió su lector. **No inventar PASS** antes de XML real.

## B5 — B5 GO condicional solo corrección RED
Después de publicar **este** doc y recibir guard documental SUCCESS, emitir READY NUEVO exact3 mismo unit/reviewed HEAD con B1–B5 markers de este blob, guard READY SUCCESS, reacquirir writer CAS y implementar B6 red-fix exact3. Si no pasa en CI, repetir B7 RED_FIX. STOP si root/journal descriptor pierde identidad, se requiere otra ruta, se toca el codec original, owner/SQL16 ACT, se altera el formato durable o falla una suite histórica. No convertir el inventario en credencial de owner, no asumir exclusión/atomicidad en escaneo.

## B7 — disposición de fallo y permiso consumido
**B7 RED_FIX CONFIRMADO**, fuente B6 `e2cc7ce2907a80cc4b4f1a83a026e3309cd47452`, guard `46553074164` SUCCESS pero CI `46553074354` FAILURE (77/79 JVM). No publicar PASS ni otorgar permiso directo. Consumir el permiso anterior READY→BLOCKED con `last_code_review.result=RED_FIX` y evidencia blob de este documento. El cierre rojo está correctamente documentado y obliga a otro guard y READY exact3 para cualquier próxima escritura de código. Writer liberar inmediatamente tras checkpoint. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche y G15 OFF; B3B1B global NO-GO.
