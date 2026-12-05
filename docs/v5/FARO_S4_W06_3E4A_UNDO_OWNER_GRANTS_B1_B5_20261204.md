# W06-3E4A · Grants independientes y de un uso para Undo DEV
Base funcional ca3e501148a460088ecc8cff1034f5cdcc0e2936, B7 de caída física 3E3D en este checkpoint. No READY ni W06 global.

## B1
El núcleo W06-3E3B aplica dos reversas en SQLite v17 y 3E3C liga Workspace y recovery al mismo receipt. Los dos puertos de autorización actualmente son entradas fiables del harness, no un ciclo de emisión/revocación de dos owners. El grant original W06 Finance9/ENTRY_RECORD no autoriza Undo y no viaja en el restore v13. W06 activa original y todas las operaciones legacy siguen aisladas. Falta una autoridad real acotada al objeto exacto y al mismo préstamo raíz, sin inferir grants de APPROVED.

## B2
Conservar de V4.4 la separación entre Review y autorización de negocio, idempotencia de receipt y no duplicación. Reusar las dos validaciones finales del núcleo, el testigo root/epoch de 3E3A y la propiedad de holders independientes de W06 SQL16. No generalizar entradas originales, copiar grants o dar un binding al UI.

## B3
Descartar par de booleanos de UI, grant ampliado por cuenta, reusar tokens de Workspace o activar un rol global. Usar dos emisores tipados DEV internos y distintos; cada uno recibe autoridad independiente del host de su propio owner. Grants en memoria, de un uso, ligados al scope exacto, revocables por epoch; no sobreviven pérdida de root borrow o reboot. El ledger/receipt verdadero permanece durable y sin replay, no depende de recordar un grant de proceso. Dejar el ensamblado desde staging autenticado fuera para no legitimar una copia de origen no comprobado. Queda sin alcance Android/productivo.

## B4
Rutas exactas:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoOwnerGrants.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoTransaction.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt
- .github/workflows/faro-v5-w06-dev-undo-owner-grants.yml

Dos tipos no intercambiables: grant Household y grant Finance, scope derivado de Terms y facts ya comprobados (receipt/fingerprint/clave y generationId+seq/principal, compra+rev o gasto+cuenta+moneda+importe+rev), holder exclusivo del mismo testigo activo. Emisión separada con autorización del owner, revocar/renovar distingue epoch e identidad de la instancia (no ABA); reclamar ambos sólo si los dos están actuales y no usados, antes de evaluar el host. Usar ambos monitores durante el scope acotado y validar time window adicional por grant en cada invocación, incluida la última inmediatamente antes de COMMIT; volver a comprobar ambas identidades después de callbacks reentrantes. Cualquier consume/denegación deja el ledger real como fuente de idempotencia; nunca recrear un grant al reconciliar. No escribir stores al emitir grants; sin colas ni credenciales. No persistir o exportar grants.

## B5
GO acotado a cuatro pruebas DEV: emisión independiente y Review sola no sirve; ambas autoridades reales permiten únicamente su scope y una transacción de Undo; revocar Finance tras la primera escritura o Household en ventana final produce rollback total y no recibo; otro scope/epoch, root borrow expirado o grant consumido denegados sin nueva escritura. Separar pruebas de state machine del grant, ciclo físico y composición con la etapa autenticada. T17 y matriz global no concluyen sólo por este B7. W07 BLOCKED.
