# W09-C · Objetivos autenticados en Radar existente · B1–B5 diferencial
Unidad S4_W09_C_W02_RADAR_FOREGROUND_SURFACES_DEV; baseline 8adaeeae85d6bb57c3f113707ed75634b53d45d2. Alcance local DEV aislado. Este documento no constituye READY.

## B1 — Evidencia y ámbito
W09-A 10/10 (47476423852); W09-B docs/v5/FARO_S4_W09_B_W03_RADAR_FOREGROUND_B7_20261205.md aceptado en las tres superficies W03 con autoridad autenticada. W02 histórico ya certificado: 44450545982, W02-E 47478579099 SUCCESS después del montaje W09-B. `S4W02ObjectiveSessionActions.snapshot()` revalida owner, AndroidSandboxPrincipal, puntero y foreground, bajo la Activity W02 exacta. Su `referenceAuthority` contempla otras autoridades pero NO se usa en Radar. La fuente aquí es solamente el objetivo local en W02.

## B2 — Reutilización y delta
Reusar W09-A, superficies/reactividad W09-B sin tocar W03; V4.4 L09/L10 como referencia de Radar nullable, sin raíz/score/caché/owner nuevo. Reusar snapshot W02 y workflow API35 W02-E. Vencimiento civil de objetivo ACTIVE/PLANNED, omitir pausado/archivado/completado/sin fecha y fechas futuras. Título y revisión canónicos, sin leer montos de Finance ni inferir avances.

## B3 — Investigación primaria
Android Lifecycle y Side-effects in Compose (https://developer.android.com/develop/ui/compose/side-effects) y sandbox AOSP (https://source.android.com/docs/security/app-sandbox): adaptar handle efímero con teardown observado, no IPC, caché persistente, grant Review/Apply ni UI propia. LocalDate Java 21 (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/time/LocalDate.html) como contrato de fecha civil. Reusar comparación de fecha no duración absoluta, con reloj inyectable. No añadir dependencias ni cambiar el dueño W03 certificado.

## B4 — Exact4, diseño y pruebas
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/S4W02ObjectiveSessionActions.kt`
- `v5/app/src/w02ObjectivesDev/kotlin/ar/com/faro/v5/app/FaroV5W02ObjectivesDevActivity.kt`
- `v5/app/src/w02ObjectivesDev/kotlin/ar/com/faro/v5/app/FaroV5W02RadarObjectiveRead.kt`
- `v5/app/src/w02AndroidTest/kotlin/ar/com/faro/v5/app/S4W02ObjectivesAndroidTest.kt`
Handle W02 distinto por consulta, no forma parte de policy Review/Apply/referencias. Escuchar FileActiveGenerationPointer sólo dentro de su propia Activity/pin, retirar al cerrar, invalidar por pausa, expiry o observer y revalidar sello antes/después. Reusar port opcional de las superficies; un objetivo material en Chat/Inicio, cobertura parcial 1 de 6, sin montos ni acceso externo. W02-E acepta caso realmente revisado y registrado por W02, trazabilidad, pausa y sin hallazgo anterior, mantener progreso/corrección/plan/receipts históricamente cubiertos. Chat se prueba en el flujo normal ya existente de revisión, no un ítem Chat inventado.

## B5 — Adversarial
Sin fuentes autorizadas no afirmar calma; mostrar cobertura parcial en W02, y purgar ante cambio ABA, registro no vigente, navegación o revoke. No cambiar app ID, ACL W02, referencias, nuevo owner ni datos externos; no almacenamiento ni Apply. No saltar B7 W09 global antes de W10. GO exact4 sólo con guardia/READY separados; W01/W04/W05/W08 requieren deltas de montajes propios. Prod V2/SQL16, pagos, stock real, Auto/Noche y H4 OFF.
