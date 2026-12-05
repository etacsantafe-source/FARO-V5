# FARO V5 W05-A2E0 — B7 RED_FIX · nullable Kotlin smart cast
Fecha 2026-11-28. Unit `S4_W05_A2E0_SQL15_RESERVATION_CONTINUITY_DEV`.
**Resultado: B7 RED_FIX, NO PASS. B6 no compiló; pruebas funcionales NOT_RUN.**

## B7 — falla observada y evidencia original
- Functional commit exact6: `b23c34bb825c486c4097b8565121ead38361ce30` (padre `a1a68169238b0cb8b1b0b829f716b3d20e22b8c5`), mismo permiso READY exact6 y preflight guard `46179862880` SUCCESS.
- GitHub Actions CI original: `46180594369` [run](https://github.com/etacsantafe-source/FARO-V5/actions/runs/46180594369): **completed / failure**, job `141089030310` `sql15-reservation-dev`, step `Run real SQL15 cutover and reservation/consumption regression tests and isolated APK` failure.
- `:store:reality:compileKotlin` falla por `SMARTCAST_IMPOSSIBLE` en `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold15ReservationApplyPort.kt:86`: el código compara `request.reservationRef != null` y luego usa `valid(request.reservationRef)`. `reservationRef` es propiedad pública en otro módulo; no se puede promover de `String?` a `String` sin copiarla a una variable local estable.
- Log original del job, diagnóstico explícito: "Smart cast to 'String' is impossible, because 'reservationRef' is a public API property declared in different module."
- El build termina en 43 tareas antes de JUnit; **no XML, no APK, no pruebas de esquema/Apply aprobadas**.
- Guardia global de código `46180594309`: **status desconocido/pendiente al registrar este RED_FIX**. No usar como PASS.

## Reparación acotada permitida para esta MISMA unidad
Cambiar **solamente** la ruta del nuevo escritor (ya incluida en las seis rutas exactas):
```kotlin
val reservationRef = request.reservationRef
if ( ... (reservationRef != null && !valid(reservationRef)) || ... ) return false
```
Conservar el rechazo de `null` en RELEASE y la ruta de escritura del tipo correspondiente. NO relajar el null check ni convertir `null` a cadena vacía. Opcionalmente usar `request.reservationRef?.let { !valid(it) } == true` en condición, manteniendo semántica.
NO reescribir B1–B5, RealityStore, Graph ni los hosts si compilan; NO tocar permisos productivos, otros módulos ni `main`.

## Criterio B7 para la siguiente corrección
1. Publicar esta evidencia B7 con blob SHA fijo y guardia documental; registrar `last_code_review.sha=b23c34bb825c486c4097b8565121ead38361ce30`, `result=RED_FIX`, `unit_id=S4_W05_A2E0_SQL15_RESERVATION_CONTINUITY_DEV`, `evidence[path,blob_sha,marker="## B7"]` en permiso READY de la misma unidad antes de nuevo commit funcional.
2. Ejecutar preflight del HEAD documental y writer CAS; un solo commit funcional de reparación con `FARO-UNIT:S4_W05_A2E0_SQL15_RESERVATION_CONTINUITY_DEV`, sin mezclar controles.
3. Recompilar, ejecutar tests JVM/Android y verificar XML y APK originales + guardia del nuevo SHA. Si queda otra falla, RED_FIX de nuevo; no publicar PASS anticipado.
4. Tras PASS completo, marcar permiso BLOCKED, checkpoint durable, writer RELEASED y guardar guardia final. W05 A2E global permanece OPEN.

**Límites invariantes:** SQL15 DEV aislado, stock real/pagos/Auto-Noche/productiva OFF, G15 NOT_RUN. El writer no debe mantenerse mientras corre CI.
