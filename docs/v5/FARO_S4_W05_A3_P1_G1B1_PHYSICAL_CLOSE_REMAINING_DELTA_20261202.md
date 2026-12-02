# FARO V5 · P1 G1B1 — pasos de cierre físico posteriores a liveness

## B1 — Diferencial
El driver 2.7.1 de la variante Android x86_64 también llama a `sqlite3_close_v2` y descarta su retorno. La reproducción Linux del documento anterior demuestra que un statement pendiente conserva el descriptor aunque SQLite devuelva éxito. Una inspección estática de prepare en los módulos owner encontró 37 llamadas en Evidence, 59 en Workspace, 65 en Auxiliary y 251 en Reality. Las 412 llamadas tenían uso inmediato de `.use`. Esto identifica el patrón reutilizable y no certifica que todas hayan finalizado durante un cierre concurrente o que todos los descriptores abiertos en preflight y en constructores hayan cerrado.

## B2 — Reutilización
El patrón de Room `usePrepared` delimita la vida del statement bajo el lock de la conexión. Mantener el patrón .use y los locks vigentes en los cinco owners, con un contrato equivalente de cierre medible y compatibilidad con sus drivers inyectables. Room se usa como referencia, sin incorporar un pool ni una dependencia. [Room ConnectionPoolImpl](https://android.googlesource.com/platform/frameworks/support/+/a0c595686e60bde0cd3649a7cf939bd943363acc/room/room-runtime/src/commonMain/kotlin/androidx/room/coroutines/ConnectionPoolImpl.kt). [SQLite close](https://www.sqlite.org/c3ref/close.html).

## B3 — Alternativas
No usar /proc como autorización del host. Es una observación útil en ensayos Linux. No reemplazar el driver ni montar un segundo canal para verificar exclusión. Considerar seguimiento de statements en la frontera de cada conexión privada y una primitiva común sin dependencia SQLite en contratos. Un módulo SQLite compartido exige revisar el grafo explícito de proyectos y la pureza de generation, que no acepta imports de driver en producción. Conservar estas restricciones.

## B4 — Dependencias y aceptación
Cerrar el inventario de conexiones temporales en preflight y caminos format/health antes de decidir scope de producción. Verificar con el driver real: statement mantenido a través de un intento de cierre, finalización, cinco conexiones cerradas, excepciones y recuperación parcial. Diseñar fallas de inicialización para Web y Commercial, y errores de cleanup para los cinco owners. Sólo después conectar close de Finance9, Household y Android a un resultado verificable y reserva JVM común anterior a FileChannel.open. Un intento incierto retiene lease y revoca nuevas operaciones. Probar contención con otro proceso y otro gate, además de API35 y APK DEV para los hosts.

## B5 — Disposición
NO-GO para afirmar cierre físico o emitir un READY de transferencia con el inventario incompleto. La primitiva de liveness queda separada y no cambia quién posee la raíz. G1B, G2–G5, P2 y P3–P6 dependen de terminar este cierre. SQL16 ACTIVE y demás flags productivos siguen OFF.
