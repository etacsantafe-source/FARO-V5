# FARO V5 · P1 G1B1 · frontera nativa de statements SQLite DEV

Fuente `dd914d47eb7830d939c5156aeef68f6e94c9dd0e`. Unidad propuesta `S4_W05_A3_P1_G1B1_TRACKED_SQLITE_CONNECTION_DEV`. Continuación del diferencial de cierre físico. Sin READY hasta guardia documental verde.

## B1 — Diferencial y alcance
La reproducción nativa ya registrada mostró que SQLite 2.7.1 deja abierto el descriptor tras `sqlite3_close_v2` si queda un statement; el close Kotlin llama a `nativeClose` después de marcar `isClosed`. Se corroboraron los fuentes JVM/Android 2.7.1 de `BundledSQLiteConnection` y `BundledSQLiteStatement`: las interfaces públicas `SQLiteConnection` y `SQLiteStatement` no exponen handles BLOB, backup ni carga de extensiones. Los stores sólo necesitan esas dos interfaces. `BundledSQLiteDriver` no usa pool. La prueba anterior establece el fallo a evitar, sin volver a contar su B7.

Rutas que importan para la integración posterior:
- `openValidatedV2` y variantes del grafo pasan por preflight `ActiveSqlitePreflight` o `StagedSqlitePreflight` antes de construir el conjunto. Key, symlinks, flags `READONLY|NOFOLLOW` y, sólo en stage sellada, URI `immutable=1` se conservan. Ambos probes abren conexiones independientes con `.use`. `ExistingGenerationFormatReader` inspecciona archivos y descriptor, sin SQLite.
- En `FaroV5GenerationStoreGraph`, la rama activa ejecuta un health SQL específico de Reality10/12/13 o una instancia transitoria de Reality14/15. El verificador SQL16 dry-run también abre una Reality transitoria. El `verifyHealthy` normal usa las conexiones propias de los stores. Workspace se abre primero y realiza su verificación semántica antes de `openStores`.
- El grafo normal descarta errores de cinco cierres y el de apertura parcial descarta errores del cleanup. Workspace puede cerrar dos veces por catches anidados y marca cerrado antes del driver. Reality/Auxiliary/Workspace pierden errores de limpieza de constructor, ya corregidos para ambos Evidence. Las ramas Reality con flags especializados y Auxiliary Receipt4 tienen openers que no usan el driver por defecto; contar solamente cinco puntos de inyección deja fuera esas ramas.
- Los lectores puntuales `RealityHousehold*RowsPort`, `RealityFinance9SealedReadPort` y `SealedCommercialEvidence2SnapshotReader` también abren SQLite en sus rutas específicas. Una auditoría de cada host debe determinar cuáles pertenecen al lease transferible y cubrirlos o excluir su concurrencia antes de certificación global.

## B2 — Reutilización
Conservar `.use`, monitores de los stores y dependencia SQLite 2.7.1. La primitiva vive en un adaptador JVM de almacenamiento compartible por cuatro módulos de producto; no lleva SQLite a `kernel:contracts`, a `maintenance` ni a `store:generation`. V4.4 no posee contrato reutilizable para este destructor. Referencias contrastadas [SQLite close](https://www.sqlite.org/c3ref/close.html) y [fuentes AndroidX Bundled JVM 2.7.1](https://dl.google.com/dl/android/maven2/androidx/sqlite/sqlite-bundled-jvm/2.7.1/sqlite-bundled-jvm-2.7.1-sources.jar).

## B3 — Alternativas
USAR una única envoltura de `SQLiteConnection` y su statement, con conexión/statement crudos privados. Las fábricas públicas abren exclusivamente Bundled recién creado, sin extensiones y con flags de apertura preservados. Un constructor interno habilita inyección de fallos en tests y no confiere autoridad de host. Un monitor por conexión serializa preparación, contabilización, finalización y close. La envoltura no cambia cómo los owners serializan las operaciones de un statement.

Rechazar un close con statements vivos antes del close nativo y cerrar la admisión de nuevos prepares. El drenaje explícito puede finalizar los statements existentes y reintentar cuando todos finalizaron normalmente. Si una finalización o el cierre nativo lanza, conservar esa incertidumbre sin reintentar el destructor ni certificar en un segundo close. Cerrar dos veces un statement es idempotente y no altera el contador. Ningún cierre espera un callback o toma un gate bajo el monitor.

DESCARTAR un nuevo driver/JNI, comprobar exclusivamente la ausencia de sidecars, usar `/proc` para permiso de host, o dar la misma garantía a un driver arbitrario. La prueba Linux con descriptores corrobora el contrato del Bundled concreto; la condición de operación se deriva de la frontera de recursos, no del sistema de archivos.

## B4 — Paquete funcional y pruebas
Cinco rutas literales para la primitiva DEV y prueba dirigida:
1. `v5/settings.gradle.kts`
2. `v5/store/sqlite/build.gradle.kts`
3. `v5/store/sqlite/src/main/kotlin/ar/com/faro/v5/store/sqlite/TrackedSqliteConnection.kt`
4. `v5/store/sqlite/src/test/kotlin/ar/com/faro/v5/store/sqlite/TrackedSqliteConnectionTest.kt`
5. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-tracked-sqlite.yml`

B7: cinco archivos SQLite reales abiertos y liberados sin handles propios pendientes; intento con statement nativo vivo rechaza antes del destructor, impide nuevos prepares y sólo permite volver a cerrar tras finalizar; doble close no hace underflow ni reintenta el destructor; un prepare rechazado por SQLite no incrementa el recuento; fallo de finalización o de close inyectados siguen impidiendo cierre acreditable ante reintento. Probar serialización prepare vs close bajo timeout, una sola apertura por conexión y cierre con opciones readonly sobre archivo ya materializado. Para observación de descriptores, usar archivos temporales y Linux `/proc/self/fd` sólo en tests. CI Java21, preflight de las cinco rutas sobre HEAD^, `:store:sqlite:test` dirigido al test nuevo y XML original con cero fallas, errores u omitidos. Sin volver a correr B7 de caracterización general.

Después, incorporar primitiva a cinco owners, a probes temporales alcanzables y al grafo. Debe mantener constructor y API legacy, indicar con tipo el cleanup incierto sin tapar la causa primaria, y probar qué resultado consume el host. El host debe conservar referencia fuerte y lease mientras exista incertidumbre, con admisión cerrada y sin segundo FileChannel. Una llamada al close del wrapper aislado no habilita transferencia.

## B5 — Disposición
GO sólo para la primitiva DEV de cinco rutas, con guardia documental y READY separado. La nueva unidad no puede afectar el runtime hasta que un paquete posterior la adopte. NO-GO para cierre transferible del grafo hasta que los propietarios y conexiones temporales relevantes usen la frontera, y para G1B global hasta que Finance9, Household y Android Core DEV prueben exclusión y cierre incierto. G2–G5 y P2–P6 permanecen condicionados. SQL16 ACTIVE, V2 productiva, Apply adicional, pagos, stock real y Auto/Noche OFF.
