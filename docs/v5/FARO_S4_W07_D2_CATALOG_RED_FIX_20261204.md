# W07-D2 RED_FIX capability de SCHEDULE_CREATE · DEV

## B7
RED_FIX, no PASS. Código 9b6cc8f4bf4dd50ea32b18161e554b1c5942a1c0, CI 47444271038 FAILURE, guardia de código 47444270834. Cinco pruebas ejecutadas, cash regresión PASS y cuatro rechazaron submitFinanced antes de mutación en la línea 3277. El catálogo canónico versionado asigna finance.schedule.create a N-027; se había comprobado N-025 (capability de ENTRY_RECORD). Corregir tanto emisor como verificador sin cambiar catálogo, permisos ni condiciones del perfil.

Reparación exacta: `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicAdmission.kt`, `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06CanonicalReview.kt`. No ampliar rutas, controles, alcance ni declarar pruebas no ejecutadas como PASS.
