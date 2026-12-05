# S4 continuidad · reparar OOM de CI G4 sin abrir W10
Unidad S4_PRE_W10_SEARCH_G4_CI_OOM_DEV; base d253362625ee0fbc5f4dc64eff405a6cf970f71d; DEV CI_ONLY; no READY en este documento.

## B1 — Evidencia por SHA y reproducción
G4 47478579051, 47482510734 y 47485127594 fallan en `Compile DEV five-owner Search host and run directed JVM regression` con Kotlin JVM backend `OutOfMemoryError / GC overhead limit exceeded` (log 47485127594, 05:47 UTC). No se ejecutaron los cinco suites; ningún JUnit de dominio PASS o FAIL. En d253362625ee0fbc5f4dc64eff405a6cf970f71d, guardia 47485127500, M1/M2 47485127478, W05 Radar API35 47485127488 y S3 integrada 47485127545 verdes. La app compila por otras rutas; se acota al proceso/recursos de G4, no se atribuye al diseño Radar.
## B2 — Reutilización
Conservar exactamente :app:compileV2CoreDevKotlin, cinco clases tests, recogida de XML y assertions de G4. V4.4 no tiene esta configuración comparable; usar el patrón exitoso W01/W05 de Gradle con compilador Kotlin in-process, un worker, heap explícito. No reabrir S3 ni recertificar W09.
## B3 — Alternativas y referencia primaria
Kotlin Gradle compilation (https://kotlinlang.org/docs/gradle-compilation-and-caches.html) y Gradle build JVM (https://docs.gradle.org/current/userguide/config_gradle.html): USAR estrategia in-process, reducir workers de 2 a 1 y heap JVM explícito/limitado similar a W05 dirigido. DESCARTAR reintentar sin datos tras tres OOM; no cambiar dependencias, suite, timeouts, producto, runner pago o guardar secretos. Si el compilador todavía da OOM, medir proceso exacto y separar fases sólo como delta autorizado, no saltar pruebas.
## B4 — Rutas y puerta
Únicamente `.github/workflows/faro-v5-g4-federation-directed.yml`. Añadir su ruta literal al trigger push para disparar validación del delta de workflow sin tocar código. Mantener misma rama, permisos y guardia; reusar eventos existentes. READY independiente exact1 tras guardia. B7 debe descargar y verificar los XML originales de las cinco clases, SHA y oportuna guardia. No cuenta como inicio funcional W10.
## B5 — Negativas
No suprimir jobs, tests ni checks; sólo memoria, concurrencia y trigger de la propia ruta en DEV. No cambios a auth, owner, V2/SQL16, pagos/stock/Auto/Noche, H4, main o V4.4. GO únicamente exact1; W09 E sigue pendiente.
