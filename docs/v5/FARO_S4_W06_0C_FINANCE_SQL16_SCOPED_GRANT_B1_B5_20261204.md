# W06-0C · Primitiva de autorización Finance para Reality16 DEV

## B1
HEAD 641491b0fdd592fce1ff8899739134be62d6afb5, guardia 47310672050 SUCCESS. W06-0B 3/3 original CI 47310031758, no repetir. RealityFinance9Acl.kt mantiene esquema 9 exacto; su issueActiveDevPolicyAndGrant reemite la política y pone revoked=0. Copiar esa transición a SQL16 reviviría una revocación. El esquema físico existente ya contiene la clave principal del alcance, epoch/expiración y UNIQUE intent_key, así como vínculo de grant con receipt. El puente valida una política existente, nunca la crea, expande ni rehabilita.

## B2
Mantener intocados W01, perfiles de Cocina, Recovery existente y V4.4. Reutilizar identidad de Finance9AclScope, operación FinanceOperations.ENTRY_RECORD, ApplyAttemptIdentity y ExecutionReceipt. La nueva pieza es interna al módulo Reality; no hay nuevo opener, UI, emisión independiente, acceso al banco, fuente de política ni autorización de Household.

## B3
GO diferencial sólo para implementar un primitive dentro de una transacción SQLite16 ya abierta y bajo un fence del llamador. Inserta grant de un intento mediante INSERT..SELECT limitado a política exacta viva, nunca via upsert de ACL. Culmina UPDATE del mismo grant (alcance+epoch+identidad de intento+fingerprint), después de verificar en SQLite el COMMITTED y recibo exactos y de releer política en la propia sentencia. Los dos pasos están en la transacción del caller; jamás BEGIN/COMMIT auxiliar, y el caller DEBE revertir al recibir false o excepción. No se consume una autorización previamente aceptada desde otra generación. El caller real no se habilita en este paquete: sigue pendiente el wiring a la custodia real y los dos bindings.

## B4
Unidad S4_W06_0C_FINANCE_SQL16_SCOPED_GRANT_DEV. Sólo estas tres rutas:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16FinanceGrant.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16FinanceGrantTest.kt
- .github/workflows/faro-v5-w06-sql16-finance-grant.yml

La pieza no expone connection ni callback de escritura, valida PRAGMA user_version=16, FK ON y owner/transaction fence antes y después. Nuevo grant no puede exceder el vencimiento de la política; consumo exactamente una vez, a partir de COMMITTED y receipt coincidentes. Clave de intención canónica con namespace W06 debe salir del futuro PreparedPlan/Aggregate, no de Chat. Esperar una decisión de rollback ante false y no reutilizar la instancia fuera de su conexión. El contrato final de ambos owners todavía exige lease y scope referencial auténticos en RealityStore y se verificará en paquete de integración. Cierre scoped no implica T01–T20.

## B5
Pruebas dirigidas sobre SQLite real migrada 8→16: grant y receipt único durables; política revocada/ajena/expirada no genera grant; revocar entre grant y recibo impide consume y el rollback quita efectos del intento; digest/receipt/intent incorrectos y doble consumo no avanzan; esquema ajeno o fence falso rechazan antes de SQL. Tests con políticas provisionadas sintéticamente sólo en TempDir; W06-0B no se vuelve a ejecutar. No usar ASK, pagos, stock de usuario, egress ni modos productivos. Workflow Linux/JDK21 exacto, XML original, no Android. READY exact3 separado después de guardia de este documento y antes de B6. W07 BLOCKED.
