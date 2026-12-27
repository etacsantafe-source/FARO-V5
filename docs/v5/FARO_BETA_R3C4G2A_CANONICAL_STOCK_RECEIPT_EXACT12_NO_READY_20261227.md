# R3-C4G2A — recepción canónica N035 en raíz beta SQL16 · exact12 NO READY
Base 6fea3686021109a672b8abf3ebef4f67fbb2ffa0; C4G1 B7 consolidado en este checkpoint. Propuesta B1–B5 READ_ONLY, sin código ni permisos ampliados; requiere autorización humana de B4, guardia y READY independiente.
## B1
M4B2B ProductFirst certificó N036/N035 compra y recepción: 27/27 originales (8 JVM + 19 API35), fuente aa501cf4499982eaf505b860925b70191e0e5407, CI51310106267 y recuperaciones en FARO_SMARTCOMPRA_M4B2B_PRODUCT_ANDROID_B7_20261223.md. Recibo recuperado con proceso PID distinto: stock físico0→3, pendiente5→2. No repetir casos no afectados. C4E CI52122934387 ya demostró compra manual + gasto local atómicos en la raíz beta; C4F1/F2/F3A extienden términos/financiación/beneficio. C4G1 13/13 demuestra receta/menú, no stock ni consumo.
## B2
El donante ExactSmartCompraHost.sourceProven exige compra proveniente de la Review COMMITTED misma chat/generación, un solo nodo N036, IdempotencyKey, receipt/attempt COMMITTED y efecto comercial. El grant y WriteAdmission usan principal/generación ProductFirst fijos. Para beta, no trasladar esa identidad ni asumir un solo nodo donde W06/W07 usa plan compuesto: probar nodo N036 exacto en envelope canónico, fingerprint y receipt original conjunto, identidad/purchaseRef/item/unit/revision y efecto material, mediante witness/read port en la misma raíz. N035 usa RealityHousehold12StockReceiveRows, ledger, revisión y pendiente real; no activar compensación staged SQL17. No crear otra compra, gasto ni crédito al recibir. Recuperación verifica receipt y efecto sin reenvío.
## B3
Reusar AtomicApply y donor, sin engine paralelo, sin copiar datos. Referencias verificadas 27/12: https://www.sqlite.org/lang_transaction.html (una escritura simultánea, COMMIT/ROLLBACK y snapshot), https://www.sqlite.org/foreignkeys.html (integridad referencial exige FK habilitada por conexión). Prueba exacta de procedencia y saldo bajo lease/fence, atomicidad de filas y receipt; comparar autenticación reciente C4G1 (préstamo owner, sesión y fase) contra SmartCompra. Exclusividad, root canonical, perfil SQL16; no extender SQL17 ni cambiar esquema. Reutilizar prueba W06/W07 existente sin reejecutar 20 históricos.
## B4
Unidad S4_BETA_R3C4G2A_CANONICAL_STOCK_RECEIPT_DEV, 12 rutas literales únicas, máximo20:
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/BetaGenesisStockReceiptDev.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/BetaGenesisMaterialAdmission.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileBetaGenesisFirstPointer.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileBetaGenesisRootCustodian.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSmartCompraHost.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/Sql16DevSmartCompraWriteAdmission.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold12StockReceiveApplyPort.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5BetaAndroidStockReceiptAuthority.kt
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/FaroV5BetaAndroidStockReceiptApi35Test.kt
- .github/workflows/faro-v5-beta-r3c4g2a-stock-receipt-directed.yml
Contrato: N035 sólo sobre compra canónica previa COMMITTED y receipt original con nodo comercial autenticado. Resolver fuente en Workspace/Reality del mismo root/lease, no por texto de UI. Grant Workspace y Household independientes dirigido a operación, revisión, chat, phase, nonce, epoch; revalidar antes de PREPARED y COMMIT. Review canónica seleccionada, confirmación expresa, plan inmutable, idempotencyKey y receipt transaccional. Receipt-only recovery sin reemitir Apply. Conservar default de ProductFirst y comprobar delta de legacy; prueba exacta de origen de compra en caso compuesto y cantidades pendientes. Las rutas sólo se usan si suficientes; de lo contrario STOP y autorización adicional.
## B5
API35 real sobre raíz DEV sintética canónica: compra certificada→recepción parcial y saldo, receipt y ledger reales; cantidad superior/otra compra/raíz/generación/revisión/permiso negados sin efecto; doble aprobación/Apply COMMITTED un solo movimiento/receipt y Finance sin delta; revocación posterior a reserva y antes de commit rollback/fail closed; pérdida ACK, reapertura y recibo original sin replay; Activity background y grants separados, no egress ni stock real. JVM dirigido donor y affected, un workflow compilar una vez por variante, XML originales y SHA. No modificar capacidades no impactadas. C4G2B preparación/consumo y SQL17 siguen pendientes. Sin READY, sin código, sin G15, sin producción, sin inventar PASS.
