# FARO V5 · P0-01B · RED_FIX 1: memoria del compilador en CI

## B7 — RED_FIX, no aceptación funcional

SHA inicial: `cf74928492d407b03304d28478e593d7d018d334`. Guardia 48215163773 SUCCESS. CI dirigida 48215164074 / job 148001000660 FAILURE.

El paso de 8 casos JVM cayó en `:kernel:contracts:compileKotlin` por `java.lang.OutOfMemoryError: Metaspace`. No produjo resultados JVM ni inició Android; 0 casos evaluados, no PASS.

Delta autorizado dentro de las siete rutas: sólo `.github/workflows/faro-v5-product-first-p001b-coldstart-android.yml`. Dar al paso JVM los mismos límites de memoria que usa el paso Android (heap 4096 MiB, metaspace 1024 MiB) y ajustar su guard local para exigir que este RED_FIX modifique exclusivamente la ruta única declarada. Sin cambios Kotlin, asserts, package, datos o permisos de ejecución. Repetir la CI dirigida completa porque ninguna prueba del paquete llegó a ejecutarse.

Mantener P0-01A certificado por su CI original, W11/G15 intactos, ningún mecanismo externo de pago o Auto/Noche. No declarar B7 PASS sin XML originales y comprobación de reinicio en la CI de corrección.
