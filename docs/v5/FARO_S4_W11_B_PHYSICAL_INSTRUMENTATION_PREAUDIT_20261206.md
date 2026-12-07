# FARO V5 · W11-B — Instrumentación física segura · B1–B5 preauditoría

**Unidad:** `S4_W11_B_PHYSICAL_INSTRUMENTATION_DEV`. **Fecha:** 2026-12-06. **Estado:** PREAUDIT_RECORDED / **NO_READY_B6**. No hay permiso para modificar código, no existe APK física de instrumentación aprobada ni se declara aceptación W11-B.

**Fuentes:** HEAD base `1c87ac77f62a34a70d429862e987017540e56796`; `AGENTS.md`, `docs/v5/FARO_S4_W11_A_READY_FOR_G15_B7_AND_DELIVERY_20261206.md`, `v5/app/build.gradle.kts`, `S4W10IntegratedSyntheticReviewAndroidTest.kt`, `S4W11CompanionDeliveryAndroidTest.kt`, workflow W11-A4. Fuentes externas: [AOSP instrumentation target](https://source.android.com/docs/core/tests/development/instr-app-e2e), [UI Automator](https://developer.android.com/training/testing/other-components/ui-automator), [Android signing](https://developer.android.com/studio/publish/app-signing), [Instrumentation UiAutomation](https://developer.android.com/reference/android/app/Instrumentation).

## B1 — Evidencia y bloqueo concreto

W11-A Android API35 en emulador certificó 4/4 casos exactos de APK `55b709fab258bf6c480d85e4d9ccea261023c289b096c7eaf0e8af01767e3511`, paquete `ar.com.faro.alpha.w11g15dev`, firma DEV SHA256 `83290a03c981d7c82782d3d118931610e3ef42d045b7a105644f264d96afeb8b`. El build `-PfaroW11G15Companion=true -PfaroW05AndroidTest=true` compila un runner companion, pero la entrega CI subió **sólo la APK de aplicación**, no la APK androidTest. Se creó firmada con clave debug del runner de esa CI; no hay evidencia de custodia de clave para firmar posteriormente.

Android exige coincidencia del certificado entre el APK instrumentador y el APK que instrumenta. **NO intentar instalar un androidTest recién firmado sobre la W11 instalada** ni reemplazar/re-firmar la APK existente. Esta diferencia se verifica con el certificado/canonical signer; un APK de pruebas de otro runner no puede darse por compatible. `connectedV2CoreDevAndroidTest` de CI **no es un procedimiento físico seguro**: en CI se deshabilitan Wi-Fi/datos, se habilita modo avión, se fija `font_scale=2.0` y se usa un emulador desechable. El test heredado exige API35, font>=1.9 y modo avión=1. Estas condiciones no se deben imponer al teléfono personal.

Evidencia G15 de la conversación: diagnóstico 5 PASS y permiso INTERNET no verificado por dumpsys; Radar sin permiso 0/6 PASS automatizado, lectura Finanzas 2/6 visual, revocación 0/6 visual. Finanzas Review aprobada visualmente, resultado de Apply/recibo **INCIERTO**, sin segunda aplicación. ADB UI no expuso todos los botones nativos en `uiautomator dump`; reescribir selectores no sustituye instrumentación.

## B2 — Reutilización y V4.4

Reutilizar `S4W10IntegratedSyntheticReviewAndroidTest` **sólo como fuente de invariantes y helpers**, no ejecutar sin cambios en G15: cuatro owners (Cocina, Objetivos, Asuntos, Finanzas), recibos distintos, no duplicación, persistencia, exclusión y Recovery. Reutilizar W11-A `S4W11CompanionDeliveryAndroidTest` para verificar hash de la APK candidata en el mismo proceso. La V4.4 es referencia de AtomicApply, PREPARED/COMMITTED, recibos e idempotencia: su código no se modifica ni se importa a un dispositivo. La firma de instrumentación, pruebas UI y política del teléfono no tienen precedente V4.4 material: no simular comparación funcional donde no aplica.

## B3 — Alternativas investigadas

A. **Instrumentar la APK ya instalada con un APK de otra firma:** DESCARTAR/NO-GO. La restricción de firma está documentada en AOSP y hay test CTS de rechazo de firma distinta. No se cuenta con clave privada del runner de CI y no se la debe extraer/publicar.

B. **Reusar ADB + uiautomator dump + coordenadas para todos los Apply:** DESCARTAR como certificación integral. Hay botones Compose y controles Android View invisibles/incompletos en accesibilidad ADB real; riesgo de tap incorrecto y doble Apply. Conservar sólo inventario/lecturas/screenshot fail-closed.

C. **Nuevo par aplicación DEV + test APK en UID/paquete nuevos, compilados y firmados conjuntamente por una sola CI:** ADAPTAR / decisión principal. Ejecutar suite de prueba sobre **sandbox sintético nuevo**, conservar sin cambios el original W11 y las demás FARO; comprobar antes/después inventario, permisos y hashes. No presentar prueba del nuevo par como aprobación del binario exacto viejo.

D. **UI Automator externo que interactúe con otra app sin inyectarse en su proceso:** REFERENCIA para flujos superficiales de sólo lectura y foco/teclado; por sí solo no certifica receipts, invariantes de owner ni bases privadas. Android `UiAutomation.injectInputEvent` puede interactuar con otras apps, pero sus evidencias no sustituyen inspección interna.

## B4 — Diseño mínimo y alcance de implementación B6 propuesto (NO AUTORIZADO)

Un nuevo flag Gradle exclusivamente de pruebas físicas, por ejemplo `faroW11G15PhysicalCompanion`, generará **un package ID nuevo** (propuesto `ar.com.faro.alpha.w11physicaldev`) y su `*.test` en el **mismo job de CI y mismo firmante efímero**. Prohibido usar `ar.com.faro.alpha.w11g15dev` como target de un runner recién firmado. Verificar ambos certificados y package IDs con `apksigner` y `aapt`, SHA256 de ambos, ABI y manifiestos. CI primero probará emulador API35 con modo sandbox, sin basarse en alteraciones de ajustes del usuario.

Rutas candidatas **exactas, máximo cuatro funcionales**:
1. `v5/app/build.gradle.kts` (flag de package/suite excluyente, sin shipping).
2. `v5/app/src/w11PhysicalAndroidTest/kotlin/ar/com/faro/v5/app/S4W11G15PhysicalSafeTest.kt` (nueva suite).
3. `.github/workflows/faro-v5-w11-b-physical-companion.yml` (build/release par app+test y XML originales).
4. `scripts/v5/w11_g15_physical_runner.py` (orquestador ADB **fail-closed**, JSON + ZIP + aviso).

No agregar permisos de red ni componentes al APK principal de pruebas. Contrato del runner:
- Preflight ADB **exactamente un Moto G15** API35, batería suficiente/cargando, sin otras tareas abiertas, inventario y SHA/versión W11 original conservados.
- Estado de arranque aislado sin datos reales. No instalar hasta aprobación física explícita del usuario. Luego verificar APK y test APK del mismo par CI, misma firma, rutas y propiedad de sus datos.
- Suite **por fases** con JUnit/XML y estados PASS/FAIL/INCONCLUSO: (1) copia/denegación y ACL, (2) cuatro Review→Approve→Apply sintéticos **una sola vez cada uno, únicamente después de comprobar sandbox nuevo sin receipts ni intentos desconocidos**, (3) recibos y no duplicados, (4) cierre/reinicio sólo del paquete nuevo, recibos idénticos sin reaplicar, (5) foco, Home, pantalla dividida, rotación, teclado y fuente actual sin modificar ajustes globales, (6) aislamiento antes/después.
- Reanudar o recuperar resultado incierto **sólo por consulta/reconciliación de recibos, jamás segundo Apply**; un fallo deja FAIL/STOP y evidencias, no repite desde cero.
- TalkBack hablado sigue MANUAL; tamaño 200% es aparte y sólo si el usuario lo elige, sin mutar `settings system font_scale` de forma automática.
- Notificación al finalizar por Termux:API/ADB y entrega JSON + ZIP; ningún envío a GitHub de datos privados del G15.

## B5 — Auditoría adversarial / gates STOP

**NO-GO** si: firma no coincidente entre nuevo par; intento de instalar, actualizar, borrar, limpiar o instrumentar `ar.com.faro.alpha.w11g15dev`; uso de `adb uninstall`, `pm clear`, `install -r`, `settings put` o comandos de conectividad global; batería insuficiente; aparece un receipt/COMMITTED o Apply incierto antes de iniciar; un test reintenta Apply tras desconexión; falta evidencia original XML; cambios de UID/permisos externos; el paquete nuevo comparte provider/root con otra FARO; red o datos no sintéticos; Android test no restaura orientación solo de su Activity; tester lee un recibo de otro owner; intento de producción, compras, stock real, V2 o Auto/Noche.

**Salida de esta preauditoría:** documentación PREAUDIT_RECORDED, sin B6, sin permiso READY, sin test APK listo. Para B6 se requiere revisión adversarial independiente, guard documental SUCCESS, permiso nuevo de rutas literales, writer CAS, build CI con suite G15-safe y B7 por SHA/XML original. El usuario sólo tendrá que ejecutar una campaña física **cuando exista un par certificado y se autorice instalarlo**, manteniendo la W11 actual intacta.
