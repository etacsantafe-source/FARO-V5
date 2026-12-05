# FARO V5 — B3C3C1B original historical SQL14 ticket + RESTORE fence — B7 PASS original XML84
Fecha 2026-12-01. Rama work/s3-night-20261102.
Unidad S4_W05_A3A1C4J2S1B1D2B0B3C3C1B_HISTORICAL_SQL14_TICKET_FENCE_READONLY_DEV.
**B7 PASS acotado Linux/JDK21 DEV inerte; NO B3C3C1 global, no SQLite físico, no SQL16 ACTIVE.**

## B7 — auditoría independiente del commit y XML original
- B1–B5 diferencial: docs/v5/FARO_S4_W05_A3_B3C3C1B_ORIGINAL_SQL14_TICKET_FENCE_B1_B5_20261201.md, blob e6640ba3fdfa97c1604e638f23e7b7f483b502b8. Guardia preauditoría 46689042429 SUCCESS commit 7183f8d737281d0427f717718a85944fc63f7ea2.
- Permiso READY exact4 padre 4a4bba1988a68feffae15f563a06f082d6ebecaf, guardia 46689362416 SUCCESS. B6 commit a23b40f3c2d32d694adb063fc1ef6cf5487abe7b con FARO-UNIT exacto y **exactamente cuatro rutas**: reader Maintenance, owner Maintenance, tests owner y workflow SQL14. Sin otras rutas ni cambios en C4J1/generation/main.
- Guardia de código seven-block-evidence 46689881728: completed SUCCESS SHA exacto a23b40f3c2d32d694adb063fc1ef6cf5487abe7b.
- CI JDK21 Linux workflow **46689882337**: completed SUCCESS SHA exacto a23b40f3c2d32d694adb063fc1ef6cf5487abe7b. Job 142794030417 SUCCESS, preflight exact4 PASS, Gradle BUILD SUCCESSFUL y paso de verificación XML SUCCESS.
- Artefacto ORIGINAL descargado 15509854775 `faro-b3c3c1b-sql14-ticket-fence-xml84`; SHA256 ZIP 5c445261e391a858f08bcb688a70ccd30d9d85cacca7769a1dced052d9e579db, coincidente con digest declarado por GitHub Actions. Contiene exactamente UN XML: TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml, SHA256 XML 8343c3e608cf5694a1c9122439629352a61ea7cbfc1a69459fd0ec61c578799e.
- Parseo independiente ElementTree XML original: **tests=84, failures=0, errors=0, skipped=0; 84 nombres únicos**. Distribución b3b2 16, b3c0 12, b3c1 12, b3c3a 9, b3c3b 8, b3c3c0 8, b3c3c1a 7, **b3c3c1b 12 nuevos**; no 84 pruebas nuevas.

## Cobertura observada y límites
El owner Maintenance observa sin CREATE ni exposición de lease la cadena original SQL14→SQL15→J1, liga hash completo del ticket SQL14 con priorTicketHash de SQL15 y el priorOperation, exige journal original RESTORE COMPLETED accepted y fence RESTORE. Los doce tests incluyen positivo sin mutación del árbol, checksum, hash distinto con payload coherente, operación y target ajenos, journal faltante/no aceptado/en fase incorrecta, fence ausente/MIGRATION y hardlink. SQLite de la campaña sigue siendo fixture sintético: **sin prueba física de source SQL15+target SQL16/WAL, sin atomicidad contra escritores no cooperativos ni prueba Android**.

## Disposición y continuación
**B7 PASS scoped. Consumir READY a BLOCKED en este mismo checkpoint, documentar SHA y XML, liberar writer CAS tras publicar.** No reejecutar B3C3C1A ni B3C3C1B. Siguiente B3C3C1C SQLite/WAL B5 NO-GO hasta resolver verificación física no mutante y sidecars; no READY/B6; D2B1/C4J1, PRE/POST, SQL16 ACTIVE, V2 productiva, Apply/pagos/stock real, Auto/Noche siguen NO-GO/OFF.
