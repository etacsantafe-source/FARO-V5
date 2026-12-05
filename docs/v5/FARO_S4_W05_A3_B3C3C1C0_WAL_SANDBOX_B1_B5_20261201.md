# FARO V5 — B3C3C1C0 physical WAL sandbox, isolated TEST ONLY — B1–B5
Fecha: 2026-12-01. Rama work/s3-night-20261102. Reviewed HEAD a2ff6406a798b51aae571d88700ff4f361eebea3.
Unidad: S4_W05_A3_B3C3C1C0_WAL_SANDBOX_TEST_ONLY.
**B5 GO CONDICIONAL TEST-ONLY exact2, no READY before guard SUCCESS; B3C3C1C1/global NO-GO.**

## B1 — estado verificable y brecha
- B3C3C1B SQL14 original ticket+fence B7 PASS Linux/JDK21 DEV XML84/84, code a23b40f3, CI 46689882337 SUCCESS, closure guard 46690733887 SUCCESS, writer RELEASED 2590. No repetir.
- B3C3A/B/C0/C1A/C1B prueban propietarios, bytes SHA y tickets históricos sobre fixtures sintéticos; S0A original CI 46265674673 XML3/3 exploró SQLite SQL16 canon pero no una prueba de fuente+destino WAL de diez DB ni de observación completamente no mutante. B3C3C1C global sigue B5 NO-GO.
- Ensayo local aislado sin tocar repositorio: CPython sqlite3 con diez DB SQLite WAL (cinco fuente user_version 15,2,2,4,4; cinco destino 16,2,2,4,4). El ensayo reproduce datos COMMITTED en WAL mientras los escritores permanecen abiertos sin operaciones concurrentes. Una copia de DB+WAL+SHM leída via mode=ro ve los datos; immutable=1 sobre esa copia no vio tabla WAL-only en el SQLite local. Ocho pruebas locales PASS; **no CI, no B7**.
- Hipótesis falsable: lectura física de copia aislada+consistente permite verificar committed WAL sin escribir árbol original, pero copiar sin quiescence del origen NO es snapshot atómico. Necesario registrar prueba real de carrera y fail-closed.

## B2 — V4.4, reuse, no repeat
No hay en V4.4 un test durable que atestigüe SQL15→SQL16 bajo mismo owner. Reutilizar solo noción cinco stores, patrones NOFOLLOW/nlink en B3C3A/B, CI guard y contratos de lectura histórica. Generación S0A/S0B1A/B1B ya B7 PASS; no duplicar sus suites ni llamar FileSql16WalPhysicalVerificationReceiptDev, FileSql16WalIntentLedger, C4J1 o constructors con CREATE. Python sqlite3 de librería estándar para matriz TEST_ONLY, sin app/module dependency, sin APIs pagas ni red.

## B3 — investigación externa, alternativas y límites
Fuentes primarias consultadas el 2026-12-01:
- SQLite WAL https://www.sqlite.org/wal.html : lectores WAL deben considerar -wal/-shm, y aun la apertura read-only puede crear sidecars según estado y permisos.
- SQLite URI https://www.sqlite.org/uri.html : mode=ro no equivale a ausencia garantizada de modificaciones de sidecars; immutable=1 deshabilita locking y change detection y solo es válido cuando los bytes SON inmutables.
- SQLite WAL Format https://www.sqlite.org/walformat.html : frames WAL y shared memory deben tratarse juntos, la copia de archivos bajo escritor no cooperativo puede ser incoherente.
- SQLite Isolation https://www.sqlite.org/isolation.html : snapshots/cambios concurrentes no inferibles de hash de DB plano.
Alternativa A: abrir directamente live root con mode=ro: DESCARTAR para Maintenance; ro por sí solo no garantiza cero efecto sobre -shm.
B: abrir directamente live root immutable=1: DESCARTAR; puede omitir WAL no checkpointed y deja de detectar cambios.
C: **solo en test** preparar diez SQLite reales en TEMP, capturar manifest de DB/WAL/SHM con SHA y file identity, copiar a un directorio descartable externo al source, verificar manifest repetido; abrir únicamente COPIA con mode=ro y PRAGMA quick_check, foreign_key_check, user_version, filas WAL-only: ELEGIR para caracterización; no promover a producción.
D: SQLite Online Backup https://www.sqlite.org/backup.html : REFERENCIA futura, crea destino y requiere snapshot/lock; no sirve como reader Maintenance inerte.

## B4 — scope exact2 y criterios binarios
Rutas funcionales TEST ONLY (requieren nuevo permiso READY posterior a guard):
1. scripts/v5/test_b3c3c1c0_wal_fixture_matrix.py
2. .github/workflows/faro-v5-s4-w05-a3-b3c3c1c0-wal-sandbox.yml
- OCHO tests stdlib que cubren lectura diez DB reales con WAL no checkpointed y SOURCE unchanged, rechazo de live source directa, WAL faltante, symlink WAL, hardlink main, user_version destino errado, carrera write-after-manifest y copia adulterada.
- Sólo fixtures @TempDir del runner; 0 writes a código de producción y 0 llamadas a FARO owner/ledger/Apply/activación. Test logs CI con XML JUnit original **exact8** sin errores/skip y artifact original; guard seven-block y preflight HEAD^ exact2. El documento NO presume que el XML ya exista.
- Los nombres de DB en este prototipo son explícitamente nombres de pruebas, no ABI definitivo para GenerationStoreFiles.WORKSPACE_V2. Un lector posterior debe verificar los nombres canónicos reales.

## B5 — auditoría adversarial y decisión
GO CONDICIONAL **solo para tests** una vez validado guard documental SUCCESS y permiso READY exact2. Capturar WAL con writers abiertos pero sin cambios concurrentes, no declarar snapshot atómico; carrera forzada debe fallar cerrado. No usar immutable=1 para certificar WAL; datos en copia deben verse bajo mode=ro. No permitir que este workflow publique lease, permission, CAS, PRE/POST ni receipt. Rechazar symlink/hardlink, ausencia WAL/SHM, db version mismatch y alteración de copia; el test no prueba resistencia contra un proceso no cooperativo, identidad inmutable de snapshot o Android.
**B3C3C1C1/global, D2B1/C4J1, SQL16 ACTIVE siguen NO-GO; V2 productiva, stock real, pagos, Auto/Noche OFF.**
