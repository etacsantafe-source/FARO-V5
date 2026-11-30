# FARO V5 — W05-A3 S1B1D2B0B3B0: B7 PASS acotado del lector de registros existentes

Fecha: 2026-11-30. Repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`.
Unidad `S4_W05_A3A1C4J2S1B1D2B0B3B0_EXISTING_RECORD_SNAPSHOT_DEV`.
**B7 PASS SCOPED: Linux/JDK21 DEV, lector test-only de envelopes existentes; NO PRE/POST, C4J1, SQL16 ACTIVE, Android, CAS, Apply, pagos ni stock.**

## B7 — pruebas originales verificadas y disposición independiente

- Auditoría diferencial B1–B5 B3B/B3B0: `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B3B_TYPED_ALL_RECORDS_READER_B1_B5_20261130.md`, blob `1f6636b2740043cb4fd3c1e141865a3596395191`, guard documental `46455373689` SUCCESS, permiso READY exact3 emitido en checkpoint `d5c3b3e503df3789b0a720bf4c41e6660a81ad24` y guard `46455619770` SUCCESS.
- Código B6 exacto SHA `6beb4387f462d461e79db19bc28c9cfcbfeda962`; mensaje contiene `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B0_EXISTING_RECORD_SNAPSHOT_DEV`. `fetch_commit` confirmó **solo tres rutas** permitidas: `FileSql16DevExistingRecordSnapshotReader.kt`, `Sql16DevExistingRecordSnapshotT2Test.kt` y workflow B3B0. Sin modificación de C4J1, ledger, pointer, journal, otros tests, `main` ni V4.4.
- Guardia de protocolo `46456014253` **SUCCESS** sobre ese SHA, con preflight de permiso y evidencia B1–B5 de la unidad.
- CI B3B0 run `46456014584` **SUCCESS**; job `141979084887` SUCCESS; Gradle `:maintenance:test` **BUILD SUCCESSFUL**, test exacto `Sql16DevExistingRecordSnapshotT2Test`.
- Verificación del **XML JUnit ORIGINAL** en el workflow PASS: nombres exactos de **14 pruebas nuevas**, contadores (`tests=14`, `failures=0`, `errors=0`, `skipped=0`), archivo `TEST-*Sql16DevExistingRecordSnapshotT2Test.xml`, log con marcador `B3B0_EXISTING_RECORD_SNAPSHOT_ORIGINAL_XML_14_NEW_PASS`.
- Artefacto XML original publicado: ID `15395637429`, nombre `faro-b3b0-record-snapshot-original-xml`, ZIP GitHub digest `sha256:2e703f57d4b38f905a63cf943bd114bae124b722951b576bfbf04bcb524a3d54`, tamaño ZIP 771 bytes, expiración 2027-02-28. El digest es de artefacto ZIP, NO del XML extraído.
- 14 escenarios cubiertos: latest secuencia y árbol inmutable, prefijo ausente, bootstrap/área ausentes sin mkdir, filename inválido, oversized, envelope digest corrupto, symlink bootstrap/record/generación, hardlink, root reemplazada, journal de múltiples secuencias y argumentos inválidos.
- Writer durante B6: correctamente liberado **RELEASED epoch 2504** antes de CI. Este B7 documental no concede permiso a otra unidad.

## Alcance realmente certificado; riesgos pendientes

**Sí probado** en CI Linux/JDK21: API DEV de lectura de un durable envelope existente anclada a SecureDirectoryStream y `NOFOLLOW_LINKS`, sin CREATE ni directorios nuevos desde el lector, con límites de bytes y verificación del envelope original. Las pruebas incluyen adversariales y checks de ausencia de mutación en casos específicos.

**No probado**: inmunidad absoluta ante TOCTOU/ABA adversarial concurrente; disponibilidad SDS en Android/G15; contenido tipado/full pointer/journal/descriptor/ticket/INTENT; verificación material de cinco DB/WAL; lease/owner-bound PRE/POST; raw callback malicioso, crash/restart; CAS no-replace o cambio de generación. La API devuelve `DurableRecord` y **no debe usarse como autoridad de escritura**. Un `FileLock` advisory no excluye escritores no cooperativos. B3B global permanece NO-GO.

**Disposición:** B3B0 **B7 PASS SCOPED**; consumir el permiso exact3 a `BLOCKED`, registrar `last_code_review` de SHA B6 con este B7, actualizar puntero y obtener guard documental. No repetir las 14 pruebas ni las 14 B3A previas sin cambio real de código.

**Siguiente unidad:** B3B1 — B1–B5 SOLO diferencial del decodificador tipado de full pointer, journal todas las operaciones, descriptors, ticket original e INTENT durable. Reusar el lector B3B0 y codecs existentes; definir B5 y rutas exactas, luego permiso individual, nunca heredar READY. B3B2 / B3C owner-bound PRE/POST, D2B1 C4J1, D2B2, CAS/SQL16 ACTIVE y Android siguen NO-GO.

Restricciones: `main`/V4.4 intactas, V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche y G15 físico OFF; no APIs pagas, ISO/IRAM ni cambios de visibilidad.
