# FARO V5 · P1 G1B1 · Finance9 health: no rollback con cierre incierto
Preauditoría **diferencial** sobre `7bf7e22f712bc3642d3cbd7f8519192956e4004e`, no READY automático.

## B1 — Fuente observada y falla de contrato
- `ValidatedGenerationActivation.kt`: en `SWITCHED`, el coordinador captura cualquier `Exception` de `runtime.activateAndVerify` y hace rollback; `hostCanOpen` devuelve `false` ante cualquier excepción. Es correcto para fallas ordinarias, no para `StoreCloseUnverified` que señala conexión SQLite no liberada. Ese error exige NO segundo open ni rollback. En `COMPLETED` sin writes aceptados también captura exceptions; estas rutas necesitan distinguir el mismo tipo sin cambiar tratamiento normal de salud.
- `FaroV5Finance9DevCutoverOwner.checkActive` hace `graph.use { ... }` y cierra legacy, lo que no preserva el fallo irreversible. Cierra el health graph de cinco stores sin usar `closeVerifiedDev`. `FaroV5Finance9DevCutoverRuntime.activate` lo construye en el runtime bajo el `FileDevRootLease` que ya sabe poner en cuarentena.
- B7 previos: primitiva de cuarentena `2a306a1c` XML7, Finance9 mounted `f071a18d` XML10 y grafo five-owner `239b0100` XML57; no repetir ni recrear mecanismos.

## B2 — Reutilización
Usar el error tipado existente `ar.com.faro.v5.kernel.contracts.StoreCloseUnverified` (sin nueva clase de excepción) y el callback `rootLease.quarantineAfterUnverifiedClose`. `maintenance` ya depende de `kernel:contracts`. En la salud temporal del owner, reutilizar `graph.closeVerifiedDev`; no crear otro gate, lock ni canal. Preservar `GenerationActivationResult.RolledBack` para health=false y errores ordinarios que no son close incierto.

## B3 — Semántica segura
- En los catches del coordinador que pueden convertir una excepción a rollback/false/Blocked, `StoreCloseUnverified` se debe propagar sin mutar el pointer, journal ni replay, evitando un rollback automático. Nunca confundir el tipo con cualquier `IllegalStateException`; las demás excepciones conservan la lógica histórica.
- La verificación temporal de Finance9 debe evaluar salud y luego cerrar siempre mediante `closeVerifiedDev()`. Si el cierre es incierto, invocar el callback del propietario ANTES de devolver la falla; conservar la excepción original de close como señal principal y adjuntar el error de salud como suppressed. Nunca hacer `use` legacy en la misma ruta. El callback del runtime retiene lease y causa y revoca admisión; el owner aislado de pruebas mantiene semántica sin introducir autoridad de filesystem.
- El recorrido de activación/cutover sólo se bloquea en el caso tipado. Si no existe incidencia de close, el retorno booleano, journal/rollback elegible, recuperación y progreso normal deben mantenerse.

## B4 — 6 rutas exactas y pruebas
Unidad `S4_W05_A3_P1_G1B1_FINANCE9_HEALTH_CLOSE_QUARANTINE_DEV`.
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/ValidatedGenerationActivation.kt`
2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/ValidatedGenerationActivationT2Test.kt`
3. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevCutoverOwner.kt`
4. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevCutoverRuntime.kt`
5. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevCutoverOwnerTest.kt`
6. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-finance9-health-close.yml`

Preservar 10 tests `ValidatedGenerationActivationT2Test` y 6 `FaroV5Finance9DevCutoverOwnerTest`; añadir 2 en cada suite: health runtime close-incierto no hace rollback tras SWITCHED, host admission close-incierto no swallows; health temporal close-incierto conserva identidad/quarantine callback, health normal cierra una vez sin quarantine. Esperado XML 12/12 + 8/8. Verificar también regresión Finance9 runtime 10/10 si la CI lo permite, contra el mismo SHA. Preflight exacto contra HEAD padre y guard obligatorio.

## B5 — Disposición adversarial
**GO condicional para esta semántica puntual, tras guard documental SUCCESS y READY independiente**. Si se altera rollback histórico ordinario, cambia la semántica de otros hosts o aparecen excepciones no tipadas de destructor, STOP y RED_FIX. El test no podrá afirmar el cierre de todos los callers de Household o Android. **NO-GO global G1B/G2–G5/P1**: no se certifica core, household, selector común, sidecars adicionales, dos procesos ni API35/APK. Main/V4.4 intactos; SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche OFF. No automatizar rehabilitación de un lease en cuarentena.
