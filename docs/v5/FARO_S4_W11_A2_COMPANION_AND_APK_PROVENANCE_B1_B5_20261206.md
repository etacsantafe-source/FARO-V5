# W11-A · Variante coexistente DEV y revalidación del artefacto
Unidad S4_W11_A2_COMPANION_AND_APK_PROVENANCE_DEV. No ejecución física ni cierre W11/S4.

## B1 — Delta y evidencia
Baseline `677e4e2d572e2a371fa089983a215af2bb6cc95a`. B7 anterior sólo APK candidata y relanzamiento API35: código 53dd1107, CI 47600426461, originales 15967262194 y binario 15966777857. SHA APK `6c5576405658cd885de598235cb62147af67f3e779b7d82e89ae2280e830b1a6`. Ambos ZIP se descargaron y verificaron. W09/W10 conservan cierres. El informe físico M5 en docs/v5/FARO_V2_M5_FINAL_B7_BOUNDED_DEV_READY_20261104.md documentó instalación y datos previos en ar.com.faro.alpha.v2coredev. Por Android, mismo ID no puede coexistir aunque firmantes coincidieran; además la firma DEV cambió entre runs, demostrado en B7 anterior. Diego autorizó una variante sólo por colisión. No se consulta ni modifica el teléfono; se protege cualquier instalación previa con ID alternativo de DEV explícito. Prueba de coexistencia sólo emulador.

## B2 — Reutilización y límites
V4.4, main, UI, SQL16, cinco stores, identidad canónica, autenticación, folios, gates W09/W10 y condiciones productivas se conservan. Compartir fuente v2CoreDev vía opt-in de build permite reutilizar launcher offline, transporte no-replace y assets ya auditados. ID actual, versión y variante no cambian sin dicho opt-in. El nuevo ID ar.com.faro.alpha.w11g15dev sólo entra a lógica de arranque y enrolamientos sintéticos W09/W10 vía lista exacta, paquete real, UID actual, sandbox privado/Keystore y condición DEV. No agregarlo a allowlists legacy SQL11/stock/cocina ni desde producción, W01, W02, W03, S3. No modificar raíces, grants, replay fences ni decisiones de Review/Apply. Los tests W10 existentes conservan su ID esperado original por defecto; activar la misma prueba exacta por una clase W11 con ID fijo distinto (delta package + identidad del binario).

## B3 — Investigación externa
[Application ID único](https://developer.android.com/build/configure-app-module), [build variants](https://developer.android.com/build/build-variants), [firma y certificados del APK](https://developer.android.com/tools/apksigner), [almacenamiento específico](https://developer.android.com/training/data-storage/app-specific). No modificar la app existente ni depender de actualización firmada con runner efímero. Distinto ID dentro del mismo usuario Android, no cambio de perfil para complacer el aislamiento. No publicar clave. Dos reconstrucciones comparables sólo con mismo SHA, toolchain, assets/fecha y firmante controlados; variabilidad fuera de esos inputs se consigna, jamás se certifica como bitwise igual sin comparar.

## B4 — Paquete integral exacto
- Opt-in de Gradle dedicado al build v2CoreDev para ID ar.com.faro.alpha.w11g15dev y versión/label identificables, proteger de combinaciones de propiedades para otros IDs. Manifest dinámico únicamente para label permitido y retirada de permiso AndroidX por applicationId; no ampliar exported/bgd/backup/Internet.
- Reusar permiso exacto de app mediante predicado para launcher, SPI de no-replace y enrolamientos sintéticos; no borrar ninguno de los controles existentes de API/UID/debug/productivo/signed folder. W09/W10 se provisionan desde assets y no desde otra instalación.
- API35: verificar firma, manifest, bytes, SHA exactos y ambos IDs/UIDs coexistiendo en emulador; conservar checksum de APK anterior y centinela sintético de su sandbox, y observar que UID nuevo no puede leerlo. Ejecutar una sola aceptación Q en el nuevo ID y binario (es la regresión diferencial requerida por identidad nueva), dos raíces y cuatro recibos separados. No afirmar con este paquete la persistencia frente a muerte de proceso, ventana real, revocación de foco ni A4–A5. Publicar sólo APK app + metadatos/XML/logs, nunca APK de prueba. Asegurar mismo binario que usa instrumentación por SHA en dispositivo, no reinstalación sobre G15.
- Rutas exactas candidatas (10), sin globs:
- `v5/app/build.gradle.kts`
- `v5/app/src/v2CoreDev/AndroidManifest.xml`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5Sql16AndroidNoReplace.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16NativeRadarReadConsent.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W09Sql16SyntheticSetup.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W10ReviewSyntheticSetup.kt`
- `v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W10IntegratedSyntheticReviewAndroidTest.kt`
- `v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W11CompanionDeliveryAndroidTest.kt`
- `.github/workflows/faro-v5-w11-a-companion-delivery-android.yml`

## B5 — Adversarial y GO acotado
GO sólo para rutas exactas anteriores después de guardia documental, permiso READY nuevo, preflight y CAS. Rechazar mezcla de variante ID con otros overrides, wildcard, mismos UID/roots, app que declare INTERNET/sharedUserId o exhiba autoridad cruzada, fixture cargado desde otra instalación, binario instrumentado como entrega, o hash distinto en dispositivo. El centinela no es autorización, sólo test de aislamiento en emulador. No tratar una firma distinta como upgrade seguro; nunca tocar teléfono ni quitar app existente. Cero cambios fuera de DEV aislado. Repetición de build con mismos inputs debe distinguir igualdad real de hashes vs reproducción del procedimiento. No READY_FOR_G15 aún: después de variante y CI propia sigue A3 delta de proceso/foco/recuperación y A4–A5. W11-B y S4 global bloqueados.
