# FARO V5 — B3C3C1C1C · quiescence y atomicidad física SQLite/WAL bajo owner — B1–B5 diferencial NO-GO
Fecha 2026-12-01. Base evidencia B3C3C1C1B código `e1aa51a89ec959ca125ec327548e9807ac54ad70`, CI 46719636452 XML8/8 PASS; B7 en `docs/v5/FARO_S4_W05_A3_B3C3C1C1B_IDENTITY_JOURNAL_B7_PASS_XML8_20261201.md`.
**B5 NO-GO actual para código Maintenance, SQL16 ACTIVE, PRE/POST y snapshot físico productivo; NO READY.**
El objetivo de esta auditoría es definir límites verificables ANTES de cualquier concesión, no volver a escribir B3C3C1A/B ni los tests XML8/5 certificados.

## B1 — evidencia y cuello de botella
El owner `FileSql16DevRootLeaseOwner.kt` (blob `882abeb39bc68534d05e330ade891aeb587e0c10`) ya utiliza `SecureDirectoryStream`, `fileKey`, `NOFOLLOW_LINKS`, SHA fuente y destino y bitácoras originales. Su `observeOriginalWalFileProfileDevOnly` limita `-wal` a 32 bytes para el target original y rechaza `-journal`. C1C1B construyó una copia física experimental con 10 DB WAL material y resuelve dos races específicas, pero no hay un único punto de linealización de todo el par SQL15→SQL16 ni un fence duradero contra escritor de otro proceso. `SingleProcessMaterialWriteGate` NO coordina otros procesos.
Los hashes originales J1/INTENT están ligados a DB main sin una prueba de WAL committed concurrente sobre los dos extremos. Ningún XML8 experimental demuestra equivalencia del contenido lógico entre generaciones SQL15/SQL16, ni AtomicApply/ApplyPlan.

## B2 — V4.4 y reutilización
V4.4 no ofrece una instantánea interprocesal nativa comparable. Reusar sólo observación original del owner Maintenance, contratos cinco tiendas, SQL15/SQL14 lineage, predicados SQLite `quick_check` y `foreign_key_check` de generación y fixtures TEST_ONLY. No importar el escritor `FileSql16WalPhysicalVerificationReceiptDev` al owner Maintenance: publica receipts y puede crear archivos; owner actual debe seguir inerte. No repetir C1C1B XML8 ni C1C1A XML5.

## B3 — alternativas con documentación externa
SQLite https://www.sqlite.org/wal.html y https://www.sqlite.org/walformat.html: el commit en `-wal` puede no figurar en main; `-shm` participa en lectores y locks, y readonly no equivale a no mutación. `immutable=1` sobre bytes offline ignora WAL-only y NO se autoriza para validar commits vivos.
SQLite https://www.sqlite.org/backup.html: Online Backup API provee snapshot de CADA conexión SQLite, no un snapshot atómico de diez DB independientes por defecto; además crea un destino, por lo que NO se llama en el reader inerte del owner.
Linux https://man7.org/linux/man-pages/man2/openat2.2.html y Java https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html: un descriptor anclado fortalece confinamiento y rechazo de alias, NO impide que otro proceso escriba o haga checkpoint.
A) confiar en hashes repetidos + inode: **DESCARTAR para admission** (sin exclusión del escritor externo). B) SQLite readonly directamente en raíz: **DESCARTAR** por creación/mutación posible de sidecars. C) snapshot offline de cada SQLite bajo quiescence cooperativa verificable y owner global: **ADAPTAR como ensayo futuro**, especificar quién congela writers y restaura operación tras fallo. D) Online Backup por DB en root separado: **REFERENCIA para pruebas**; requiere demostrar epoch común o un contrato de consistencia semántica entre cinco+cinco. E) bloquear filesystem global con root file lock no cooperativo: **DESCARTAR**, otro proceso puede ignorarlo.

## B4 — diseño de aceptación siguiente
Diseñar y probar sin producción:
1. Fuente SQL15 seleccionada y target SQL16 STAGED, ambas con 5 SQLite físicos; verificar `user_version`, `quick_check`, `foreign_key_check`, WAL-only filas, semántica de Kitchen y lineage de J1/SQL14/SQL15.
2. Definir epoch/release de quiescence que incluya todos los procesos escritores; raíz owner CAS no sustituye este acuerdo. Registrar eventuales `-wal/-shm/-journal` sin escribir en observador.
3. Fixture de writer interproceso que modifica una DB source o target entre las dos capturas; debe producir **NO-GO** verificable, aunque cada captura individual pase `quick_check`. Exigir cierre/revocación y restart/ABA.
4. Si se ensaya backup SQLite, escribir EXCLUSIVAMENTE fuera de root observado y caracterizar pérdida de coherencia inter-DB. Si quiescence no es verificable o los contratos de lineage divergen: **FAIL CLOSED**.
5. Antes de READY nuevo, fijar rutas exactas para unidad TEST_ONLY; un workflow/prueba nunca constituye acceso al owner. Solo tras prueba y nueva auditoría B5 específica se evaluará una lectura owner DEV.

## B5 — decisión adversarial
**NO-GO** para B6 de Maintenance/reader owner y para B7 global; no hay prueba de quiescence interprocesal completa ni captura atómica source-target WAL. NO READY ni permiso global, ni reapertura C4J1. Se permite únicamente investigación READ_ONLY y preparación de próxima subunidad TEST_ONLY con sus propias B1–B5/guard/READY. Rechazar sidecars creados por readonly, material -journal, aliases/symlinks/hardlinks, ABA, hashes mutados, rollback inconcluso, host revocado, fuente/target incompatible, lock por otro proceso, cross-store desfasado. No SQL16 ACTIVE, PRE/POST, Apply, pagos, stock, V2 productiva, Auto/Noche ni main/V4.4.
