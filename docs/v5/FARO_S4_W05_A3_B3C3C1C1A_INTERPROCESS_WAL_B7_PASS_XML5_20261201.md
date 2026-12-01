# FARO V5 — B3C3C1C1A interprocess WAL adversarial TEST ONLY — B7 PASS original XML5
Fecha 2026-12-01. Rama work/s3-night-20261102.
Unidad S4_W05_A3_B3C3C1C1A_INTERPROCESS_WAL_TEST_ONLY.
**B7 PASS acotado a pruebas TEST ONLY; owner Maintenance y SQL16 ACTIVE continúan B5 NO-GO.**

## B7 — procedencia independiente
- Preauditoría diferencial B1–B5 `docs/v5/FARO_S4_W05_A3_B3C3C1C1A_INTERPROCESS_WAL_DELTA_B1_B5_20261201.md`, blob 8fb27e04a317bb8953791dc28e7c701e23a8a9ed, guard 46696142014 SUCCESS SHA 6cab749794fd76000eb5c1af9052e4624637def1.
- Permiso READY exact2 HEAD padre 4cce070e999d7d41aac371bd01c49b59c0efa9d6, guard 46696404527 SUCCESS. B6 code SHA 2d362aa80f5e0e1284ea3b542b379d91f354e331, diff padre exact2, scripts/v5/test_b3c3c1c1a_interprocess_wal_race.py + workflow .github/workflows/faro-v5-s4-w05-a3-b3c3c1c1a-interprocess-wal-test.yml; mensaje FARO-UNIT exacto. SIN cambios productivos.
- Guardia de código 46696748399 completed SUCCESS sobre SHA exacto 2d362aa80f5e0e1284ea3b542b379d91f354e331.
- CI 46696748558 completed SUCCESS sobre SHA exacto, job 142818748505 SUCCESS, preflight exact2 PASS y prueba cinco casos en Linux/Python sqlite3 sin Gradle/Android. No repite C1C0 XML8.
- Artefacto ORIGINAL ID 15511369660, nombre `faro-b3c3c1c1a-interprocess-original-xml5`, ZIP SHA256 2caea910a5a5396fcbc0b83b3bc639c1d81a4e84e97461d8f98e3bb4981af591, igual al digest de Actions; ZIP contiene un solo TEST-InterprocessWalAdversarialTest.xml SHA256 86d709c9cd380ab662fbdff8d4fa736c2290a9de72776dbb259589036b947fc7.
- Parseo independiente original XML: tests=5 failures=0 errors=0 skipped=0, cinco nombres únicos: externo cambia WAL, cambia versión, symlink WAL, inode ABA idénticos bytes y journal inesperado. Los dos últimos son tests de BRECHAS CONFIRMADAS; su PASS no implica que el lector sea seguro.

## Resultado físico y NO-GO
Subprocess externo puede modificar o hacer desaparecer sidecars WAL durante la ventana manifest/copia: este prototipo de prueba falla cerrado ante change/missing. Pero un reemplazo de inode con bytes idénticos atraviesa manifest de bytes y un rollback -journal nuevo tampoco entra en su inventario. El parent C1C0 sigue B7 PASS a su alcance; NO repetir ni modificar sus tests bajo C1C1A. Estas brechas hacen que la prueba global C1C1 no sea suficiente para abrir Maintenance owner ni SQL16 ACTIVE. Para resolver la integración: considerar fileKey/descriptor anchored SDS más journal denylist, identidad de source+target y race interprocess sin inferir CAS de hashes.
**Permiso C1C1A consumido BLOCKED, writer RELEASED, checkpoint durable. Próximo trabajo B3C3C1C1B SOLO investigación B1–B5 diferencial de identity/rollback-journal/SDS y snapshots WAL; SIN READY para código productivo.**
Mantener D2B1/C4J1, PRE/POST, SQL16 ACTIVE NO-GO; V2 productiva, pagos, stock real, Auto/Noche OFF, main/V4.4 intactos.
