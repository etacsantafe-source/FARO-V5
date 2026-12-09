# FARO V5 · P0-01B · RED_FIX 2: shell del emulador

## B7 — RED_FIX, no aceptación Android

SHA `73bce1c2db20d065b09128a06f0c49923085ac9b`; guardia 48215915781 SUCCESS. CI dirigida 48215915694 / job 148003559942 FAILURE. Compilar app/runner y el paso JVM de ocho casos terminaron SUCCESS; el artefacto 16243308509 contiene los originales JVM. Android NOT_RUN.

El action ejecutó `cd v5` en un shell y `./gradlew` en otro; el log muestra `./gradlew: not found`. Su [parser v2](https://raw.githubusercontent.com/ReactiveCircus/android-emulator-runner/v2/src/script-parser.ts) separa cada línea de `script`. No se trata de un fallo Kotlin.

Delta único: materializar el mismo guion en el directorio temporal del runner y pasarlo como un solo comando Bash. Validar `bash -n` y conservar las aserciones originales de package, emulador API35, conteos, IDs y PID. Hacer explícitas las salidas no cero ante un proceso que no se detiene o instrumentación fallida. No cambiar Kotlin, pruebas, manifiesto ni el G15. Mantener alcance original, siete rutas acumuladas, siguiente READY limitado exclusivamente al workflow.
