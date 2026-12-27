# R3-C4G2A · reparación infraestructura Home notice CI exact1 NO READY
## B1
Fuente edc5c2f3812ed39b2e1add78751655671abeaf1c: CI dirigida52172404293 17/17 originales; histórico Home 52172401530 rojo job161330347011 Java heap space en compilación, rerun mismo SHA job161357434299 GC overhead limit exceeded :surface:compileDebugKotlin. Hubo dos fallos por memoria; STOP reintentos. No XML tests ejecutados; no PASS Home. El mismo problema intermitente apareció en C4G1 y se recuperó mediante retry; ahora es repetido. Los otros 104 runs completaron SUCCESS/SKIPPED, incluyendo 3 reintentos infra recuperados.
## B2
Workflow S3 Home notice usa workers2 y daemon Kotlin por defecto, sin heap explícito, no conserva artefactos; no hay falla de oráculo ni código funcional. C4G2A CI dirigida y reparación W02-C demostraron que workers1, compiler in-process y heap Gradle 4096m (metaspace1024m) permiten compilar misma base. No tocar Gradle global, app, surface, ni omitir controles.
## B3
Referencias técnicas verificadas 27/12: https://kotlinlang.org/docs/compiler-execution-strategy.html (in-process usa JVM de build); https://docs.gradle.org/current/userguide/config_gradle.html (org.gradle.jvmargs controla JVM de Gradle); https://docs.gradle.org/current/userguide/command_line_interface.html (max-workers). Aplicar patrón ya certificado de workflow dirigido, sin nuevo runner o costo.
## B4
Unidad S4_BETA_R3C4G2A_HISTORICAL_HOME_NOTICE_OOM_DEV, única ruta literal:
- .github/workflows/faro-v5-s3-home-notice-directed.yml
Modificar únicamente setup-java cache Gradle, workers1 e in-process con heap4096m, metaspace1024m, timeout proporcional, preservar tareas y 10 selectores y verificación XML/manifest exacta. Subir originales XML (siempre, para rojos también), no fabricar salida. Guardias y preflight intactos.
## B5
Ejecutar workflow Home sobre SHA real CI repair, todos 68 casos originales (11+7+6+7+4+6+1+10+10+6) y single-process/allowBackup false manifest. Verificar ZIP digest, CRC, clases/case únicos, cero errores/fallas/skips. No contar mensaje estático 2/2 anchor como XML nuevo. Si vuelve a fallar diagnosticar y STOP misma causa, no reiniciar histórico completo. No cambios funcionales, no main/G15/producción ni auto/noche. READY separado tras guardia y aprobación humana exact1. C4G2B exact8 necesita aprobación propia tras recuperación.
