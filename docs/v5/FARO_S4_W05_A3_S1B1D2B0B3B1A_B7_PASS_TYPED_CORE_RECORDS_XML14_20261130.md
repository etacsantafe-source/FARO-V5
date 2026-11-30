# FARO V5 — W05-A3 S1B1D2B0B3B1A — B7 PASS scoped

2026-11-30. Rama `work/s3-night-20261102`, unidad `S4_W05_A3A1C4J2S1B1D2B0B3B1A_TYPED_CORE_RECORDS_DEV`.
**B7 PASS solamente DEV Linux/JDK21 para reader tipado CORE**. No habilita PRE/POST, SQL16 ACTIVE, C4J1, CAS, Apply, pagos, stock, Android ni V2 productiva.

## B7 — evidencias de CI y alcance

- Auditoría B1–B5: `docs/v5/FARO_S4_W05_A3_S1B1D2B0B3B1A_TYPED_CORE_RECORDS_DELTA_B1_B5_20261130.md`, blob `6d0e532c48d07cbd6128946d0224aa0a710fc29c`; guard documental `46461306133` SUCCESS. Disposición B5 GO condicional sólo tres rutas nuevas.
- Permiso READY exact3 emitido en checkpoint `98fead8f7ae631ccbb065aba84133cb4c098289b`; guard de permiso `46461597117` SUCCESS.
- Código B6 SHA `76f8652ee979e987a741ea78b4e2218f2bcf94ae`. `fetch_commit` verificó las TRES rutas exclusivas: `FileSql16DevTypedCoreRecordsReader.kt`, `Sql16DevTypedCoreRecordsT2Test.kt`, workflow `faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b1a-typed-core-records.yml`. Mensaje contiene `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B1A_TYPED_CORE_RECORDS_DEV`. No se cambiaron B3B0, ledger, C4J1, main ni V4.4.
- Guardia funcional `46461935931` completed **SUCCESS** sobre ese SHA.
- CI dirigida `46461936403` completed **SUCCESS**; job Linux/JDK21 SUCCESS; `:maintenance:test --tests Sql16DevTypedCoreRecordsT2Test`, `BUILD SUCCESSFUL`. Preflight `FARO_PROTOCOL_PREFLIGHT_PASS`; verificación de XML original `Verify exact original JUnit XML names counts` SUCCESS con `B3B1A_TYPED_CORE_RECORDS_ORIGINAL_XML_14_NEW_PASS` en el log.
- XML JUnit ORIGINAL: 14 tests, 0 failures, 0 errors, 0 skipped, 14 nombres exactos verificados por workflow. Artefacto original `faro-b3b1a-typed-core-original-xml` ID `15400030819`, digest ZIP `sha256:88fd565a4905a44327520b013ba3ef12065c16e1d892ebd9b1cfb406d96aadec`, tamaño ZIP 760 bytes. Digest ZIP no equivale a SHA de XML individual.
- Cobertura: pointer FULL seq+ID con roundtrip y corrupciones, journal operationId explícito con múltiples secuencias, ID cambiado, seq errónea/ausencia, descriptor secuencia1/ID exacto, alias symlink y root ausente; checks de invariancia en snapshots relevantes. 14 casos NUEVOS, no repetir B3B0 XML14.
- Writer liberado antes de CI: RELEASED época 2508. Al publicar este cierre consumir READY a BLOCKED y liberar writer B7 época 2509.

## Riesgos y NO-GO posteriores

El reader B3B1A sólo verifica tres tipos de records previamente existentes con codecs V5, no todo el journal; no decodifica marker `generation-format` raw, ticket binario J1 ni INTENT; tampoco acredita integridad cruzada de operación, fase, origen FULL o target, ni owner-bound PRE/POST. FileLock advisory, TOCTOU/ABA concurrente, SQLite WAL cinco DB, Android/G15 y CAS no-replace permanecen NO-GO.

**Siguiente B3B1B:** B1–B5 diferencial de marker raw, ticket/INTENT y TODAS las operaciones journal, conservando codecs sin duplicación ni constructor mutante. No emitir READY ni ejecutar B6 sin auditar rutas exactas. B3B2/B3C owner-bound y D2B1 C4J1 posteriores.

Mantener V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche y G15 físico OFF. Sin cambios a main/V4.4, APIs pagas ni ISO/IRAM.
