# FARO V5 — W05-A3 S1B1D2B0B3B: diferencial B1–B5 del lector tipado de records PRE/POST

Fecha: 2026-11-30. Repo: `etacsantafe-source/FARO-V5`; rama `work/s3-night-20261102`. HEAD examinado: `4f94c2a181e98efd8555af036babf11839cb9bd7`.
Autoridad de diseño anterior, SIN REHACER: `FARO_S4_W05_A3_S1B1D2_INTEGRAL_UNIFIED_B1_B5_EXECUTION_CONTRACT_20261130.md` y `FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B3_UNIFIED_DELTA_B1_B5_20261130.md`.
B3A **B7 PASS acotado** 14/14 XML original CI 46449647012, corrección de routing guard 46450855740 SUCCESS y guard cierre 46451213315 SUCCESS; checkpoint 4f94c2a. No repetir esas suites. Esta auditoría es solo diferencial y NO es permiso READY.

## B1 — evidencia específica del código en HEAD

- `FileSql16DevRootLeaseOwner.kt` blob `68260a80e513ccc7de0430214df8e4b3dd030783`: `acquireExistingReadTreeDevOnly` exige raíz, `generations`, `bootstrap/active`, `bootstrap/journal`, `bootstrap/sql16-wal-intents`, `bootstrap/replay-fences`, ticket y lock preexistentes; usa `SecureDirectoryStream` en el preflight. **No lee bytes tipados ni prueba operationId/fase**. El owner posee FileLock DEV cooperativo, no expone lease ni canal, `closedDevHost` sigue siendo proporcionado por caller.
- `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37`: constructor `DurableRecordDirectory` llama `Files.createDirectories`, por lo que NO se puede invocar para lectura estrictamente sin CREATE. `readLatest` enumera secuencias de ancho 20, escoge máximo y abre por `Path`; se preservan nombres, 1..64KiB y semántica versionada, pero se requiere ruta anclada a descriptor. `publish` es mutante; prohibido para esta unidad.
- `MaintenancePersistenceCodecs.kt` blob `8b3ca27732132ef24889c9720c72dc201ca17a62`: `MaintenanceRecordEnvelope.decode` valida magic FARO, v1, length, SHA-256 y sin bytes sobrantes; decodificadores ya tipados `ActiveGenerationPointerCodec`, `BootstrapJournalCodec`, `StorageGenerationDescriptorCodec`, todos con validación de payload trailing.
- `FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b`: records `bootstrap/active/active-<20digit>.bin`, full pointer sequence + generationId; el constructor actual crea directorio y `compareAndSet` publica ID-only. Nunca construirlo para B3B.
- `FileBootstrapJournal.kt` blob `c61a2f7d5e952006c52ff0649b981e8df7fc3bc4`: registros `journal-<sha256(operationId)>-<20digit>.bin` bajo `bootstrap/journal`, varias secuencias, `pending()` inspecciona todos los operationId. B3B no puede asumir un único journal ni reemplazar la política de fases.
- `FileStorageGenerationLayout.kt` blob `a1ebd4ce3c4a0f54284dacae1af0490ba7c73efa`: constructor crea `generations`; `requireStaged` construye `DurableRecordDirectory`. Para leer descriptor hay que abrir exactamente la ruta ya existente y exigir secuencia 1, ID solicitado y formato `GenerationFormatMarkerCodec` existente; no stage/resume/delete.
- `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`: constructor de ledger crea pointer/layout/journal/intent; `requireBacking` usa `FileGenerationReplayFence` legacy mutante; `Ticket`, `Intent`, `readTicket`, `encode/decode` son privados. Se requiere extraer un decodificador de **lectura pura** con formato original antes de B3B PRE/POST, sin duplicar interpretaciones. Prefijo INTENT `intent-<sha256(operationId)>`, secuencia durable 1. Ticket binario: magic UTF `FARO_SQL16_EVIDENCE2_PREPARED_V1`, campos tipados y checksum SHA256 final, 65..4096 bytes.
- `FileGenerationReplayFenceDevExistingTreeReader.kt` blob `65fc24b4715d8b2b5d98ae889d392657cfab8ec7`: B2B2 ya lee fence real sin CREATE sobre SDS Linux/JDK21; no duplicar su ruta ni atribuirle autorización PRE/POST.
- Ninguna de estas lecturas está ligada actualmente al owner de B3A de forma auténtica. La lectura aislada de bytes es evidencia, no lease de authority.

## B2 — comparación y reutilización

V4.4 se reutiliza como UX de Cocina y NO proporciona raíz, FileLock, SDS o CAS seguros. Se reutilizan los codecs V5 tipados arriba y el reader replay ya certificado, sin rehacer D2A/D2B0A/B1/B2A/B2B1/B2B2/B3A, S1A, S1B0, C4J1 ni los workflows. Nunca se crea un segundo owner, ledger, canal prestado o wrapper `readOnly` que construya directorios. Mantener el layout durable y sus prefijos, secuencias y compatibilidad de records.

## B3 — investigación/diseño diferencial, sin reabrir matriz integral

- **ADAPTAR** `SecureDirectoryStream` JDK21 `NOFOLLOW_LINKS` (contrato maestro y caracterización Linux previa), apertura relativa y metadata de descriptor antes/después; si provider no soporta SDS, **fail-closed**. No extrapolar al Moto G15/Android.
- **USAR** `MaintenanceRecordEnvelope` y codecs existentes para bytes tipados; `FileLock` del único owner permanece requisito cooperativo FUTURO, no se exporta un FileChannel ni se recibe `FileLock` del caller.
- **DESCARTAR**: `DurableRecordDirectory` para read-only; seleccionar por `Path` tras preflight SDS; `Files.exists` o `toRealPath` como único anti-race; devolver `canActivate`, `canApply` o token PRE/POST desde un lector no ligado al owner; decodificar ticket/INTENT dos veces con formatos divergentes.
- **Separación elegida**: B3B0 seam test-only de record bytes existentes; B3B1 decode tipado full pointer/journal/descriptor + ticket/INTENT versionados; B3B2 binding efímero de operación/árbol/owner, con B3C responsable de pre/post admission. No mezclar con C4J1 ni SQL16 ACTIVE.

## B4 — plan de B6 escalonado, rutas exactas a certificar luego

**B3B0 lector de records, sin autoridad (único GO condicional)**:
- API prevista `internal FileSql16DevExistingRecordSnapshotReader(root).readLatest(directory: enum de subdirectorio permitido, prefix: str): DurableRecord?`, DEV Linux/JDK21 solamente. Idealmente el lector usa enum de rutas canónicas, NO rutas arbitrarias ni `..`; abre SDS desde la raíz y atraviesa cada hijo `NOFOLLOW_LINKS`; verifica identidad root + padre + fichero por descriptor, regular bounded file, nlink=1, nombre/seq canónico, longitud exacta; lee con `newByteChannel(READ, NOFOLLOW_LINKS)`, sin `CREATE`, mkdir, FileLock nuevo ni callbacks. Devuelve `DurableRecord` efímero y nada con autoridad.
- Rutas propuestas exactas para permiso **posterior a guard, NO READY ahora**:
  1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt`
  2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevExistingRecordSnapshotT2Test.kt`
  3. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3b0-existing-record-snapshot.yml`
- Aceptación mínima: latest con secuencia 1 y 2 de un mismo prefijo; absent sin creación; malformed filename/seq; registros oversized/truncados; symlink en bootstrap/parent/registro; hardlink; root move/replace; parent replace o root-swap durante observación; provider SDS ausente; doble lectura sin cambios de bytes ni entradas. Tests deben registrar XML original y hashes; no declarar número de casos hasta crearlos. Leer sólo el contenido del record no certifica su semántica ni PRE/POST.
- **B3B1 posterior y distinto permiso**: typed `ActiveGenerationPointerCodec` con sequence FULL, journal **todos** los operationIds/versiones relevantes, descriptor y format de origen+target, ticket original e INTENT de sequence 1. Extraer `Ticket/Intent` codec read-only desde ledger preservando formato original, y compararlo contra los bytes reales; tests mismatches, trailing, hash y cross-operation.
- **B3B2 posterior y distinto permiso**: vincular esos datos al mismo owner, root identity, operationId, origin FULL, target y fase sin exportar lease; lectura revalida identidad y expiración. Esta etapa tampoco habilita PRE/POST activo; B3C decide scopes; D2B1 migra C4J1 después.

## B5 — auditoría adversarial y disposición

**B3B global: NO-GO B6 de todos los records en un único cambio, NO-GO PRE/POST, D2B1, SQL16 ACTIVE, CAS, Apply, rollback, pagos o producción.** Falta extraer ticket/INTENT privado, asegurar scan completo de journal, unir owner+root+operation/fase, y certificar anti-ABA real y Android. B3A preflight por sí solo no constituye autenticidad; `FileLock` advisory no es protección contra terceros no cooperativos.

**B3B0 aislado: GO CONDICIONAL SOLO para la API y tres rutas test-only propuestas**, si el preflight/guardia específico confirma que el lector es incapaz de crear, escribir, bloquear, exportar autoridad o usar Path fallback; que un registro malicioso o missing no muta FS; que la raíz/ancestros se verifican sin prometer inmunidad total a ABA; que la prueba distingue Linux/JDK21 de Android. No autorizar B6/B7 hasta guard documental SUCCESS + nuevo permiso READY exact3 derivado de esta evidencia con blob SHA, parent y preflight todos los paths.

**Ahora: únicamente documentación diferencial B1–B5. B6/B7 B3B0 NOT_RUN.** No emitir READY automático dentro de este checkpoint. Tras guardía documental, revalidar HEAD y writer y tramitar ese permiso limitado, nunca heredar el BLOCKED de B3A.

Invariantes vigentes: `main`, V4.4 sin cambios; V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche y G15 físico OFF. Sin APIs pagas ni ISO/IRAM.
