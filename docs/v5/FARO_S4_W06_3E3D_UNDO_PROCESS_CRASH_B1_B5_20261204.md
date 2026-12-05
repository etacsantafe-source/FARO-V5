# W06-3E3D · Caídas físicas y lock interproceso de Undo DEV
Base funcional f341abd8764f9267a87fd81be94ccf284d5690cc, B7 Workspace/receipt de W06-3E3C en este checkpoint. Este documento no emite READY.

## B1
3E3B verificó un COMMIT atómico en SQLite v17 y 3E3C verifica reconciliación Workspace sin repetir. Un corte por excepción tras COMMIT no equivale a una caída del JVM con handles y WAL vivos. Ya existe patrón de proceso hijo real con halt en W06-3A/3B y exclusión Linux FileLock cooperativa, pero en el Apply original, no en el Undo v17. BundledSQLiteDriver en Factories Stage9/Household16 usa READWRITE|NOFOLLOW sin CREATE; el núcleo de Undo abría por default. Reducir capacidad a un archivo existente comprobado tanto en ejecución como en recovery (query_only sigue vigente).

## B2
Conservar principio V4.4 de receipt durable/UNKNOWN independiente de una confirmación UI. Reusar test fixture genuino de dos ledger y Workspace, worker JVM separado y patrón process-limits de W06-3A/3B sin reeditar la rama V4.4. No simular exclusión interproceso con threads o un testigo de la misma JVM; no adulterar datos para declarar atomicidad.

## B3
Seleccionar fork JVM de pruebas usando runtime classpath Gradle (patrón maintenance), perfil aislado Linux/JDK21 con mismo archivo de lock. Runtime.halt termina antes o después de SQLite COMMIT con su conexión aún abierta. Verificar exit codes, progreso, límite y PID distinto. Elegir un tercer subprocess que intenta FileLock mientras el sujeto conserva el lock, sin segundo Apply. Descartar timeout como aprobación: debe constar rechazo exacto de lock ocupado seguido de adquisición exitosa después del cierre.
Referencias primarias: https://sqlite.org/wal.html y java.nio.channels.FileLock. Esta exclusión sólo cubre participantes del protocolo y filesystem local.

## B4
Rutas exactas:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoTransaction.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoReviewedHost.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoCrashWorker.kt
- v5/store/reality/build.gradle.kts
- .github/workflows/faro-v5-w06-dev-undo-process.yml

Añadir dos hooks internos de fixture: inmediatamente antes del COMMIT y después del retorno de SQL COMMIT pero con la conexión Reality aún abierta, antes de que Workspace observe el recibo. Ajustar apertura del Reality existente sin CREATE implícito: flags explícitos READWRITE|NOFOLLOW, query_only para observación. Usar únicamente datos sintéticos y rutas temporales de prueba, sin secrets ni efecto app. Cada prueba verifica en una raíz DEV separada, dos archivos SQLite reales, WAL, attempt, receipt, cero materialización unilateral y bytes originales intactos. El child no otorga autoridad a runtime, el fixture proporciona dos decisiones independientes.

## B5
GO acotado a tres procesos de prueba dirigidos: (1) halt antes de COMMIT con receipt provisional -> reabrir PREPARED/UNKNOWN y ninguna reversa durable; (2) halt después de COMMIT antes de Workspace -> recuperar ambas reversas y el receipt original del Undo sin reejecución; (3) JVM competidor rechazado por FileLock dentro de la ventana, luego puede tomarlo sólo cuando termina el dueño, sin mutación adicional. No pasar T17 íntegro hasta composición real, autorías independientes y proyecciones/aceptación. W07 permanece BLOCKED.
