# FARO V5 — B3C3C1C0 physical SQLite WAL sandbox TEST ONLY — B7 PASS original XML8
2026-12-01. Rama work/s3-night-20261102.
Unidad: S4_W05_A3_B3C3C1C0_WAL_SANDBOX_TEST_ONLY.
**B7 PASS acotado TEST ONLY, NO owner/C1C1, NO SQL16 ACTIVE, NO V2 productiva.**

## B7 — evidencia verificable
- B1–B5 docs/v5/FARO_S4_W05_A3_B3C3C1C0_WAL_SANDBOX_B1_B5_20261201.md SHA 8da7286ba22c05be66cbac52b3db8fe1f341448f. Guardia documental 46694485171 completed SUCCESS, reviewed head d5a32e33751bf2275d4495e3888a70776d5cd5aa.
- Permiso READY exact2 en padre 596d17531f3d54076be25ad0dc69c45328f68368, guard 46694757300 SUCCESS. B6 code commit d733b4f0bf8bc9088153f53c51d73d03af4992eb con FARO-UNIT; diff comparado HEAD^..HEAD exactamente `scripts/v5/test_b3c3c1c0_wal_fixture_matrix.py` y `.github/workflows/faro-v5-s4-w05-a3-b3c3c1c0-wal-sandbox.yml`, 0 archivos productivos.
- Guardia de código 46695117918 completed SUCCESS SHA d733b4f0bf8bc9088153f53c51d73d03af4992eb.
- CI 46695118142 completed SUCCESS sobre SHA exacto, job 142812843406 SUCCESS, preflight exact2 PASS y runner ocho casos PASS. No Gradle/Android: Python sqlite3 stdlib sólo dentro de TEMP.
- Original artifact 15514400057 `faro-b3c3c1c0-wal-sandbox-original-xml8`, ZIP SHA256 verificado 61611579270a9e7155faebdbb647d0b7f3bd882faa911a01a6732505cc9a435d, coincide con Actions digest; un solo XML TEST-SqliteWalSandboxTest.xml SHA256 e7519710f1245a17f2c8949b4cc4a15b555c047a06838d0efa3434a9b1bb2f93.
- Parseo independiente ElementTree del XML original: tests=8 failures=0 errors=0 skipped=0, 8 nombres únicos; 10 DB SQLite WAL con fuente user_version 15 y destino 16 más cuatro esquemas auxiliares cada uno. Dos pruebas positivas de lectura/copia y demás negativas/fence de prueba. No se trata de 8 pruebas de producción.

## Resultados y límites
- El experimento copia DB+WAL+SHM bajo escritores que permanecen abiertos pero NO escriben concurrentemente. Lee sólo la COPIA con mode=ro; verifica columnas y filas WAL-only, user_version, quick_check, foreign_key_check; compara manifest de SHA de archivos fuente antes/después. Rechaza apertura directa del origen, WAL faltante, alias symlink/hardlink, versión incompatible, carrera inyectada y copia alterada.
- Lectura mode=ro de una copia puede modificar los sidecars de ESA COPIA, nunca se permite abrir directamente origen con este test. immutable=1 no certifica material WAL no checkpointed. La prueba de race es determinística, NO demostración de atomicidad contra escritores hostiles. Nombres de ficheros prototipo coinciden con GenerationStoreFiles.WORKSPACE_V2, pero todavía NO vinculan J1/SQL14/SQL15 bajo el owner.
- Sin C4J1, generation writer, FileLock exportado, SQLite producción, Android, WAL PRE/POST, Apply ni activación.
**Consumir permiso a BLOCKED, writer RELEASED; iniciar siguiente experimento interprocesal TEST ONLY B3C3C1C1A después de nueva preauditoría/guard/permiso. B3C3C1C1 owner runtime NO-GO.**
