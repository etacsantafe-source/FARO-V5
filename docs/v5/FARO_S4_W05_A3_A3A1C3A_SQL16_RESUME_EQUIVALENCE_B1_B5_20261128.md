# FARO V5 · A3A1C3A — admisión de reanudación SQL16 Cocina poblada (DEV)

Unidad: `S4_W05_A3A1C3A_SQL16_KITCHEN_RESUME_EQUIVALENCE_DEV`. Baseline `6614f9acd88064d3964811160f6ef5f582050b11`. **B1–B5 revalidados, documento solamente; todavía NO READY / NO B6 / NO B7.** Subunidad técnica nueva dentro de A3A1C3. No repetir A3A1C0/C1/C2 certificadas.

## B1 — Evidencia actual y brecha real
- `RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen` admite SQL15→16 o 16→16, pero el segundo camino exige `RealityHousehold16KitchenSchema.requireEmptyStage`.
- A3A1C2 (código `a4bee1b4c653f9b784e6aa5b6955c135a982130c`) ya certificó `RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen`, el cual inserta seis secciones en un commit SQLite y revalida igualdad/receipts. Una restauración interrumpida tras ese commit deja SQL16 no vacío: el migrador previo lo rechaza incluso cuando coincide exactamente con el V13 original.
- A3A1C2 CI `46200452673` SUCCESS, XML original 54/54, guardia `46200452504` SUCCESS; B7 documentado, permiso consumido. A3A1C3 preauditoría general `FARO_S4_W05_A3_A3A1C3_V13_SQL16_KITCHEN_REPLAY_B1_B5_20261128.md` con guardia `46201260184` SUCCESS.
- Revisión concreta: `RealityHousehold16KitchenSchemaTest` tiene 21 casos incluyendo reintento por igualdad del puerto de filas; faltan casos que crucen el migrador SQL16 **antes** de dicho puerto.

## B2 — Comparación y reutilización
Conservar intacta la admisión SQL16 vacía histórica y el lector SQL15 estricto; reutilizar el puerto de captura sellado de Cocina con recibos COMMITTED y validación de FKs de A3A1C2. Comparar contra el V5 original, sin copiar V4.4 ni introducir nuevo owner, backup o tickets. Evitar una bandera global para saltar la comprobación de Cocina.

## B3 — Solución acotada
Añadir sobrecarga de `RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen` que reciba las filas **esperadas** de Cocina junto al mismo callback `requireExclusiveStage`. Conserva la firma original y su política `requireEmptyStage` en SQL16 cuando no se proporciona una expectativa explícita. Sólo para SQL16 ya existente, la nueva sobrecarga puede reabrir una etapa poblada si su lectura sellada `RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen` coincide **por valor completo de las seis secciones** con `Household16KitchenBackupRows`; lectura posterior al cierre SQLite, cercada por el callback. No modificar filas para satisfacer la expectativa, ni hacer migración reversa/duplicación de recibos. SQL15→SQL16 sigue instalando el esquema vacío (C3B restaurará filas con el puerto certificado).
La sobrecarga no autentica V13 por sí sola; C3B deberá suministrar la expectativa desde el archive original autenticado, bajo un lease común, y validar cinco stores. No ofrecer API Android/productiva.

## B4 — Exactamente 3 rutas candidatas
1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16StagedFilePort.kt`
2. `v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenSchemaTest.kt`
3. `.github/workflows/faro-v5-s4-w05-a3a1c3a-sql16-resume-equivalence.yml`

No tocar la clase FBS2v13 ni el lector de filas de A3A1C2. `FARO-UNIT` en código, permiso exact3 previo a B6, sin mezclar permiso y código.

## B5 — Auditoría adversarial de aceptación
- T22: SQL16 poblada tras una transacción de Cocina reabre por igualdad de las seis secciones, sin reescritura de bytes ni cambio de stock/receipts; llamada legada sin expectativa sigue rechazando esa etapa.
- T23: expectativa vacía, parcial o distinta se rechaza sin completar la fila faltante ni cambiar bytes. La nueva sobrecarga no puede alterar la base para hacer coincidir el archivo.
- T24: al revocar lease o convertir un recibo Cocina a PREPARED, la nueva admisión falla cerrada; jamás publica puntero, ticket o ACTIVE.
- Ejecutar clase completa dirigida `RealityHousehold16KitchenSchemaTest`, XML originales **24/24** (21 vigentes + 3 nuevas), 0 failures/errors/skips; guardia obligatoria SUCCESS por SHA.
- Un fracaso en la CI es RED_FIX de la misma unidad antes de cambiar alcance. No inferir B7 de fixtures sintéticos como prueba de Review/Apply COMMITTED real.

## Puerta
Documental guard SUCCESS → READY exact3 en commit documental independiente → preflight exact3 → adquirir writer GLOBAL CAS → B6/CI XML originales → B7 o RED_FIX. A3A1C3B de replay V13 integrado, A3A1C4 cutover, UX y Android siguen pendientes. V2 productiva, pagos, stock real, Auto/Noche, main, V4.4 y G15 OFF/no tocados.
