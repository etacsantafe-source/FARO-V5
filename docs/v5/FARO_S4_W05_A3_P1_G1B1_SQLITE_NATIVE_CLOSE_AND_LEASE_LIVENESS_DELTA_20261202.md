# FARO V5 · P1 G1B1 — semántica de cierre nativo y liveness DEV sin ascenso

Base a1d94b3c40020f92966b0b29757bfca18b9e8422, guardia 46817737622 SUCCESS. Reutilizar B7 de caracterización 6/6 y el diferencial de primitivas anterior. Este documento actualiza su disposición sobre el cierre y permite aislar la primitiva de liveness.

## B1 — Evidencia diferencial
AndroidX SQLite Bundled JVM 2.7.1 marca `isClosed` antes de la llamada nativa y no intenta cerrar dos veces. Se verificó el fuente publicado y, en el binario Linux x64 de la misma versión, el cuerpo `nativeConnectionClose` llama a `sqlite3_close_v2` y no propaga su retorno. En una base temporal con ese binario: descriptores 1 antes, retorno 0 al cerrar, descriptores 1 después del cierre con statement pendiente y 0 después de finalizarlo. Por tanto la frontera de transferencia tiene que impedir un statement pendiente; retener una excepción de Kotlin resuelve la pérdida de errores, pero no acredita por sí sola cierre físico.

## B2 — Reutilización y referencias
No hay contrato V4.4 reutilizable de cierre físico de cinco SQLite. Reutilizar FileDevRootLease y el MaterialWriteGate de V5, con misma raíz, inode y estado comprometido. Fuentes consultadas: [driver 2.7.1 fuentes](https://dl.google.com/dl/android/maven2/androidx/sqlite/sqlite-bundled-jvm/2.7.1/sqlite-bundled-jvm-2.7.1-sources.jar), [driver binario](https://dl.google.com/dl/android/maven2/androidx/sqlite/sqlite-bundled-jvm/2.7.1/sqlite-bundled-jvm-2.7.1.jar), [SQLite close](https://www.sqlite.org/c3ref/close.html), [SQLite POSIX](https://sqlite.org/howtocorrupt.html#_posix_advisory_locks_canceled_by_a_separate_thread_doing_close_), [Java 21 FileLock](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html), [Java 21 gate reentrante](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/locks/ReentrantReadWriteLock.html). Adaptar mecanismos de JDK y AndroidX ya presentes sin agregar dependencia o coste.

## B3 — Selección
DESCARTAR llamar al chequeo WRITE actual desde callbacks que tienen READ. USAR segunda entrada con la admisión READ reentrante del gate ya asociado y la misma comprobación interna de identidad, serializando la marca irreversible de compromiso entre lectores. Conservar las entradas WRITE y sus préstamos existentes. No se cambia adquisición, autoridad, dueño, release ni ticket. Para el cierre global, comparar seguimiento de statements privados y verificación por driver estricto; descartar reintentar un close del BundledSQLiteConnection cuando ya marcó isClosed, y descartar efectos sobre WAL como prueba de cierre.

## B4 — Unidad funcional acotada
Scope exacto:
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt`
- `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/FileDevRootLeaseLifecycleTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-lease-liveness.yml`
Pruebas: callback READ anidado termina bajo timeout y comprueba liveness; segundo lector puede comprobar identidad sin quiescence; sustitución del inode detectada por READ, luego sigue comprometido tras restitución y por el camino WRITE previo. Probar rechazo tras close con variante READ. CI JVM dirigida con XML originales, más regresión de préstamo OWNED/BORROWED afectada. Android API35 y APK se reservan para el paquete que monte la primitiva en los hosts.

## B5 — Disposición
GO sólo para liveness de FileDevRootLease con exactamente tres rutas y luego de guardia SUCCESS y READY separado. NO-GO para afirmar cierre físico verificable, transferencia de leases y adopción de hosts hasta resolver la semántica del driver y probar cierre con statements pendientes. Continuar cierre por diferencial de los cinco owners y después Finance9, Household y Android en paquetes coherentes. G2–G5 y P2–P6 conservan dependencias. No activar SQL16 ACTIVE, V2 productiva, pagos, stock real ni Auto/Noche.
