# FARO P2 / S1B — identidad física del puntero en el epoch DEV

## B7 — PASS acotado Linux/JDK21

SHA código `2755caa2546de85b32a22f78aaceb32a5c11b7c0`, READY exact5 `0cdf8413e8d3b93770a667fbc9595207d62a982a`, guard READY 47122904657 SUCCESS. Guardia de código 47123117101 SUCCESS. CI dirigida 47123117880, job 144312114924 SUCCESS, artifact original 15731537849, ZIP SHA256 `1b870638abadcec630db088adf571a1fd06a8395581c2ec6600ae9d089c47e01`. XML leídos desde el ZIP descargado, 40/40, cero fallos, errores u omitidos:
- `Sql16DevExistingRecordSnapshotT2Test`: 14, SHA256 `8a93fe503afff6e8dbd233b4143fe2bd46ddeb452d0a7ac1bd3c51ce867e720b`
- `Sql16DevOwnerOperationPhaseBindingT2Test`: 12, SHA256 `a0497f6148790382b3d5e9f2ffbcedbe50246d593421e700f9ad65bba72fca14`
- `Sql16DevTypedCoreRecordsT2Test`: 14, SHA256 `2ec10ff794ef37726b1c90c553b3939bc41aa16c652a2a809e28721fdb057b6e`

Pruebas nuevas: reemplazo del archivo seleccionado por copia con mismos bytes/atributos y reemplazo del directorio active conservando el inode del puntero. Probaron rechazo y que una observación inválida no se rearma al restaurar el original; un epoch nuevo sí funciona. Regresiones: 8 G2 (incluido ABA de secuencia), 2 integración G5 (diez SQLite/Cocina/WAL y prohibición de stage post-escritura), 28 de lectura de registros y codecs. No se cambiaron los cinco almacenes ni datos.
El workflow histórico B3B1A de ruta 47123117237 rechazó en su preflight el permiso distinto y no ejecutó pruebas. Sus 14 pruebas reales sí pasaron bajo la CI P2 exacta. No se tocó ese workflow ni se interpretó como un fallo del código probado.

### Continuidad P2
El snapshot ya liga full pointer a inode/mtime del registro y claves SDS de bootstrap/active. No publica pointer ni abre SQL16 ACTIVE. Permiso exact5 consumido; nueva unidad requiere B5/guard/READY.
El siguiente paquete es **CAS exacto con frontera de escritura DEV**, no la reapertura de P1. En este SHA siguen las dos publicaciones de bootstrap y las rutas de switch/rollback/recover por ID en el publicador legado, sin exclusión común de su escritura. C4J1 ya usa FileDevRootLease compartido; no migrar por duplicación. P1 G3/H3 sella copia de datos, no un bootstrap activable. Antes de B6 mutante, decidir explícitamente entre convergencia de los escritores existentes bajo la misma autoridad y un root DEV separado y protegido antes de su bootstrap. En ambos casos: demostrar exclusión del writer legado incluso en arranque/recovery, publicación durable no-replace y reapertura tras crash sin permiso para borrar originales. SecureDirectoryStream, FileLock advisory y fsync de una ruta no aseguran por sí solos estos requisitos. S1C–S1E pendientes; P2 global NO-GO.
