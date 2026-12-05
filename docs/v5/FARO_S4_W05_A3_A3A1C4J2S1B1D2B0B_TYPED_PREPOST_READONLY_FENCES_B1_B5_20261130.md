# FARO V5 — W05-A3 / S1B1D2B0B · fences PRE/POST tipados READ_ONLY (B1–B5)

Fecha Argentina: 2026-11-30. Rama: `work/s3-night-20261102`.
Baseline auditado: `0b3df128e5dce6f0d530a23b54a04d8701c777a5`.
Unidad: `S4_W05_A3A1C4J2S1B1D2B0B_TYPED_PREPOST_READONLY_FENCES_PREAUDIT`.

**DISPOSICIÓN B5: NO-GO para B6 funcional, READY, integración C4J1, SQL16 ACTIVE y cualquier CAS.** Es una preauditoría documental nueva, no una ejecución de tests ni prueba de ausencia de escrituras en disco.

## B1 — Evidencia y distinciones obligatorias

1. D2B0A B7 PASS acotado en `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0A_B7_PASS_CONSTRUCTOR_SIDE_EFFECTS_XML3_20261130.md`, blob `1a2e58fa700302ddeb962b816e637909f90871f3`, código `3fa9de8b23e973053432bcee02dbc1fdfa4d10d9`, CI original `46419631043` SUCCESS (3/3 XML; artifact `15378361266`), guardia `46419631026` SUCCESS. Los resultados NO se repiten.
2. `FileActiveGenerationPointer.kt` (blob `9b101a489819297ddf70406b990e5e5952de2a7b`) construye `DurableRecordDirectory(bootstrap/active)`; `DurableRecordFiles.kt` (blob `608097f740bcbabf927db13bc18983e74df81c37`) ejecuta `Files.createDirectories` en `init`. Una llamada `read()` sobre raíz fresca crea estructura, aunque devuelva null.
3. `FileSql16WalIntentLedger.kt` (blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`) construye directorios de puntero y de `bootstrap/sql16-wal-intents`. `acquire()` abre `finance9-dev-root.lock` con `CREATE`; `observeCanonicalWithBorrowedRootLeaseDevOnly` instancia el Ledger dentro del PRE prestado, por lo que el callback nominalmente READ_ONLY no tiene por sí mismo semántica «cero mkdir».
4. `FileSql16DevRootLeaseOwner.kt` (blob `060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4`) no crea bootstrap; SÍ puede crear `finance9-dev-root.lock` con `CREATE`. Su `assertFilesystemLeaseLiveDevOnly` sólo observa liveness/integridad de ruta y no autentica host real frente a adversarios.
5. C4J1 (`FaroV5Household16Evidence2DevJournaledCutover.kt`, blob `54a708b51616d2744ae121b65c0e563da8b7e74d`) mantiene canal/lease crudos propios, invoca PRE Legacy con callback y separa POST. Está en VALIDATED-only: ni C4J1 ni el owner dormido ejecutan publicación/rollback.
6. La arquitectura debe distinguir **READ_ONLY lógico** (no mutar negocio), **READ_ONLY estructural** (no crear/modificar entradas filesystem) y **autoridad/exclusión** (único owner y protección de procesos). Ninguna de las tres implica automáticamente las otras. Aun lectura real puede tocar metadatos de acceso; no anunciar «cero escrituras físicas absolutas» por comparación de entradas.

Aceptación para un futuro adaptador: owner único de Maintenance sin exportar `FileLock`/`FileChannel`; root canónico y su identidad; operación RESTORE, puntero FULL `(sequence,generationId)`, destino SQL16, ticket J1 y INTENT original; status VALIDATED; comprobación de pre/post con caducidad; sin callback general como autorización de escritura, sin `CREATE`/`createDirectories` en el camino de observación y fail-closed al faltar estructura.

## B2 — Reutilización y límites de regresión

V4.4 sólo aporta referencia de UX, no tiene fence root/SQL16 homologable. Reutilizar `SingleProcessMaterialWriteGate`, owner DEV dormido D2A, políticas de ticket/INTENT y los checks de los lectores originales; conservar las firmas PRE legacy hasta migración separada. No repetir S1B1C XML5 (ATOMIC_MOVE replace), D1 XML4 (collage de locks), D2A XML5 (owner dormido), D2B0A XML3, S0B1C2B/C, W1–W4, A1/A2 y suites B7 certificadas. No abrir nuevo canal/lease mientras C4J1 tenga uno: un mismo lock no es reentrante dentro de JVM.

## B3 — Alternativas evaluadas

- A. Renombrar callback o agregar `readOnly=true`: **DESCARTADA**. No elimina mkdir ni impide mutación del callback.
- B. Pasar raw `FileLock`/`FileChannel`, boolean `hasLock`, `closedDevHost` del caller o FileKey de una ruta como credencial final: **DESCARTADA**. Collage, falsificación cooperativa y TOCTOU abiertos.
- C. Confiar en PRE/post observando sólo ID y en `ATOMIC_MOVE`: **DESCARTADA**. Falta secuencia FULL y no-replace; S1B1C mostró reemplazo de destino.
- D. **CANDIDATA PARA INVESTIGACIÓN**: lectura de árbol existente, sin constructors que crean ni `CREATE`, con comprobación NOFOLLOW_LINKS, archivo regular, `unix:nlink==1`, origen FULL, target, ticket+INTENT y owner Maintenance vigente. Nunca publicar.
- E. Separar subunidad de caracterización del árbol PREEXISTENTE antes de una nueva API: **ELEGIDA COMO SIGUIENTE PRUEBA TEST-ONLY**. Los tests actuales cubren árbol FALTANTE, no el control de estabilidad de árbol presente.
- F. Refactor C4J1, observer, CAS y crash/recovery juntos: **DESCARTADA**. Mezcla autoridades y fases no habilitadas.
- G. Descriptor/inode por `fstat`/Android JNI/openat: **ESTUDIO FUTURO**, no probado en JVM ni G15, y no autoriza código hoy.

Referencias primarias conocidas: Oracle Java 21 `Files` / `StandardOpenOption` / `FileLock` / `BasicFileAttributes` y código fuente FARO auditado. Un `FileLock` es advisory frente a escritores no cooperantes; `Files.createDirectories` tiene efectos potenciales; `fileKey` de Path no es identidad inmutable del descriptor.

## B4 — Contrato acotado y plan por unidades

**D2B0B (esta unidad)**: sólo definición, alternativas, B5 adversarial y NO-GO documentado; ninguna ruta `v5/**` ni workflow funcional autorizado. No existe aún API tipada segura que pueda sustituir el PRE/POST C4J1.

**D2B0B1 (NEXT, preauditoría independiente)**: caracterización TEST-ONLY de un root previamente poblado. Congelar luego rutas exactas nuevas de test y workflow, sin `src/main`, con `@TempDir` y Java 21. Ensayos realmente nuevos: (1) árbol `bootstrap/active`, `bootstrap/sql16-wal-intents` y lock preexistentes, comparar nombres/identidad/tamaño antes y después de inicializar lectores sin preparar INTENT ni escribir registros; (2) rechazar symlink/alias y cambios de identidad en preflight de árbol existente sin instanciar constructores con mkdir; (3) verificar que dueño dormido no exporta canal ni permite convertir un comprobador READ_ONLY en permiso de escritura. Si los tests requieren alterar `src/main` o duplican D2A/D2B0A, reformular B1–B5 en lugar de emitir READY. No afirmar atomicidad ante carreras con otra app.
 
**D2B0B2**: diseñar interfaz tipada `PRE`/`POST` sin callbacks genéricos, con pruebas de árbol ausente y presente y sin exportar lease; solo tras evidenciar cero efectos estructurales en el camino concreto, publicar permiso funcional exacto si B5 lo avala. Un token/fence únicamente verifica lectura; jamás concede CAS ni transforma VALIDATED en SWITCH_PREPARED.

**D2B1**: migrar C4J1 al mismo owner Maintenance y adaptar su PRE/POST sin segundo lease, permiso separado. **D2B2/S1B2/S1C**: host/descriptor, crash recovery, cinco escrituras ID-only legacy, fases/journal y solo después reconsiderar activación.

## B5 — Auditoría adversarial y disposición

**NO-GO funcional** por seis bloqueos independientes: (1) constructor activo con mkdir probado; (2) `CREATE` del root lock, incluso en owner nuevo; (3) C4J1 todavía dueño raw separado y callback legacy; (4) PRE/POST sin contrato tipado que impida uso de callback arbitrario o lease collage; (5) path/inode/host no autenticados contra carreras ni escritores no cooperantes; (6) SQL16 ACTIVE, CAS exacto, no-replace/crash, Android y cinco rutas legacy pendientes.

Criterios de prueba nueva: árbol ausente debe FALLAR antes de constructor con side effects; árbol presente y canónico no debe crear entradas; aliases/hardlinks/symlinks, operación/target ajenos, caducidad, owner revocado y root renombrado deben fallar cerrados. Nunca disfrazar un FAIL por skip o por fixture que crea el objeto antes de medir. Si no puede demostrarse, NO-GO se mantiene.

**Cierre de esta preauditoría:** B1–B5 documentados; B5=NO-GO funcional; B6/B7 NOT_RUN; sin permiso READY nuevo. Siguiente unidad real D2B0B1 B1–B5 independiente para pruebas de árbol preexistente, si hay delta válido. Mantener SQL16 ACTIVE, V2 productiva, Apply/pagos/stock real, Auto/Noche y G15 OFF.
