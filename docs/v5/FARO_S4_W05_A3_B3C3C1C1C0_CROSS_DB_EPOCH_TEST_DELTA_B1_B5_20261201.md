# FARO V5 — B3C3C1C1C0 coherencia de época física entre 10 SQLite WAL — B1–B5 diferencial TEST ONLY
Fecha: 2026-12-01. Base `85e86a454fe52a4bf98b3fda909dfa9e9ebed7b1`. Unidad `S4_W05_A3_B3C3C1C1C0_CROSS_DB_EPOCH_TEST_ONLY`.
**B5: GO CONDICIONAL SOLAMENTE para dos rutas nuevas test/workflow aisladas, previo guard documental y READY exact2. NO-GO para Maintenance runtime, PRE/POST, SQL16 ACTIVE, Apply y producción.**

## B1 — evidencia y hueco concreto
La unidad B3C3C1C1B fue cerrada B7 PASS solo TEST_ONLY, código `e1aa51a89ec959ca125ec327548e9807ac54ad70`, CI `46719636452` 8/8 XML original, guard `46719636239` SUCCESS, artefacto `15525042789`. C1C0 creó diez DB físicas SQL15/SQL16, WAL real sin checkpoint y fixture `scripts/v5/test_b3c3c1c0_wal_fixture_matrix.py`. C1C1A detectó dos huecos (inode ABA y rollback journal) y C1C1B los prueba y rechaza en el laboratorio. Ninguna de estas pruebas observa un epoch compartido ni una captura transaccional de cinco+cinco DB contra otro proceso. `SingleProcessMaterialWriteGate` y el `FileLock` de `FileSql16DevRootLeaseOwner` no inmovilizan un escritor no cooperativo; D2B1 y C4J1 siguen NO-GO. La preauditoría C1C1C del mismo día, blob `ed56186c6049de675a41d3727998343ad7c836a1`, establece NO-GO runtime.

## B2 — comparación V4.4 y reutilización
V4.4 no aporta test de coherencia de diez SQLite WAL entre procesos. Reusar SOLO el fixture C1C0 (10 DB, user_version SQL15/SQL16, WAL-only rows) como dependencia, sin modificarlo, y el lector/copiador experimental C1C1B solo para caracterización donde sea apropiado, sin editar pruebas B7 existentes. Mantener material completamente bajo TemporaryDirectory y snapshot offline fuera de source. NO importar `FaroV5GenerationStoreGraph` ni `FileSql16WalPhysicalVerificationReceiptDev` a Maintenance ni abrir SQLites de producción.

## B3 — alternativas / decisión
SQLite WAL (https://www.sqlite.org/wal.html) admite lectores/escritores concurrentes y checkpoints. Snapshot isolation (https://www.sqlite.org/isolation.html) cubre cada conexión; no equivale a atomicidad de diez DB. SQLite ATTACH (https://www.sqlite.org/lang_attach.html) aclara que transacciones multi-DB no garantizan atomicidad de conjunto bajo WAL. A) comparar hashes por DB e inferir epoch global: DESCARTAR. B) modo SQLite readonly directamente en source: DESCARTAR por sidecar/race. C) escribir marcador lógico de epoch en WAL de cada DB del laboratorio, copiar offline y exigir igualdad en conjunto: USAR SOLO para falsar capturas desgarradas, nunca como credencial real. D) autoridad de quiescence común demostrable para los 10 writers: REFERENCIA futura fuera de este permiso. Hipótesis: dos backups/copias individualmente sanos pueden ser semánticamente incompatibles tras actualización externa parcial; validar fallo cerrado en casos dirigidos.

## B4 — scope y pruebas exactas
Rutas NUEVAS exclusivamente TEST_ONLY:
1. `scripts/v5/test_b3c3c1c1c0_cross_db_epoch_guard.py`
2. `.github/workflows/faro-v5-s4-w05-a3-b3c3c1c1c0-cross-db-epoch-test.yml`

Seis casos sin repetir la matriz anterior:
1. `test_epoch_consistent_ten_wal_database_offline_snapshot_accepts_in_lab`: 10 DB con epoch lógico común y WAL-only verificable después de copia fuera de raíz.
2. `test_target_epoch_mismatch_rejected_despite_individual_sqlite_integrity`: una DB target válida pero desfasada se rechaza aunque pase quick_check y FK.
3. `test_source_epoch_mismatch_rejected_despite_individual_sqlite_integrity`: equivalente source.
4. `test_noncooperating_external_writer_injects_cross_db_torn_epoch_rejected`: subprocess cambia una DB al capturar una serie; el observador no permite aceptar un conjunto desgarrado.
5. `test_revoked_quiescence_witness_rejected_before_offline_read`: token experimental revocado invalida evaluación; el token NO otorga autoridad real.
6. `test_source_tree_unchanged_and_no_direct_live_sqlite_open`: la lectura integral ocurre sobre copia aislada y el source no cambia por observador.
XML original 6 tests, failures=errors=skipped=0, seis nombres únicos. Job Python3/Linux, permiso READY exact2 del parent, preflight y artefacto XML; commit funcional con FARO-UNIT exacto. Quiescence declarada en un test puede ser mentira: el guard debe basarse en epoch de DATOS, no solo en boolean de caller.

## B5 — auditoría adversarial y límite GO
**GO CONDICIONAL test-only** para falsar coherencia multi-DB, no para demostrar atomicidad productiva. Preparar fixture desde cero en TemporaryDirectory, no leer/crear sidecars en árbol real. Rechazo explícito ante epoches distintos dentro de una sola generación o cruzados, fuente/target mal identificados, WAL no presente, fallo SQLite en copia, token revocado o writer ajeno. Los dos arrays de cinco se validan con user_version respectivamente 15/16, sin imponer igualdad de esquema. Nada de asesorar un mecanismo de "epoch" que un escritor hostil pueda falsificar como solución productiva. Si CI verde => B7 *solo* carácter experimental; owner, snapshot real, PRE/POST, SQL16 ACTIVE y D2B1/C4J1 aún NO-GO. Cualquier ruta extra, error o inconsistencia => B7 RED_FIX; sin READY masivo. V2 productiva, pagos, stock real, Auto/Noche OFF; main y V4.4 intactos.
