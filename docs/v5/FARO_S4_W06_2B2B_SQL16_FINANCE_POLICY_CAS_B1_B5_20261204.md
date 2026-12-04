# W06-2B2B · autoridad persistente de Finance en SQL16 DEV
Base f0270b04ac5015c9352b213165c3c69dba66ef40, guardia 47337093588 SUCCESS, permiso inicial BLOCKED, writer RELEASED 3031.

## B1
W06-2B2A probó la Review y CAS de Workspace, pero el fixture insertó policy por SQL. Finance9Acl y su emisor ACTIVE sólo aceptan versión 9; no reutilizarlos abriendo esa autoridad. En SQL16 existen finance_acl_state, finance_acl_policy y finance_apply_grant, y RealityW06Sql16FinanceGrant W06-0C consume sólo policy existente exacta. Se necesita una transición independiente antes de montar ambos owners bajo root.

## B2
Se conserva el protocolo de autorización separada de P07 opción A y el receipt durable de V4.4 como antecedente, sin copiar ni editar V4.4. Reutilizar columnas, contador transaccional, derivación de principal W06, operation finance.entry.record y lookup de grants certificado. Ni APPROVED ni PREPARED emiten/renuevan policy.

## B3
No ampliar Finance9, no reactivar una policy con upsert y no migrar autoridad con el backup. Casos permitidos: primera admisión por ausencia exacta; nueva autorización explícita sólo con epoch revocado exacto; revocación sólo del epoch activo exacto. Una policy expirada no reaparece automáticamente. Toda transición usa la misma SQLite BEGIN IMMEDIATE, con epochs monotónicos y rollback. Conexión interna ya abierta; ningún nuevo opener, selector, payment o endpoint.

## B4
GO del núcleo de política SQL16 DEV únicamente tras guardia y READY exact3: v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16FinancePolicyOwner.kt, v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16FinancePolicyOwnerTest.kt, .github/workflows/faro-v5-w06-sql16-policy-cas.yml. Sólo principal/generación completa/cuenta/operación fijados por composición confiable; admisión exige cuenta y moneda y permiso administrativo separado vivo, comprobado antes y después de mutar y antes de COMMIT. Verificar schema16 y FK, contador monotónico, expiry acotado, y denegar scopes/epochs equivocados. Al soltar una transacción incierta conservar fallo de rollback y señal de cuarentena al dueño, sin cerrar arbitrariamente otro store. Prohibido montar autoridad pública, añadir el emisor a Apply, cambiar esquema o modificar el saldo/stock/producto. El siguiente host deberá atar el permiso al root real.

## B5
Pruebas dirigidas SQLite real 8→16: emisión/revocación/reemisión exactas con reapertura y rechazo ABA; scope ajeno, epoch equivocado, moneda distinta y expiración sin mutaciones; grant W06 no reserva bajo epoch revocado; revocación del permiso administrativo entre escritura y COMMIT revierte contador y policy; SQL9 y FK OFF se rechazan. No certificar simultaneidad raíz interproceso ni W06 global. Producción y W07 OFF.
