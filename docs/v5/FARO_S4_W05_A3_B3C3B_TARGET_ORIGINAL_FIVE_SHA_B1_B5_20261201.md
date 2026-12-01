# FARO V5 — W05-A3 B3C3B: hash original de cinco DB target, B1–B5 diferencial

Argentina, 2026-12-01. HEAD verificado `f570540ca6f79f72536207581129afb3f94b60da`; unidad `S4_W05_A3A1C4J2S1B1D2B0B3C3B_ORIGINAL_TARGET_SHA256_READONLY_DEV`.

**B5 GO CONDICIONAL sólo para observación cripto del target inerte, Linux/JDK21 DEV. B5 NO-GO para PRE/POST real, SQLite WAL, C4J1 migrado, CAS, Apply y SQL16 ACTIVE.** Este documento no concede permiso READY; se requiere guardia B1–B5 y permiso individual de rutas exactas antes de B6.

## B1 — evidencia y problema físico preciso

- B3C3A ya B7 PASS scoped `49/49` XML originales: código `88b21fdca5aad654b00aa4eef1fb8011d137cf24`, guard `46571435123` SUCCESS, CI `46571435269` SUCCESS, ZIP artifact `15450771498` digest `7030e494c45dc7acc81a7861949f1e75a7141cdfbb1f454ea69f577d259fae3f`, documento B7 `FARO_S4_W05_A3_B3C3A_OWNER_WAL_FILE_PROFILE_B7_PASS_XML49_20261201.md` blob `5a54d98ea79908a10f83b522ee07421ecf5a6376`. Checkpoint final `f570540ca6f79f72536207581129afb3f94b60da` guard `46571821356` SUCCESS; writer RELEASED epoch 2563; permiso BLOCKED. No repetir como nuevo B7.
- `FileSql16DevRootLeaseOwner.kt` blob `00a2c57924ab6c199650d07832d3595a6ef05e0b` ya obtiene owner vivo, J1/INTENT original, journal VALIDATED, selected origin FULL, fence ausente y perfil estructural de cinco DB sin CREATE. Pero devuelve tamaño/nombre, **no hash de contenido**.
- `FileSql16DevExistingRecordSnapshotReader.kt` blob `74af64f63b0190d73b86f908bd074ec59de3d82a`: `readOriginalJ1TicketAndIntentDevOnly(operation)` ya valida bytes J1 originales+INTENT idénticos por SHA, pero el DTO sólo expone operación/origen/target/ticketSha256, no `targetHash` presente dentro del ticket auténtico. Ampliar DTO interno inerte, sin cambiar `Sql16OriginalTicketIntentCodec` ni generar ticket falso.
- `FileSql16WalIntentLedger.kt` blob `27eda54f71aa8b465fd7aa937af4ed4400b9fd77` usa `fingerprint` original: `SHA256(SHA256(reality.db) || SHA256(commercial-evidence.db) || SHA256(web-evidence.db) || SHA256(auxiliary.db) || SHA256(workspace.db))` en ese orden. Reutilizar EXACTA fórmula de cinco hashes; NO instanciar Ledger/Format/Layout mutantes, no aceptar hash de archivo completo concatenado.
- Riesgo: un lector de filesystem externo sin cooperación puede sustituir bytes entre comprobaciones; un digest comparable no es garantía PRE/POST ni de atomicidad multirraíz. No llamar a SQLite desde Maintenance.

## B2 — reuse/V4.4, alcance

V4.4 no aporta identidad SQL16 WAL. Reusar Owner B3C3A, lista `GenerationStoreFiles.WORKSPACE_V2`, `MessageDigest SHA-256`, J1/INTENT typed codec, `SecureDirectoryStream`, NOFOLLOW_LINKS y `SingleProcessMaterialWriteGate`. Preservar todos los 49 asserts B3B2/C0/C1/C3A; no reabrir suites sin cambio de fuente. Mantener `:maintenance` sin dependencia inversa de generation y sin APIs pagas.

## B3 — alternativas adversariales

A. Comparar hashes calculados de bytes de prueba contra un literal inventado: **DESCARTAR**; debe usar targetHash de ticket ORIGINAL, validado contra INTENT.
B. Leer con `Files.newInputStream(Path)` sin descriptor anchored: **DESCARTAR** para este nuevo alcance; path/alias puede divergir.
C. Crear `FileSql16WalIntentLedger` para aprovechar fingerprint: **DESCARTAR**; constructor `DurableRecordDirectory` puede mkdir; usa FileLock crudo y legacy borrowed.
D. **ELEGIR:** exponer `targetHash` como propiedad interna adicional del DTO inerte J1/INTENT; en Owner B3C3B invocar perfil estructural ya certificado, abrir `SecureDirectoryStream` anchored hasta target, hacer lectura incremental de 5 DB con `newByteChannel(READ, NOFOLLOW_LINKS)`, validar nlink=1, fileKey/size pre/post, cap de 64 MiB por DB para prueba DEV, procesar SHA256-of-five-SHA256, comparar con targetHash autenticado; revalidar mismo ticket/INTENT/J1 y owner+pointer/fence/phase al retorno. No efectuar CREATE, SQLite ni callbacks arbitrarios.

## B4 — cuatro rutas y matriz de test

Tras guard documental SUCCESS, emitir READY **exact4** exclusivo:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt` — DTO interno J1/INTENT `targetHash`, sin cambiar API previa ni lectura.
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt` — `observeOriginalTargetFingerprintDevOnly` inerte, no canal/lease al caller, no alias, sin escrituras.
3. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt` — **8 tests nuevos B3C3B** que reescriben únicamente ticket/INTENT de fixture con hashes auténticos de cinco DB: hash correcto/árbol idéntico, cambio de bytes mismo tamaño, hash target inválido pero J1/INTENT coherente, DB ausente, symlink, sidecar material, revocación host, operación ajena. Sin falsos tests B3C3A.
4. `.github/workflows/faro-v5-s4-w05-a3-b3c3b-original-target-sha256.yml` — CI Linux/JDK21, preflight exact4 del padre READY, `:maintenance:test --tests Sql16DevOwnerOperationPhaseBindingT2Test` y XML original **57 = 8 nuevos + 49 afectados**, failures/errors/skipped=0. Artifacts siempre, incluso fallo.

## B5 — disposición y no-go global

**GO CONDICIONAL B6 sólo para hash target en DEV; no READY aún.** Rechazar symlink/hardlink, missing DB, alias por descriptor/path, >64MiB, WAL material >32, -journal, host revocado, phase/pointer/fence alterados, J1/INTENT incoherente, hash incorrecto, operación foránea; fail-closed sin mutar árbol ni liberar un token exportable. No afirmar snapshot atómico o comprobación de formato SQLite original, source hash, DB physical WAL ni capacidad de activación. No cambiar `main`, V4.4, V2 productiva, Apply, pagos, stock real, Auto/Noche. Siguiente B3C3C (hash fuente + WAL físico auténtico), D2B1 solo después de puente probado.
