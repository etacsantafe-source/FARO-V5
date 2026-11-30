# FARO V5 — W05-A3 / S1B1D2B0B3: delta B1–B5 unificado, owner Maintenance y PRE/POST

Fecha: 2026-11-30. Rama: `work/s3-night-20261102`. HEAD auditado: `d0a6957e847994c667a2e4c345a2bcf19cf160d5`.
Contrato maestro conservado: `docs/v5/FARO_S4_W05_A3_S1B1D2_INTEGRAL_UNIFIED_B1_B5_EXECUTION_CONTRACT_20261130.md` (blob `a3fc635087f8b1231c2dfaab93ba817b2cc7fb0c`).
Estado inicial: D2B0B2B2 **B7 PASS Linux/JDK21 11/11**, CI 46446858432, guard final 46447633336 SUCCESS, permiso BLOCKED, writer RELEASED época 2494. No repetir suite.
**B5 D2B0B3 global: NO-GO para integrar PRE/POST, C4J1, SQL16 ACTIVE, CAS, Apply y producción. B5 B3A: GO CONDICIONAL para un nuevo entrypoint DEV de adquisición de Maintenance sobre árbol completo PREEXISTENTE, sin CREATE, con tres rutas exactas y XML test-only original.** No autoriza B6 antes de guard documental SUCCESS y permiso READY independiente.

## B1 — recorrido real y diferencia nueva, sin repetir lo certificado

- `FileSql16WalIntentLedger.kt` blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`: constructor inicializa `FileActiveGenerationPointer(root)`, `FileStorageGenerationLayout(root)`, `FileBootstrapJournal(root)`, `DurableRecordDirectory(root/bootstrap/sql16-wal-intents)`; sus directores transitivos pueden crear entradas mediante `createDirectories`. `acquire` abre `finance9-dev-root.lock` con `CREATE|WRITE`. `requireBacking` vuelve a instanciar `FileGenerationReplayFence` mutante y lee ticket, journal, origen FULL, stage, dos hashes, INTENT y predecessor. `observeCanonicalWithBorrowedRootLeaseDevOnly` recibe raw FileChannel/FileLock de C4J1 y callback externo; la colisión JVM no autentica capacidad contra un collage adversarial.
- `FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b`: `DurableRecordDirectory(bootstrap/active)`, `read` y `compareAndSet`; el lector no es una prueba independiente de CAS.
- `FileBootstrapJournal.kt` blob `c61a2f7d5e952006c52ff0649b981e8df7fc3bc4`: `DurableRecordDirectory(bootstrap/journal)`, se requieren todos los records, incluidas fases múltiples.
- `FileStorageGenerationLayout.kt` blob `a1ebd4ce3c4a0f54284dacae1af0490ba7c73efa`: init `createDirectories(generations)`; `requireStaged` usa `DurableRecordDirectory` para cada generación; un árbol root existente no garantiza que el target esté completo.
- `FileGenerationReplayFenceDevExistingTreeReader.kt` blob `65fc24b4715d8b2b5d98ae889d392657cfab8ec7`: nuevo lector REAL de replay, **11/11 B7 Linux/JDK21**; no invocado por ledger/C4J1 y no concede autoridad.
- `FileSql16DevRootLeaseOwner.kt` blob `060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4`: owner dormido DEV con gate, un canal y FileLock, asserts antes/después; `acquire` actualmente `CREATE|WRITE`, por tanto aún puede crear lock. `closedDevHost` caller-supplied cooperativo, no identidad verificable por sí mismo.
- `FaroV5Household16Evidence2DevJournaledCutover.kt` C4J1: su constructor inicializa pointer/layout/journal y conserva canal/lease crudos, pre y post read usan `FileGenerationReplayFence` mutante y callbacks; se mantiene VALIDATED-only, owner separado y NO-GO de migración.
- No repetir D2A XML5, D2B0A XML3, D2B0B1 XML3, D2B0B2A XML3, D2B0B2B1 XML4, D2B0B2B2 XML11, S1A XML56, S1B0 XML23 ni C4J1 XML8. La suite D2A original XML5 sólo sería reejecutada como regresión **impactada** por cambios reales en su clase owner.

**Ruta PRE/POST y clase dueña esperada:** PRE operación RESTORE + original J1 ticket + INTENT durable 1 + journal VALIDATED (sin material accepted) + FULL origin SQL15 + target SQL16 staged + predecessor SQL15 COMPLETED + replay fence NO instalado + cinco stores; POST requiere journal postpointer/switch y FULL selected SQL16. No hacer de una observación un permiso de switch. `SingleProcessMaterialWriteGate` es reentrante en mismo hilo, pero no es protección entre procesos.

## B2 — reutilización contra V4.4 / bloques certificados

V4.4 aporta UX Cocina, NO root lease, WAL, SDS ni CAS. El owner D2A sigue siendo **único dueño futuro** del root; el reader D2B0B2B2 y codecs permanecen separados del constructor mutante. No crear un segundo owner ni ledger, ni duplicar journal, INTENT o switch. La nueva prevalidación se añade al mismo owner sin alterar el comportamiento de su `acquire` legacy ni sus cinco pruebas salvo la regresión por código realmente tocado.

## B3 — alternativas ya exploradas y decisión de este delta

- ADAPTAR `SecureDirectoryStream` anclado a root en JDK21/Linux, `NOFOLLOW_LINKS` en cada hijo; si provider no soporta SDS, **STOP**, sin fallback Path como garantía de ausencia de carrera. Android aún no verificado.
- USAR `FileChannel.open(lock, WRITE, NOFOLLOW_LINKS)` para **nuevo** entrypoint sobre fichero preexistente. Retener `CREATE|WRITE|NOFOLLOW_LINKS` solo para el entrypoint legado `acquire`, sin cambiar semántica histórica. Ambos delegan a exactamente una implementación privada de toma de lease y se excluyen entre sí mediante mismo FileLock.
- REFERENCIA: fileKey, nlink==1 y snapshot de entradas PRE/POST detectan anomalías en instantes; no constituyen prueba de ausencia de TOCTOU/ABA concurrente ni exclusión de escritores no cooperantes.
- DESCARTAR un `readOnly=true` pasado al constructor mutante, prestar FileLock desde owner a C4J1, callbacks de autoridad de caller o conectar B3A al PRE/POST productivo.
- Decisión elegida: **D2B0B3A** primero introduce preflight REAL y adquisición sin CREATE bajo un solo owner, sin pasar operation/target/ticket como autoridad (esa lectura tipada completa será B3B/B3C). Evita el camino de la oscuridad porque cada etapa tiene frontera verificable.

## B4 — árbol y contrato EXACTO

**B3A / esta ejecución elegible (GO condicional):** `FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(storageRoot, gate, closedDevHost)`. Entrada DEV Linux/JDK21 exclusivamente. La nueva ruta debe: validar root real/canónico y symlinks, abrir SDS, exigir directorios `generations`, `bootstrap/active`, `bootstrap/journal`, `bootstrap/sql16-wal-intents`, `bootstrap/replay-fences` y ticket regular `bootstrap/sql16-evidence2-cutover.ticket`, más lock preexistente normal single-link/empty; no crear archivos ni carpetas, abrir lock `WRITE|NOFOLLOW_LINKS` sin `CREATE`, exigir un FileLock vivo, delegar a la misma verificación/poisoning D2A y cerrar con la misma semántica. El entrypoint solo retorna el dueño dormido DEV; no ofrece ningún reader PRE/POST, raw lease, callback de mutación, switch o permiso de aplicar.
- Rutas exactas para futura B6 **solo tras guard y permiso**:
  1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
  2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16ExistingOwnerReadTreeT2Test.kt`
  3. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b3a-existing-owner-tree.yml`
- API nueva conserva `acquire` existente por compatibilidad. Pruebas nuevas propuestas (9, `@TempDir`): árbol completo + lock sin nuevas entradas, lock faltante no creado, replay-fences faltante no creado, journal faltante no creado, intents faltante no creado, bootstrap symlink rechazado sin afectar alias, replay-dir symlink rechazado, ticket faltante no creado, renombrado de root tras adquisición invalida dueño. Revalidar las cinco pruebas existentes D2A como regresión porque cambia el mismo fuente. XML **original** esperado: 9 nuevas + 5 regresión impactada = 14/14, no 14 pruebas nuevas.
- Gate workflow verifica READY exact3 en parent, cada path changed pertenece al scope, preflight, compilación JDK21, original XML ambas suites y upload incluso en fallo.
- Preflight previo a un futuro constructor de ledger es **necesario pero insuficiente**: D2B0B3A no garantiza invariancia de records, veracidad del ticket, INTENT, completo root-generation, ni que otro proceso no cambie árbol después. No usarlo como bandera de READY PRE.

**B3B / siguiente y NO-GO ahora:** esquema exacto de lectura typed de pointer FULL, ticket original, journal (incluidas fases), generation descriptors, intent durable y replay usando árbol existente y codecs versionados, sin `DurableRecordDirectory` mutante, sin reusar un `FileLock` del caller. Paquetes sólo de Maintenance con lease owner, operación/target/sequence/fase y feedback tipado. Leer datos externos por snapshot SDS; no afirmar WAL o Android sin pruebas.
**B3C / NO-GO:** construir scopes PRE/POST efímeros owner-bound sobre B3B, con chequeo del ticket/source/target/INTENT/hashes y expiración, **sin callback arbitrario de mutación ni exportación de canal/lease**. Probar falsa operación, target, id/full pointer ABA, stage corrupto, owner revocado, callbacks maliciosos, crash y reread.
**D2B1 posterior:** migrar C4J1 a **ese mismo owner**, eliminar raw lease propio y antiguo PRE bridge, sin modificar estado VALIDATED ni hacer CAS. **D2B2/S1B2/S1C** revocación, escrituras ID-only, durabilidad no-replace, crash, cinco bases WAL, Android/producción todos pendientes.

## B5 — auditoría adversarial y GO acotado

**B3A GO CONDICIONAL 3 rutas** si: nuevo entrypoint no usa CREATE ni mkdir en ninguna ruta; solo fuente owner + prueba/CI, un lock sin duplicación, SDS fail-closed, rechazo de symlink, root/lock identity antes/después, clases no contaminadas, owner no emite booleans de admisión, scopes ni callbacks y regresión antigua D2A incluida. STOP si no se verifica con tests exactos o si introducción de `CREATE` bajo el nuevo entrypoint, fallback Path de autoridad, suite skip, certificado Android supuesto o cambios de C4J1/ledger/pointer.
**B3 global: NO-GO para B6 de integración PRE/POST / D2B1 / SQL16 ACTIVE** porque (1) `requireBacking` todavía construye directorios y replay legacy; (2) falta lector de TODOS los records y target subdirs, (3) owner root dormido no es el dueño real C4J1, (4) closedDevHost callback no autenticado, (5) FileLock advisory y path-to-descriptor/TOCTOU no cerrados, (6) 5 escritores ID-only y CAS no-replace no resueltos, (7) Android/G15 sin certificar. Ningún GO global ni READY global.
Cualquier PASS B3A sólo acredita entrypoint read-tree preexistente DEV, no autoridad, WAL, CAS, crash ni producción.

**Reglas operativas**: guardar B1–B5 solo docs + pointer, obtener guardia SUCCESS, emitir permiso READY independiente por las tres rutas exactas con blob-evidencia B1–B5 y nuevo guard, recién ejecutar B6/B7 y bloquear permiso al cierre. Writer CAS por HEAD para cada escritura; liberar durante CI. V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche y G15 OFF; `main` y V4.4 intactos.
