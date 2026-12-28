# R3-C4G2C — medición de sobrantes y uso de preparado en raíz beta SQL16 · propuesta exact7 NO READY
READ_ONLY candidato posterior a C4G2B B7, sujeto a guardia y autorización humana exacta. Source 98b7066035c21ba659a8762da4e2aa53e52bcdc2. No código, permiso nuevo ni PASS.
## B1
C4G1 receta y menú 13/13 CI52158917645; C4G2A stock.receive 17/17 CI52172404293; C4G2B preparación por lote 27/27 originales B7 CI52184319438, prueba de recepción posterior con revisión global. Donante W05 A3C0 código fd5601f624cd36bc7d47215d31cb20ff37f69224 CI47226259932 3/3 originales, artifact15785055254 y B7 docs/v5/FARO_W05_A3C0_PREPARED_FOOD_B7_20261203.md. Donante M4B2B B7 191/191 originales (160 JVM,31 API35), CI51036722046, docs/v5/FARO_COCINA_M4B2B_B7_PASS_SCOPED_DEV_20261222.md. M5 integrado CI51223511347 cubre cocina, no reutilizar como PASS de beta. 
## B2
HouseholdPreparedFoodReview CONFIRM_LEFTOVER y USE tienen typed canonical payload, principal/generation/epoch, prepRef+prepTransactionRef, expectedRevision, unit, cantidad medida, sourceRef en USE. La operación mark_prepared se comparte con preparación pero los formatos son distintos y deben decodificarse exactamente. RealityHousehold16PreparedFoodApplyPort.resolve exige preparación PREPARED no revertida, revisión y disponible según projectHousehold16PreparedBalance. .write usa fila append-only por tx; no invoca consumo de ingredientes. Aprovechar mismo BetaKitchenMenuDev y gate con nuevos comandos FoodMeasure/FoodUse, independientes por operación y payload. No transformar sobrantes estimados en stock; sólo confirmación medida humana. Probar original PREPARED (row exacta, journal COMMITTED y receipt) y para USE origen CONFIRM_LEFTOVER con receipt propio. G2B conserva consumo histórico y N035 high-water; la medición/uso no modifica stock de ingredientes, ingreso pendiente ni Finance.
## B3
Reusar owner SQL16, única transacción y FK https://www.sqlite.org/lang_transaction.html y https://www.sqlite.org/foreignkeys.html verificadas 27/12, gate por action/nonce/session, receipt original. Si misma operación con payload distinto, no autorizar por operation id solo. Sin nuevas tablas, owners, raíces o SQL17. No generalizar Undo.
## B4
Unidad candidata S4_BETA_R3C4G2C_CANONICAL_PREPARED_FOOD_DEV, siete rutas literales:
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/BetaGenesisKitchenMenuDev.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevRecipeSaveHost.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16RecipeSave.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16PreparedFoodApplyPort.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/FaroV5BetaAndroidPreparedFoodApi35Test.kt
- .github/workflows/faro-v5-beta-r3c4g2c-prepared-food-directed.yml
Implementar gate dispatch explícito por payload (Prepare vs ConfirmLeftover comparten mark_prepared; Use operación separada). Validar identidad y source de preparación/medición en Reality bajo lease, confirmar exact Review, reserva/COMMIT, receipt histórico tx-linked y fila exacta (ref, prep, principal, tipo, unit, quantity, expectedRevision+1, originRef). Recuperación sólo receipt; permitir historial posterior sin reejecución. Ningún permiso heredado de Menu o N035.
## B5
Compra/recepción real DEV → receta+preparación efectiva → medir sobrante real sintético → usar parte o totalidad. Confirmar variación de preparado únicamente, sin doble consumo de ingredientes ni Finance, con recibos separados. Ausencia/otra preparación/raíz/tx/revisión/unidad/cantidad/origen, medida doble, exceso de uso, un solo grant, revocación y recuperación UNKNOWN tras COMMIT: fail closed, sin replay. Probar originales API35, regresiones dirigidas de exact food and prep, impacto en N035 sólo por mismo root. No certificar Undo, stock.observe/meta/reserve/release, UI o cierre global. 
