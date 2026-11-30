# FARO V5 — S1B1D2B0A B7 PASS (side effects de constructores; DEV)

Fecha Argentina 2026-11-30. Rama work/s3-night-20261102. Código SHA 3fa9de8b23e973053432bcee02dbc1fdfa4d10d9.
Unidad S4_W05_A3A1C4J2S1B1D2B0A_READONLY_INITIALIZER_EFFECTS_TEST_DEV.
**B7 PASS SOLO para CARACTERIZACIÓN DEV de 3 tests nuevos.** S1B1D2B0 bridge funcional sigue NO-GO, SQL16 ACTIVE y V2 productiva OFF.

## B7 — original XML, SHA, scope y protocolo

- Evidencia B1–B5: docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0A_CONSTRUCTOR_READ_SIDE_EFFECTS_B1_B5_20261130.md, blob 4f7a85ffa56c2c6d66ae0cc51a2ea84e3d5541c9, guard documental 46419166901 SUCCESS. Permiso parent READY exact2, guard 46419377750 SUCCESS.
- Compare parent e1b34203e414af2a70e11e840c3414a98dd6772d -> código 3fa9de8b23e973053432bcee02dbc1fdfa4d10d9: 1 commit, exactamente 2 archivos nuevos:
  - v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16ReadonlyConstructorEffectsProbeT2Test.kt, blob caa2ec71e7b9d88591b63c30add5da102f847a9f.
  - .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0a-readonly-init.yml, blob e63ff1b3d50f26fc94a480c0993133476c36725e.
- No src/main, pointer/J1/SQLite/C4J1/App modificado, ni dato real de host. Permiso de test-only no transferible.
- GitHub mandatory seven-block guard 46419631026 SUCCESS, SHA 3fa9de8b23e973053432bcee02dbc1fdfa4d10d9. CI Actions 46419631043 SUCCESS en MISMO SHA, job 141851132921 SUCCESS; preflight READY exact2, Gradle Maintenance y verificación XML todos SUCCESS. Artifact ORIGINAL ID 15378361266, faro-s1b1d2b0a-original-xml, descargado como ZIP y abierto independientemente.
- XML único TEST-ar.com.faro.v5.maintenance.Sql16ReadonlyConstructorEffectsProbeT2Test.xml. SHA256 del XML sin comprimir: eded6551f7cc238ead4859fc66a0dbfd502b27bfd6fd32185a8c8a740b986ca2. Suite tests=3, failures=0, errors=0, skipped=0; time 0.069s. Casos originales sin error/failure/skip:
  - s1b1d2b0aDormantRootOwnerDoesNotCreateBootstrapDirectory()
  - s1b1d2b0aWalIntentOwnerAcquisitionCreatesMissingIntentDirectory()
  - s1b1d2b0aInitialPointerReadCreatesMissingBootstrapActiveDirectory()
- System-out original: S1B1D2B0A_DORMANT_OWNER_CREATES_ONLY_ROOT_LOCK_NOT_BOOTSTRAP, S1B1D2B0A_WAL_LEDGER_ACQUIRE_CREATES_INTENT_DIRECTORY_WITHOUT_INTENT, S1B1D2B0A_POINTER_READ_CONSTRUCTOR_CREATES_ACTIVE_DIRECTORY.

## B7 — interpretación adversarial y separación de operaciones

1. FileActiveGenerationPointer(root).read(), cuando no hay registros activos, devuelve null pero la construcción de DurableRecordDirectory crea bootstrap/active. La **API de lectura no es estructuralmente libre de escrituras** sobre root nuevo.
2. FileSql16WalIntentLedger.acquire en un root sin INTENT crea bootstrap/sql16-wal-intents y transport root.lock al inicializarse; no publica un INTENT, pero sí modifica el árbol. La futura API de observación tipada debe distinguir: solo lectura de datos de negocio vs cero cambios de filesystem. NO prometer la segunda sin exigir estructura preexistente y auditar constructores transitivos.
3. FileSql16DevRootLeaseOwner.acquire crea finance9-dev-root.lock pero no bootstrap; por tanto el owner tampoco es una API 100% sin efectos, aunque su superficie es más reducida.
4. Estas son observaciones JUnit Linux/JDK21 con @TempDir. No probaron Android/G15, fsync de directorio, crash/recovery, no-replace CAS, seguridad contra aliases concurrentes, operación RESTORE real ni identidad host fuerte. No repiten S1B0 XML23, B1C XML5, D1 XML4 ni D2A XML5.
5. No se hizo ni se autoriza modificación del puntero real, READ_ONLY lógico no equivale a exclusividad global. FileLock advisory y MaterialWriteGate por instancia no aíslan a un escritor no cooperativo. C4J1 sigue usando raw lease en PRE y mantiene VALIDATED-only; S1B2 5 escritores ID-only abiertos.

## B7 — cierre y D2B0B NEXT

S1B1D2B0A B7 PASS limitado a 3 tests de caracterización, consumir READY y BLOCKED; last_code_review PASS del SHA 3fa9de8b23e973053432bcee02dbc1fdfa4d10d9 con este documento y guard. Writer RELEASED después de checkpoint con CAS remoto. Guardia documental final debe dar SUCCESS antes de cerrar.

NEXT S1B1D2B0B B1–B5: construir contrato de *fence tipado* PRE/POST que no entregue FileLock al consumidor y no use callback genérico como autoridad de escritura. Determinar exactamente qué constructors crean dirs, exigir estructura preexistente o diseñar lector puro que no haga mkdir; evidencia negativa antes de READY funcional. Si no se puede acotar retorno/callback, NO-GO. D2B1 C4J1 migration, D2B2 host/path-to-descriptor, S1B2 CAS legado y S1C siguen pendientes. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche OFF.
