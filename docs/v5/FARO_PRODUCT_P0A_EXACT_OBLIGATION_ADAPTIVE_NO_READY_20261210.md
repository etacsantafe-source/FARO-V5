# P0-A · Detalle de una obligación en Finanzas ProductFirst DEV · NO READY

## B1 · Estado V5
Base `0d122790b16062d4853d8bf9d3c0a086dcf23878`, guardia 48660812392 SUCCESS; B/C/D mantienen sus B7 acotados. P0-03B (CI 48389315465) demuestra las cuatro ventanas, la cuenta explícita y la denegación de IDs/importes sin cuenta; no demuestra abrir una obligación. W08 emite compromisos con `account=null` porque `finance_plan_item` y `finance_schedule` no declaran cuenta de financiación. El calendario Finance9 sí devuelve identidad, período efectivo, vencimiento, pagado y estado por moneda, pero no prueba la cuenta. No reutilizar un pago histórico como imputación de una cuota futura.

## B2 · Delta V5
Conservar intactos los hosts y la copia certificada P003A/P003B, el ticket previo de cuenta/ventana y el límite de W09. Reusar el calendario y el cálculo canónico de estado V5, la verificación de enrolamiento de Producto Primero y la navegación local. El nuevo detalle no entra en el cálculo del saldo ni muta el gráfico; no requiere V4.4 ni migración.

## B3 · Alternativas proporcionales
Descartadas la inferencia por moneda/cuenta única/pago y la supresión del filtro cuando la cuenta es nula. No abrir calendario multicuenta ni agregar una columna/contrato productivo para este alcance. Elegida una imagen **DEV separada e inmutable de Finanzas**, cuyo productor de prueba declara explícitamente pares de obligación manual/cuenta y el período en el manifiesto de la copia. Ese manifiesto va empaquetado con el sello y hash del bundle; el Publisher lo valida al instalar y lo vincula al pin en el testigo de instalación. El fixture no es autorización: sólo una acción de lectura actual en Finanzas admite esa cuenta/moneda/ventana. Antes de ofrecer ID o detalle, comprobar los bytes de Reality (incluidos sidecars sellados o su ausencia), con la misma custodia, sello y pin, contrastar el par con el ítem y la cuenta reales y revalidar al salir. Si no puede implementarse sin ampliar la autoridad vigente, STOP; una vista «sin cuenta asignada» sería otro alcance. Reutilizar las referencias SQLite/Android del B3 P003B (sin repetir investigación estable).

## B4 · Alcance literal para aprobación
Unidad candidata `S4_PRODUCT_FIRST_F2_P0A_EXACT_OBLIGATION_DETAIL_DEV`, **10 rutas**, únicamente ProductFirst DEV sintético y lectura:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
3. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
4. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityFinance9CommitmentWriter.kt`
5. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
6. `v5/maintenance/build.gradle.kts`
7. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceSyntheticRead.kt`
8. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt`
9. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P0AExactObligationAndroidTest.kt`
10. `.github/workflows/faro-v5-product-first-p0a-exact-obligation-android.yml`

- Abrir cuenta → elegir ventana → solicitar obligaciones de prueba de esa cuenta → abrir un ítem exacto por ID, no por su título. El primer gesto autoriza sólo esta consulta DEV; el toque de detalle no acepta un ID al margen de esa consulta vigente. Mostrar fecha/estado, cuenta, moneda y monto ya verificados. El TTL, el foco, el destino, la selección de cuenta/ventana, el cierre de sesión y la autenticidad del origen gobiernan tanto fila como detalle. No guardar resultados en Chat ni restaurarlos al volver.
- Entrada sellada y cerrada al nuevo root/operación/generación/puntero/manifest/alias. Conservar los roots P003A/P003B y los de Apply. El owner valida par declarado e identidad de cuenta en la misma observación de lectura de SQLite; `RealityFinance9CommitmentWriter.kt` sólo recibe un selector de consulta exacto interno, sin modificar comandos, esquema ni política ni ensanchar el lector previo. La salida es un solo DTO acotado, no una conexión, un calendario bruto ni autoridad durable.
- Fixture con obligación asignada ARS en ventana actual y M+36, una obligación no asignada de la misma moneda y escenario de ventana o cuenta sin filas atribuibles. Fecha del fixture documentada/controlada; distinguir «vence hoy» de vencida. No sembrar pagos para acreditar el vínculo.

## B5 · Riesgo y aceptación
R3 por aislamiento SQL16 y cuenta de Finanzas, aun sin Apply. Negativas: manifiesto o bytes adulterados, root/sello/pin/generación/epoch ajenos, ID equivocado/inexistente/no asignado, otra cuenta/moneda/período, revocación durante consulta o con detalle visible, navegación y foco real, sin datos vs sin acceso. Verificar una obligación vencida en fixture a fecha controlada, M+36, fila y detalle por identidad/fecha, conservación del gráfico y cero escrituras/receipts o salidas a Chat. Si información incompleta, fallar cerrado, sin inventar un saldo o «sin obligaciones». CI exacta JVM/Android API35 a 200% y offline; XML originales y hashes de APK y archivos, regresiones sólo del calendario o admisión afectados. No CI física/G15, W11, datos reales, pagos, producción, main/V4.4 ni Auto/Noche. Antes de B6: aprobación explícita de estas diez rutas, guardia documental, READY separado, preflight y CAS. E espera A; P0 no está listo para la auditoría independiente.
