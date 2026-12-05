# FARO V5 · W05-A3A1C3 · Replay Cocina autenticado V13→SQL16 (preauditoría)

**Estado:** B1–B5 documentados para revisión; SIN permiso READY, SIN B6, SIN B7. Base: `98fccb63d9c9d23194f21100fe7e1d0104bae6f8` (A3A1C2 B7 PASS; guardia `46201114060` SUCCESS). Unidad candidata: `S4_W05_A3A1C3_V13_SQL16_AUTHENTICATED_KITCHEN_REPLAY_DEV`.

## B1 — Evidencia vigente
- A3A1C0 B7 PASS: `FaroV5Household15V12StagedReplay.restoreAuthenticatedV13Base` reproduce cinco stores SQL15 bajo lease y fija el V13 original, sin resellar el V12; origen `AuthenticatedHousehold13RestoreArchive.openV13Projection`.
- A3A1C1 B7 PASS: SQL16 permite lectura sellada y comparación de stock, Needs y Finance9 con su SQL15 previo; no implica cutover.
- A3A1C2 B7 PASS: `RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen` y `captureTrustedSealedStageSixteen` están implementados, con SQL16 staged, WAL FULL, receipt COMMITTED, igualdad de seis secciones y rollback. CI `46200452673`, XML originales 54/54; guardia `46200452504` SUCCESS.
- `RealityHousehold16StagedFilePort.kt` existe como migrador SQL15→SQL16 STAGED. Sigue faltando la **composición autenticada** de las piezas; no hay prueba de generación→SQL16 con una copia del V13 original, ni ticket SQL16, ni puerta ACTIVE.
- La preauditoría general A3A1C (`FARO_S4_W05_A3_A3A1C_B1_B5_20261128.md`) es antecedente de diseño, no permiso de código; su alcance fue dividido C0/C1/C2/C3 y luego readback/cutover.

## B2 — Reutilización y comparación V4.4/V5
- Reutilizar exclusivamente los contratos V5: pin criptográfico del archivo V13 original, orden SQL15 sellado, migración SQL16 staged, puerto de Cocina tipado y fences del root/owner. No copiar V4.4 ni introducir segundo owner o nuevo backend.
- Encadenar la restauración de cinco stores y luego migrar la réplica inactiva a SQL16 y restaurar las seis secciones Cocina, sin tocar SQL15 ACTIVE ni modificar sus receipts de origen.
- Mantener la verificación de identidad del principal/origen, el puntero y el archivo original en todos los pasos y reintentos.

## B3 — Decisión arquitectónica propuesta
- Componer un replay **sólo STAGED**: abrir V13 original, verificar origen y contenido, reconstruir SQL15 base, validar las cinco proyecciones, migrar staged de SQL15 a SQL16, aplicar las seis secciones en una única transacción de Cocina, y cerrar con lectura sellada SQL16.
- Tras una caída que deja SQL16 staged, nunca volver a abrirlo con el escritor SQL15. Admitir reanudación sólo con el mismo hash del V13 original, el mismo origen y todas las secciones idénticas; cualquier deriva exige STOP sin mutación/selección.
- Nada en C3 puede emitir ticket COMPLETED de prueba, publicar ACTIVE, consumir stock real ni autorizar acciones; los tickets reales y el cutover con reinicio quedan para C4 con permiso separado.
- **Puntos a resolver antes de READY:** propiedad del lease entre replay SQL15 y migración SQL16; encapsulación del pin V13 y snapshot Cocina sin duplicar/adivinar tipos; método de reanudación SQL16 sin reejecutar el base SQL15; lectura de cinco stores y Cocina con el mismo origen/fence; límites de camino real vs fixture sintético.

## B4 — Alcance funcional candidato, aún NO autorizado
Rutas para revalidar contra HEAD después de revisar firmas y dependencias:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplay.kt` (nuevo)
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15V12StagedReplay.kt` (sólo puente mínimo si es imprescindible)
3. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16StagedFilePort.kt`
4. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenRowsPort.kt`
5. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplayTest.kt` (nuevo)
6. `.github/workflows/faro-v5-s4-w05-a3a1c3-v13-kitchen-replay.yml` (nuevo)

El alcance es **candidato**: no publicar READY exact6 hasta constatar que basta. Si hacen falta otras rutas, delta B1–B5 + guardia antes de código. El readback integral del grafo, origen Review/Apply COMMITTED real, promoción SQL16 y APK quedan fuera de C3 y se auditan aparte.

## B5 — Auditoría adversarial obligatoria antes de B6
Diseñar tests con datos y bytes originales:
- T01 replay V13→SQL15→SQL16 con cinco stores exactos + seis secciones Cocina; readback sin sidecars.
- T02 reintento tras migración/commit Cocina idempotente (no reescribir receipts ni consumir stock).
- T03–T05 caída antes de SQL16, después de migración y antes/después de la transacción Cocina; reanudación o STOP seguros.
- T06 certificado erróneo, origen/epoch/fingerprint distinto y cambio ABA de pointer; falla cerrado.
- T07 V13 alterado/otro principal/otra contraseña; no restaurar ni resellar.
- T08 receipt no COMMITTED o faltante; rollback total de las seis tablas.
- T09 stage SQL16 parcial/divergente; rechazo sin sobrescritura.
- T10 lease revocado durante operación; cero promoción y cero cambio en SQL15.
- T11 preservación bytes V13 y cinco stores, recibos y WAL; no sidecars ni target mutable externo.
- T12 negativa a abrir SQL16 ACTIVE mediante ruta SQL15; no publicar ticket falso.
- T13 regresiones dirigidas V12/V13, SQL15/SQL16; XML originales por SHA y protocolo.
- T14 separar fixtures sintéticos para codec/puerto de certificación futura de un Review/Apply COMMITTED **real** (C4).

**Puerta:** 1) revisión de interfaces y permisos de las rutas candidatas; 2) auditoría B1–B5 completa contra HEAD; 3) guardia documental SUCCESS; 4) permiso READY exacto en otro commit documental; 5) B6, CI XML originales y B7. Sin los cuatro primeros NO hay código. V2 productiva, pagos, stock real, Auto/Noche, main, V4.4 y G15 quedan OFF/no tocados.
