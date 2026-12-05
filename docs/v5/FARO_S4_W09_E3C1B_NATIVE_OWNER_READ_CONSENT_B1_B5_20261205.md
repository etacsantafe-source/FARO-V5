# W09 E3C1B · Decisiones nativas de lectura separadas · DEV
Unidad S4_W09_E3C1B_NATIVE_OWNER_READ_CONSENT_DEV. Base C1A b38528365d2c6975c86ad4903a25489639aa2d04, CI 47500999062 y original 15924119657 B7 TEST_ONLY. No es READY y no monta un bridge público de backend ni redirige la app productiva.

## B1 — Delta
La raíz SQL16 DEV y los observadores E3A/B/C0 son compatibles; la autoridad de Android no se obtiene con sólo conocer una ruta, package/UID, un ticket de Cocina, o el fixture de C1A. W04-F3 usa un issuer real de botones separado por Household/Evidence, pero está confinado al sandbox de W04. W01/E1A conserva el préstamo y selección dentro de su propio actor. E3C1B crea la admisión nativa que falta para una raíz única, sin copiar ni cruzar ambos packages.

## B2 — Reutilizar autoridad primaria
`FaroV5AndroidSandboxPrincipal` + el AndroidPlatformSandboxFactsReader real y puntero completo de la raíz privada; no sustituir por callback de identidad entregado por Intent, modelo o renderer. Validar raíz canónica directa debajo de noBackupFilesDir y app v2CoreDev debuggable, UID actual, V2 productiva OFF; `currentEvidenceOrNull` no otorga datos. Reusar patrón de W04 de botones adjuntos, visibles y de la Activity verificada con gesto nativo; mover root identifiers de otro package rechazado.

## B3 — Decisión
AOSP Android app sandbox y lifecycle oficiales, ya usados al aceptar C1A. Separar tres decisiones de lectura con referencia exacta (cuenta+moneda, necesidad OPEN, producto Evidence2); no generar automáticamente desde el inicio de la Activity ni desde los descriptores de Cocina. Decisión corta y efímera, no guardada, sin payload fuera del owner. Pulsar otro control o consultar un scope equivocado no autentica nada. En esta fase **no exponer métodos de consulta del backend a la app**: los botones y pruebas del scope sólo gestionan consentimiento bajo su host técnico; incorporar el puente y verificación de dueño real provoca un delta propio. No confundir aprobación de un botón con permisos locales SQL ni con identidad humana productiva.

## B4 — Rutas exactas
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16NativeRadarReadConsent.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W09Sql16OwnerBatchAndroidTest.kt
- .github/workflows/faro-v5-w09-e3c1b-native-radar-read-consent-android.yml

Implementar sesión interna del host verificado con objeto técnico exacto y pin/lifecycle. Bind único para tres controles nativos diferentes, una decisión por objeto y host epoch. Al pausar, cambiar de pin o identidad, revocar irreversiblemente y limpiar callbacks. Ningún dato Sense/Finance/Evidence va al shell: observable test-only permiso (no dato). Probar en Android API35 al 200% con fixture aislado real de C1A y botones de prueba auténticamente adjuntos una vez, call trace demuestra independencia antes/durante/después, revocación en pausa y nueva Activity sin regrant. Sin certificar UI W09 global ni APK W11. Workflow solo método nuevo, XML original.

## B5 — Puerta
GO para este componente interno y su Android API35, sólo cuando C1A previamente verificado, guardia B5 SUCCESS y READY exact3. No nuevos permisos de escritura, no cambian app-id, manifest, read storage bootstrap, dueño de Reality ni namespace DEV. No añadir Balance/Precio al shell por esta unidad; una autorización en modo DEV técnico no basta para W09 Global, W10/W11 o producción.
