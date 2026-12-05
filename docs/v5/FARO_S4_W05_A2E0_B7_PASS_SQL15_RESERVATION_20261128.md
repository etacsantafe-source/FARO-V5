# FARO V5 — W05-A2E0 · B7 PASS SQL15 reserva/liberación DEV
Fecha: 2026-11-28. Repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`.
Unidad `S4_W05_A2E0_SQL15_RESERVATION_CONTINUITY_DEV`. **Estado B7: PASS scoped DEV, no habilitación productiva.**

## B7 — evidencia de código, CI y auditoría
**Commit funcional original:** `b23c34bb825c486c4097b8565121ead38361ce30`, seis rutas exactas autorizadas, padre con permiso READY y guardia de preflight `46180021435` SUCCESS. Su guardia `46180594309` SUCCESS, aunque su primera CI `46180594369` FALLÓ en compilación por Kotlin `SMARTCAST_IMPOSSIBLE` al usar `request.reservationRef` nullable cross-module. **No contar el primer intento como PASS**.

**RED_FIX disciplinado:** `docs/v5/FARO_S4_W05_A2E0_B7_RED_FIX_KOTLIN_SMARTCAST_20261128.md` (blob `9f009d09def830e83ae90bd01dcd6c574ef81786`), permiso misma unidad `8a297b662b1ba1c8ef67ef7c29e7651cdf103981` (B7 RED_FIX), guardia `46180893711` SUCCESS.

**Corrección funcional** `96428c435787d2423b670c6dab36b370397e1a76`: solo `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold15ReservationApplyPort.kt`, copia `request.reservationRef` a `val reservationRef` estable y valida sin smart cast sobre propiedad de otro módulo. No relajó validación ni introdujo esquema nuevo. Guardia de código `46181129320` SUCCESS exact SHA.

### CI final
- Workflow específico `FARO V5 W05-A2E0 SQL15 reservation continuity DEV`, [run 46181129281](https://github.com/etacsantafe-source/FARO-V5/actions/runs/46181129281): **completed / success** para `96428c435787d2423b670c6dab36b370397e1a76`. Job `141090683136` `sql15-reservation-dev`, **todos los pasos SUCCESS**.
- Guardada salida de Gradle: `BUILD SUCCESSFUL in 4m 25s`.
- Analizador de los **XML JUnit originales**: `FARO_A2E0_XML_PASS 19 cases`, **19 únicos, failures=0, errors=0, skipped=0**. Distribución nominal exacta comprobada por el script de la CI (no un contador inventado):
  * `S4W05StockReservation15DevApplyHostTest` **4**: selección SQL15 real y RESERVE/RELEASE tras Undo; consumo real antes de RELEASE; negativas por aprobación/epoch/foreground/pointer ABA/lease; selección forjada sin autoridad.
  * `S4W05StockConsumptionDevApplyHostTest` **5** (regresión SQL15 consumo).
  * `S4W05StockConsumptionUndoDevApplyHostTest` **8** (regresión SQL15 Undo).
  * `S4W05StockReservationGlobalDevAcceptanceTest` **2** (regresión SQL14 reserva).
- `:app:assembleV2CoreDev` SUCCESS. APK aislada `v5/app/build/outputs/apk/v2CoreDev/app-v2CoreDev.apk`, package `ar.com.faro.alpha.v2coredev`; el step de aapt exige launchable activity exacta y ausencia de INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM, RECEIVE_BOOT_COMPLETED y WAKE_LOCK.
- SHA-256 APK original: `7ecb795e84bf27c827544301653215ce6c1e0c0316cf4196d87b935b62291b2f`.
- Artefacto GitHub Actions ID **15277189720**, nombre `a2e0-sql15-reservation-original-xml-apk`, creado en el mismo run, original JUnit XML + APK; digest ZIP reportado por GitHub `sha256:388be18812a74636199ecf72be7bf5a675cbb86523f957f109560940a186d9de`. El contenido del ZIP no se inspeccionó aquí de manera individual: la CI sí analizó los XML originales con Python, y el artifact retiene esos archivos.
- **Android físico Moto G15: NOT_RUN**. No afirmar prueba real o lanzamiento productivo; el workflow corrió JVM y compiló APK DEV, sin emulador instrumentado API35 en esta unidad. La aceptación integral A2E debe conservar la separación entre JVM y dispositivo.

### Invariantes revisados, alcance y limitaciones
- `RealityHousehold15ReservationSqlWriter` escribe las reservas en **tabla SQL14 ya presente en SQL15**, con lectura `RealityHousehold15ConsumptionRowsPort.captureConnection` del mismo propietario; considera consumos/Undo en físico y máximos de revisiones globales, rechaza releasing excesivo, alias principal/SKU/unidad, y constata readback completo. No crea SQL16, FBS2v13, sexta base de datos ni otro owner.
- `RealityStore.kt` tiene `householdStockReservation15WritableDev` distinto de SQL14, consume y Undo; requiere `RealityTransactionScope` del AtomicApply actual, token/fence de SQL15 ACTIVO. `FaroV5GenerationStoreGraph.kt` adquiere lease exclusivo, valida ticket COMPLETED real y full generation pointer, sin modo shipping. El host DEV revisa intención, explicit confirmation, idempotencia y receipt COMMITTED.
- Test nuevo comprueba un **consumo real en SQL15** antes de liberar reserva, además del replay histórico legítimo. Los tests de consumo/Undo siguen certificados previamente y fueron reejecutados en CI final.
- El permiso B6 de A2E0 estaba limitado a seis rutas; primer commit toca exactamente seis, RED_FIX toca una sola de esas seis. No actualizar `main`, V4.4, S2; no activar stock real, pagos, V2 productiva, Auto/Noche ni llamadas externas.
- **No confundir A2E0 PASS con A2E global PASS.** La suite global integradora de inventario 10/7/3→reservar→consumir→deshacer→liberar y presentación todavía requiere nueva unidad exact2, CI propia y B7.

## Salida de B7
**PASS scoped DEV** para `S4_W05_A2E0_SQL15_RESERVATION_CONTINUITY_DEV` en `96428c435787d2423b670c6dab36b370397e1a76`, CI `46181129281` y guardia `46181129320`. Consumir permiso READY → BLOCKED, guardar checkpoint y writer CAS RELEASED, verificar guardia final documental. Próximo: **W05-A2E aceptación global** con su B1–B5 ya preparados y revisados a la luz del delta real, emitir permiso independiente exact2 y ejecutar B6/B7. Sin pagos/productiva.
