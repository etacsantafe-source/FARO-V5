# FARO V5 — W05-A3 S1B1D2B0B3B1B0 · B1–B5 diferencial de marcador RAW Workspace V2

Fecha 2026-11-30. Repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`; HEAD base `502a9b2fa21ebd506b60f2497df752110abfce54`.
Contrato integral vigente `docs/v5/FARO_S4_W05_A3_S1B1D2_INTEGRAL_UNIFIED_B1_B5_EXECUTION_CONTRACT_20261130.md` (blob `a3fc635087f8b1231c2dfaab93ba817b2cc7fb0c`). B3B0 B7 PASS XML14; B3B1A B7 PASS XML14, guard final 46462658461 SUCCESS; ambos se reutilizan con regresión *impactada* sólo si cambia su reader.

## B1 — diferencial real después de B3B1A

- `FileSql16DevExistingRecordSnapshotReader.kt` blob `32b03b046d91d3d53fb0be0597d8e87acc8aef98` lee records originales con SecureDirectoryStream anclado, NOFOLLOW_LINKS, fileKey y nlink==1, límite 64K, selección greatest sequence; actualmente siempre ejecuta `MaintenanceRecordEnvelope.decode(bytes)`. Este último paso rechaza injustificadamente el marker RAW V2, pero es requisito indispensable para pointer/journal/descriptor/INTENT/replay. No cambiar conducta del método `readLatest` anterior.
- `ExistingGenerationFormatReader.kt` blob `c335c6ab63733b69302d296f708f608974888e15` implementa `GenerationFormatMarkerCodec`: bytes RAW `FARO-GENERATION-FORMAT-V2\\n` + SHA256 de `StorageGenerationDescriptorCodec.encode(descriptor)`, sin envelope. `GenerationFormatMarkerCodec.matches(raw,descriptor)` es fuente única del formato. `ExistingGenerationFormatReader.requireAndRead` utiliza `DurableRecordDirectory` mutante; no invocar.
- `FileStorageGenerationLayout.kt` blob `a1ebd4ce3c4a0f54284dacae1af0490ba7c73efa` publica `generation-format` secuencia **1** antes del descriptor; el descriptor `descriptor` seq **1** immutable debe existir y tener ID/fingerprint/createdAt coherentes.
- `FileSql16DevTypedCoreRecordsReader.kt` blob `58b2105153788e2a89f3f32f0ca84404865c86cf` ya prueba lectura tipada de descriptor full, journal por operación y pointer FULL; API sin authority, sin escribir ni abrir el ledger. B3B1A 14/14 XML original `46461936403` y guard de cierre `46462658461` SUCCESS. No repetir otras unidades; aquí se impactará indirec­tamente al modificar el reader común.
- `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`: ticket J1 binario con sha de payload y SHA del ticket completo, INTENT envelope privado, journal multioperación; constructor crea directorios vía pointer/layout/records y usa FileLock. NO traerlo a este reader. B3B1B1 abordará codec ticket/INTENT; B3B1B2 barrido de TODAS las operaciones.
- Permiso actual BLOCKED, writer RELEASED 2509 observado. No se habilitó SQL16 ACTIVE, PRE/POST, C4J1, CAS, Apply, Android ni producción.

## B2 — reutilización sin duplicación

V4.4 es referencia UX, no tiene RAW version marker en el layout V5. Reutilizar exclusivamente `GenerationFormatMarkerCodec.matches`, `StorageGenerationDescriptorCodec.decode` y el anclaje único de B3B0. No crear otro lector SDS duplicado, no crear another marker v2 parser, no cambiar el formato durable ni usar constructor mutante. Regresiones **impactadas**: B3B0 XML14 y B3B1A XML14 si se modifica fuente común; no repetir C4J1 ni otros B7 históricos.

## B3 — alternativas y decisión

- ADAPTAR `FileSql16DevExistingRecordSnapshotReader` con ruta **privada** común `readLatestInternal(...,requireEnvelope)`; `readLatest` permanece `requireEnvelope=true`, nuevo `readWorkspaceV2MarkerDevOnly(descriptor)` fuerza `requireEnvelope=false` **solamente** para prefijo literal `generation-format` y área `GENERATION`; paso inmediato `sequence==1`, lectura del descriptor tipado existente `descriptor` en esa misma generación, igualdad con `descriptor` suministrado, y `GenerationFormatMarkerCodec.matches` fail-closed. Retorna un testigo tipado **inactivo** de existencia de marker V2, nunca un permiso.
- DESCARTAR API general `readRaw` de prefijo arbitrario, modo `raw=true` visible, `ExistingGenerationFormatReader.requireAndRead` mutante, conversiones manuales de hashes, inferir legacy V1 por marker ausente, true/false de admisión de activa, cambios al ledger o C4J1.
- Si el provider no permite `SecureDirectoryStream` o cambia fileKey/nlink, no usar fallback Path; STOP. Root, marker y descriptor se verifican por descriptor existente; a pesar de ello no se acredita ausencia absoluta de race ABA concurrente.

## B4 — unidad exacta y pruebas

`S4_W05_A3A1C4J2S1B1D2B0B3B1B0_RAW_WORKSPACE_V2_FORMAT_DEV` (GO condicional).
API interna `FileSql16DevExistingRecordSnapshotReader.readWorkspaceV2MarkerDevOnly(descriptor: StorageGenerationDescriptor): ObservedDevWorkspaceV2FormatMarker?`. Si no hay marker, `null` significa únicamente "NO probado marker V2"; no concede legacy V1 ni apertura. Si hay bytes equivocados, marker distinto de seq1, descriptor ausente/falso, SHA no coincide, symlink/hardlink o root alterado: excepción, no side effects. Aceptar solo marker original RAW de formato V2. Testigo sin authority/owner/lease.
Tres rutas permitibles tras guard:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt` (código certificado B3B0 modificado, obliga regresión)
2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevRawWorkspaceFormatMarkerT2Test.kt`
3. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b1b0-raw-workspace-marker.yml`
CI Linux/JDK21 con XML original **12 nuevos + 14 B3B0 impactados + 14 B3B1A impactados = 40/40** si se implementan esos 12, todos 0 failures/errors/skips y cotejo de nombres exactos de nuevos 12; suites anteriores iguales por regresión. Artefacto XML original aun en FAIL. Casos nuevos: válido, missing, tampering SHA, seq2, marker envelope inapropiado, descriptor ausente, descriptor falsificado, descriptor seq2, marker symlink, marker hardlink, directorio generation symlink y root missing. Comprobar invariancia árbol en valid/missing; constructor nunca mkdir. Ninguna prueba física Android.

## B5 — adversariales y límites GO

**B3B1B0 B5 GO condicional únicamente** para las tres rutas anteriores tras guard B1–B5 y permiso individual READY exact3. STOP si hace falta cambiar generación original, `GenerationFormatMarkerCodec`, ledger, C4J1 o añadir una API RAW pública general. La alteración del lector común exige ambos suites de regresión originales XML14 + XML14 (no equivale a "repetir sin motivo"); 12 nuevos propios. Exigir fuente/CI/guard todos SUCCESS antes de B7 y consumir READY al cerrar. Writer CAS único cada escritura y RELEASED durante CI.

**B3B1B global NO-GO**: ticket J1 e INTENT siguen privados en ledger, falta multi-journal ALL operations y owner-bound PRE/POST, hashes/cinco DB WAL, C4J1, no-replace, ABA y Android. Próximas B3B1B1 (ticket+INTENT codec read-only unificado) y B3B1B2 (journals exhaustivos) se auditan diferencialmente, nunca heredarán READY. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche, G15 físico OFF; main/V4.4 no tocar, no APIs pagas ni ISO/IRAM.
