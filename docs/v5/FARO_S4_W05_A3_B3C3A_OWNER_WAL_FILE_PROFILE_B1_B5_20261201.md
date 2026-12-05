# FARO V5 — W05-A3 B3C3A: perfil estructural WAL de cinco DB, B1–B5 diferencial

Argentina 2026-12-01. HEAD auditado `442ee4e77126fa3f180127445c3c8e01f33fef5a`; rama `work/s3-night-20261102`.
Unidad `S4_W05_A3A1C4J2S1B1D2B0B3C3A_OWNER_WAL_FILE_PROFILE_READONLY_DEV`.

**B5 GO CONDICIONAL sólo para nuevo perfil estructural inerte, DEV/Linux JDK21.** Sigue **NO-GO** para PRE/POST real, fingerprint de contenidos, SQLite/WAL runtime, C4J1, SQL16 ACTIVE, CAS, Apply, producción y cualquier mutación del árbol. Este documento NO otorga READY: guardia documental y permiso exacto separado obligatorios.

## B1 — evidencia, identidad y hueco

- B3C3 B1–B5 arquitectura publicada en `FARO_S4_W05_A3_B3C3_REAL_PREPOST_OWNER_DEPENDENCY_B1_B5_20261201.md`, blob `7e15c4114913c19ff7f116f4342acef5dbdbee5d`, checkpoint `442ee4e77126fa3f180127445c3c8e01f33fef5a`, guard `46570482336` SUCCESS. Permiso B3C2 consumido BLOCKED, writer RELEASED epoch 2559.
- B3C2 diagnóstico owner/pointer/fence 20 nuevos + 56 regresiones XML originales 76/76, run `46563093380` SUCCESS; no repetir como nuevo PASS.
- `FileSql16DevRootLeaseOwner.kt` blob `d5cb1e0920e21b60d7e32ab8e56a25f01768fada` es único FileChannel/FileLock DEV cooperativo, `acquireExistingReadTreeDevOnly` sin CREATE. Observa original ticket+INTENT+journal+FULL selected+fence bajo gate, pero NO examina físicamente ficheros DB de target sin generar directorios.
- `FileSql16DevExistingRecordSnapshotReader.kt` blob `74af64f63b0190d73b86f908bd074ec59de3d82a` usa `SecureDirectoryStream`, NOFOLLOW y no CREA; `GenerationStoreFiles.WORKSPACE_V2` enumera exactamente cinco nombres canónicos (reality, commercial-evidence, web-evidence, auxiliary, workspace). `FileStorageGenerationLayout.requireStaged` y `FileSql16WalIntentLedger` instancian `DurableRecordDirectory` y pueden hacer mkdir: no deben usarse en esta nueva observación.
- El `FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly` sigue tomando channel y lease crudos y no demuestra identidad del lease raíz (collage D1). No transferir el par crudo ni añadir segundo lock.
- La suite `Sql16DevOwnerOperationPhaseBindingT2Test.kt` blob `36d6cd525f99845b020dbed8853f7488323dfdcc` trae 16 B3B2 + 12 B3C0 + 12 B3C1 = 40 casos existentes; Fixture crea root/bootstrap/INTENT/journal/fence sin generación target real. Añadir una sub-suite separada o métodos nuevos de fixture sin modificar asserts previos.

## B2 — reutilización/V4.4

V4.4 no contiene este protocolo ni sustitutos. Reusar el MISMO owner, `SingleProcessMaterialWriteGate`, `StorageGenerationId`, `MaintenancePathIdentity` y `GenerationStoreFiles.WORKSPACE_V2`. Dejar `FileSql16WalIntentLedger`, FileStorageGenerationLayout, J1/INTENT codecs, policies, Android, C4J1 y S1B2 sin cambios. No copiar lector SQL completo ni inventar token válido.

## B3 — alternativas y decisión

A. Usar `FileStorageGenerationLayout.requireStaged` o Ledger legacy para mirar DB: DESCARTAR, constructors con efecto mkdir.
B. Instanciar `FileLock` nuevo o aceptar un `channel/lease` de caller: DESCARTAR por collage/doble titularidad.
C. Recorrer `Files.walk` por path para afirmar identidad: DESCARTAR por symlinks/TOCTOU.
D. **ELEGIDA**: método owner-bound de perfil estructural sólo de metadatos bajo `gate`, que primero obtiene B3C1 original VALIDATED, origin FULL seleccionado, no accepted writes y replay fence ABSENT. Abrir con `SecureDirectoryStream` root → generations → generation SHA(target), con NOFOLLOW_LINKS; enumerar 5 archivos principales y sidecars permitidos sin crear, comprobar regular/nlink=1/fileKey descriptor vs path/size no vacía, `-journal` prohibido y `-wal` material no aceptado (>32 bytes). Revalidar owner+phase+fence después. Devolver copia efímera de nombres/tamaños, SIN handles ni autoridad.
E. Verificar hashes de DB, contenido WAL real o cinco conexiones SQLite: DIFERIR a subunidad distinta luego de esta caracterización, porque exigiría atestación descriptor/host y semántica SQLite no demostrada aquí.

## B4 — rutas, pruebas y CI previstas

Rutas exactas permitidas SOLO tras guard éxito y READY exact3 independiente:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`: método `observeOriginalWalFileProfileDevOnly(operationId)` y DTO de metadatos (inert). No crear directorios, no exponer callback/lease/Channel ni escribir a DB.
2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`: 9 pruebas nuevas B3C3A, reutilizando fixture anterior, sin modificar las 40 aserciones certificadas: happy path cinco archivos, faltar DB, symlink, hardlink, WAL material, journal sidecar, target/origin pointer inválidos, host revocado, árbol no modificado.
3. `.github/workflows/faro-v5-s4-w05-a3-b3c3a-owner-wal-file-profile.yml`: CI Linux/JDK21 dirigido, parent READY exact3+preflight, Gradle `:maintenance:test` clase anterior con XML **49/49 esperado** (9 nuevas + 40 regresión de fuente afectada), artifact XML originales incluso en fallo. No declarar PASS antes de ZIP/XML y guard SUCCESS.

No abrir Android, pagar APIs ni activar runtime. El resultado expone sólo tamaño/shape de cinco archivos; ni siquiera un PASS de 49/49 sería PRE/POST real.

## B5 — auditoría adversarial y STOP

**GO CONDICIONAL exclusivamente para esta unidad estructural sin mutación:** rechazar file faltante, symlink/hardlink, ruta root reemplazada, descriptor/Path fileKey divergente, FileLock expirado, host reabierto, pointer distinto a origin FULL, fase no VALIDATED, fence presente o conflictivo, sidecar journal, WAL material, longitudes o secuencias erróneas, dir target incorrecto, tamaño DB 0. Comprobar árbol idéntico antes/después de feliz/fallo, no crear si falta target.
No afirmar snapshot atómico frente a un escritor no cooperativo; metadata pueden cambiar entre inspecciones. NO usar `Files.isRegularFile` solo como respaldo de identidad; validar un descriptor SDS. Si el runtime Linux no soporta SDS, fail-closed.
**B5 global NO-GO** para D2B0 completo: no se verifica fingerprint criptográfico original, SQLite WAL aware de cinco stores, host auténtico, PRE/POST ni migración C4J1; el siguiente bloque sigue auditando esos faltantes. S1B2 CAS five writers, N+2, crash/power loss y Android siguen separados.

Secuencia: publicar auditoría → guard SUCCESS → READY exact3 en commit separado → guard READY SUCCESS → B6 → CI+guard → B7 original XML → permiso BLOCKED y writer RELEASED. Hasta READY sólo documentación. `main`, V4.4, V2 productiva, SQL16 ACTIVE, stock real, pagos, Apply y Auto/Noche OFF.
