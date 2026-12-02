# FARO V5 · P1 G1B1 · Core DEV RED_FIX: @JvmInline TransactionId en fixture

## B1 — Evidencia
- B6 original `8a2e1a0f` scope Core DEV 4 rutas. Primer RED_FIX fixture/workflow `4464436788fbb60f7dc041f5990f4ffe9a2dbd78` sobre READY exact2, guard `46838853077` SUCCESS. CI dirigida `46838853054` **FAILURE** (20/21): XML original del `FaroV5V2CoreDevRootLeaseTest` 9 tests, 1 falla, `FaroV5CoreDevRootLeaseCharacterizationTest` 2/2, `FaroV5V2CoreDevAuthorityTest` 10/10. Artefacto original `15584350079` ZIP SHA256 `dcf70cdd0100590ec01badb69824118daf9d8a649ecc983b5fd3362bf5cd8caa`.
- La excepción real (XML original) es `java.lang.IllegalArgumentException: Can not set java.lang.String field RealityStore.activeTransactionId to ...TransactionId`, en línea 49 del test nuevo. `TransactionId` es una JVM inline value class y su field privado se representa sin boxing como `java.lang.String`. El error ocurre ANTES de ejecutar close; los 20 restantes PASS.
- No hubo lock de lectura durante el intento revisado. El problema es únicamente tipo de dato reflejado, sin evidencia de falla de código productivo.

## B2 — Reutilización
Conservar todos los 4 archivos productivos del B6 original, el workflow exact2 de RED_FIX previo y las suites 9/2/10. No crear wrapper/tipo ni alterar modelo de transacción. Mantener la inyección de marcador SOLO en fixture TEST, sin transacción material REAL.

## B3 — Corrección mínima
Cambiar una única expresión en `FaroV5V2CoreDevRootLeaseTest.kt`: `marker.set(graph.reality, TransactionId("core-dev-g1b1-injected-unverified-close"))` a `marker.set(graph.reality, "core-dev-g1b1-injected-unverified-close")`. El resto del caso cierra fuera de material READ, prueba cierre incierto, cuarentena y lock retenido. Eliminar import TransactionId si ya no se usa. El test no prueba una transacción activa concurrente.

## B4 — Alcance y verificación
Misma unidad `S4_W05_A3_P1_G1B1_CORE_DEV_SHARED_LEASE_CLOSE_DEV`. RED_FIX **exactamente una ruta**: `v5/app/src/testV2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevRootLeaseTest.kt`.
La CI del workflow ya publicado se dispara por cambio a esa ruta; preflight del propio workflow debe admitir un commit RED_FIX de **una ruta** conservando gate contra permiso READY exact1. Si el workflow sigue exigiendo `==2`, NO alterarlo sin ampliar B1–B5/READY: corregir también el workflow con un nuevo exact2 validado, no omitir preflight. Certificar XML 9/2/10, guard SUCCESS; B7 final solo tras evidencia original.

## B5 — Auditoría
**GO condicional para RED_FIX exact2** (test + workflow) por necesidad de actualizar el preflight a la ruta real del commit, o exact1 si no hay cambio en workflow. Preferir **exact2** para asegurar preflight actual. No modificar código productivo, probar fail-closed, permisos y reprocesos. No emitir B7 PASS si no hay XML exitoso.
**NO-GO** global G1B/P1/Household/G2–G5/API35. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real y Auto/Noche OFF.

## B7 — RED_FIX documentado
B7 de intento `44644367` sigue RED_FIX, CI `46838853054` FAIL 20/21 por representación JVM inline del marcador reflejado, no por bloqueo o destructor. Requiere guard documental, READY nuevo y B6 nueva de la MISMA unidad.
