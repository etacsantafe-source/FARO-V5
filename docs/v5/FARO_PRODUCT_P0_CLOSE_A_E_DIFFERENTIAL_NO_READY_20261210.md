# Producto Primero · Cierre técnico P0 A–E · Preauditoría diferencial

Base remota `06b32583b4cde1607336f58cca4f04f95347166d`, guardia 48596485363 SUCCESS, writer inicial RELEASED época 3939. El mandato A–E autoriza la misión, no sustituye aprobación humana de rutas literales ni cambios de contratos de seguridad. Este checkpoint es documental: **NO READY, NO B6, NO CI funcional nueva, NO B7 nueva**. P0 no está listo para auditoría independiente. G15/W11-B y producción excluidos.

## B1 — Evidencia vigente y frontera de aceptación

| Rama | Evidencia reutilizable | Estado del cierre |
|---|---|---|
| G0 · Host separado | ProductFirst aislado, 14/14 API35 | PASS DEV acotado |
| P0-01 · Chat | P0-01A 6/6; B1/B2 selección, borrador y drawer dentro de sus pruebas. CI 48206196989, 48217272849, 48280432687 | PASS de subunidades; reconciliar recorrido completo, no reejecutar por rutina |
| P0-02 · Radar | P0-02A sin fuentes, P0-02B Objetivos 1/6, G5B revocación real. CI 48290749374, 48367024306, 48594592504 | PARCIAL: P0H-T02/T04 de Producto Primero; Asuntos no incluido en T03 de G5B |
| P0-03 · Finanzas lectura | P0-03A (2/2 Android): monedas, huecos, cifras negativas y tabla. P0-03B (2 JVM + 2 Android): ventanas hasta M+36. G5B incluido en la fila anterior. CI 48379654103, 48389315465 | PARCIAL: R03 detalle de obligación exacta; no confundir test geométrico W08 con evidencia de render en este host |
| P0-04 · Finanzas Review/Apply | A/B/C1/C2: Chat seleccionado, Review, raíz separada, presupuesto con recibo. D1A/D1B, D2/D3/D4: alta, egreso, transferencia, entrada desde Chat. CI D2 48546063743 (7 JVM + 2 Android), D3 48554961446 (8 JVM + 2 Android), D4 48571842480 (2 Android) | PARCIAL: ingreso exacto independiente; UNKNOWN en la interfaz |
| G5A/B · Integración | 48452790893 (2/2 Android) offline Chat → Inicio → Finanzas, presupuesto y recibo; 48594592504 (2/2 Android) split auténtico, XML original y raíces estables | PASS acotado a ambos recorridos; E BLOQUEADO por A–D |
| G6 · Física | Fuera de alcance | NOT_RUN en esta misión |

## B2 — Reutilización sin heredar autoridad

- **A:** W08 ya representa obligación, vencimiento y certeza; P0-03B conserva el ticket de cuenta, moneda, período, identidad y foco. `RealityW08ProjectionSources.observe` emite compromisos con `account=null` para ítems y schedules; `RealityStore.snapshotPinnedSql16BoundFinance` elimina cualquier obligación que no esté atribuida a la cuenta elegida. El esquema `RealityFinance9Schema` no vincula cuenta de financiación al ítem ni al schedule. `seedProductFinanceSnapshot` ni siquiera siembra obligaciones. Un enlace a un pago pasado acredita ese asiento, no la cuenta de una cuota futura. W08 de moneda completa no reemplaza la autorización exacta por cuenta de ProductFirst.
- **B:** reutilizar el contrato canónico ENTRY_RECORD y el patrón D2, no el grant/raíz/testigo de D2 ni una pata de D3. Finance sigue siendo el owner. D2 rechaza INCOME por diseño.
- **C:** W09 ya probó cap/dedup y Asunto exacto (CI 47524285698) en otro host. El coordinador compartido ya filtra caducados, ordena y deduplica antes de tomar cuatro. El puerto ProductFirst sólo admite Inicio y el Objetivo sembrado exacto; W09 admite sólo v2coredev y w11g15dev en esa ruta sintética. Reutilizar presentación no equivale a ampliar el gate.
- **D:** D2 JVM ya prueba pérdida de ACK; D4 Android y G5A reabren recibos confirmados. ProductFirst ya ofrece `p004d2-recover`, que lee evidencia COMMITTED y no llama Apply. Falta alcanzar ese estado desde UI con un corte controlado, no crear otro camino de Apply.
- Se conservan las decisiones de producto de V4.4 como antecedente de navegación, sin tocar esa implementación ni copiar datos. Se prioriza lo ya certificado del núcleo V5.

## B3 — Alternativas y decisión

- [SQLite: aislamiento](https://www.sqlite.org/isolation.html) y [commit atómico](https://sqlite.org/atomiccommit.html): mantener el snapshot fijado de la lectura y el journal/recibo de escritura en Reality; no inferir atomicidad entre Reality y Workspace ni reemplazar el reconocimiento explícito allí.
- [Android: eventos de UI](https://developer.android.com/topic/architecture/views/ui-layer/events-views): selección de un ítem en la vista no es una autorización. [Restauración de estado](https://developer.android.com/topic/libraries/architecture/saving-states): no rehidratar grants, importes ni filas protegidas al volver del fondo.
- **A:** preferir una atribución sintética explícita, autenticada y validada por el owner actual de Finanzas, o una vista de obligaciones de moneda con autoridad separada que explicite «sin cuenta asignada». La segunda opción cambia alcance de producto y no es equivalente a abrir desde una cuenta. No inferir por moneda, cuenta única, ID, título, fixture o pago anterior. Ambas alternativas se bloquean hasta revisar qué contrato se admite.
- **B:** preferir un perfil compilado de un solo ingreso fijo, con namespace y raíces propias, sin tocar los contratos anteriores. No parametrizar una ruta genérica ni convertir el perfil EXPENSE en INCOME.
- **C:** preferir fuentes sintéticas de Producto Primero y seleccionar el Asunto por identidad exacta bajo permiso propio. Descartar copiar Common/W09 grants o inyectar cinco señales directamente en UI como si fueran lecturas auténticas.
- **D:** preferir un corte exclusivamente de test, desde la interfaz, en la frontera después de COMMIT/testigo y antes de ACK Workspace. No introducir un hook callable en el APK normal, ni modificar bases con ADB para fabricar estados.

## B4 — Alcance y rutas literales

### D · Primer paquete ejecutable al obtener aprobación exacta (2 rutas)
1. `scripts/v5/test_product_first_p0d_uncertain_apply_android.py`
2. `.github/workflows/faro-v5-product-first-p0d-uncertain-apply-android.yml`

Unidad propuesta `S4_PRODUCT_FIRST_F2_P0D_UNCERTAIN_APPLY_ANDROID_DEV`. Reusar APK ProductFirst DEV debuggable con fixture D2 firmado, no tocar código de app ni otros tests. Sólo emulador API35 descartable, sin INTERNET en la APK, contacto con el depurador local del runner, sin debug remoto ni modificación de variables. [Android Studio: Debug your app](https://developer.android.com/studio/debug), [JDK: jdb](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jdb.html). Interrumpir el proceso que llegó por gestos UI reales a una de dos fronteras de `ReviewedConversationApplyCoordinator.kt` (en la base: línea 134 antes del ejecutor, con PREPARED/APPLYING; línea 173 antes de ObserveCommitted, con COMMITTED y testigo original). Validar la línea, clase, llamada, PID exacto, identidad de intento y estado real antes de aceptar el corte; comprobar la SQLite sintética y WAL en copia de análisis sin modificar el original. Si el depurador no demuestra el punto, NOT_RUN, no matar por tiempo aproximado. Dos instalaciones desechables independientes o dos casos con aislamiento equivalente demostrable. No se agrega ningún hook, permiso ni protocolo de escritura.

### B · Rutas candidatas (14), todavía no habilitables
Definir un solo INCOME ficticio positivo fijado a una cuenta/moneda, no firma, esquema, grants, contratos de seguridad ni perfiles existentes modificados. La adición necesita revisar la admisión cerrada en Reality, dueño de lease y avance de Workspace. Estas rutas acotan el análisis y no son un permiso ni una afirmación de compatibilidad:

1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
2. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/Sql16DevFinanceIncomeAdmission.kt`
3. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
4. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevProductFinanceIncomeHost.kt`
5. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
6. `v5/maintenance/build.gradle.kts`
7. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
8. `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
9. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
10. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceSyntheticRead.kt`
11. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt`
12. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductIncomeReviewControls.kt`
13. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P0BExactIncomeAndroidTest.kt`
14. `.github/workflows/faro-v5-product-first-p0b-exact-income-android.yml`

### A, C y E · Límites antes de fijar rutas funcionales
- A: ninguna ruta se habilita para mostrar ítems hasta resolver atribución auténtica. La presentación puede reutilizar `FaroV5ProductFinanceReadView.kt`, pero un cambio ahí solo no produce un detalle legítimo. Primera decisión: revisar una asociación account/obligation exacta y autenticada, sin reutilizar grants amplios, no abrir endpoint o mutador de pagos.
- C: no fijar rutas funcionales hasta identificar un grant exacto propio para Asuntos y cómo alimentar cinco hechos elegibles en el host sin ampliar la admisión de Objetivos ni usar una fuente ajena.
- E: congelar pruebas nuevas sólo después de A–D; no emitir READY anticipado para una CI global que repetiría evidencia ya válida. La matriz de B1 queda como base, no como PASS integrado.

## B5 — Criterios adversariales antes de promover

- A: caso visible en M+36 con obligación/mes correctos y M0 vencida sin convertir a pagada; diferenciar vacío de no autorizado, rechazar cuenta y moneda ajenas; revocación elimina detalle al perder foco o cambiar selección; digest y ausencia de escrituras. Cualquier vínculo no atribuible se omite, no se muestra por defecto.
- B: sólo un INCOME y saldo/revisión coherentes; un COMMITTED y un receipt original, no segundo efecto, raíces vecinas intactas; rechazo por par cuenta/moneda, revisión, Chat, ticket, efecto EXPENSE bajo perfil B o INCOME bajo D2. Cortes antes/después y dos PIDs; no introducir firma/testigo genérico, permisos por defecto ni acceso al lector de otra raíz.
- C: cinco hechos elegibles distintos, un duplicado y uno vencido; cuatro en orden determinista, cobertura parcial y sin falso «todo bien»; abrir sólo el Asunto seleccionado autorizado; rechazo en otro Asunto, tras perder el foco y en Chat sin permiso propio; feedback no muta Reality.
- D positivo (P0F-W03): un gasto y un receipt COMMITTED antes del acuse; tras reinicio/navegación, sin Apply, verificar recibo con el gesto real y misma identidad; comparar cantidad de asientos, revisión, journal, recibos y raíces acompañantes. Negativo: PREPARED sin efecto ni recibo no se reenvía ni permite nueva mutación; estado incierto/fallo cerrado, no fingir una etiqueta que la UI no emite. Fallo de evidencia de interrupción => NOT_RUN; conservar JUnit, dumps, APK/SHA e intentos rojos originales.
- E: ligar la matriz a SHA, CI y XML originales, con PASS/PARCIAL/BLOQUEADO por criterio; sólo después entregar LISTO PARA AUDITORÍA INDEPENDIENTE. Nunca confundir emulador, TalkBack físico y aceptación humana.

**Continuidad:** priorizar D, independiente de A/B/C y sin autoridad nueva. Exige aprobación de sus dos rutas, luego guardia documental SUCCESS, READY separado, preflight exacto, CAS, B6, CI y B7. Confirmar HEAD y estado antes de escribir. No mantener writer en espera; no activar producción, W11-B/G15, datos reales, pagos, stock, Auto/Noche ni nuevas conexiones de la app.
