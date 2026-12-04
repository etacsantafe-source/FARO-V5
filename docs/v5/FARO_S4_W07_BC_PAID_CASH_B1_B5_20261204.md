# W07-B+C · Review y contado local DEV · B1–B5
Base funcional: f607de92bd52273b754d9a90ddf491811e66b4b1; B7 A en este checkpoint. Ninguna autoridad productiva.

## B1
P07 D05–D08, D12 y C01/C02/C04–C08; P08 §9 opción A. W06 sigue certificado y endurecido: shape exige los dos nodos y los stamps actuales; ReviewedApply maneja CAS de una Review, PREPARED, commit/receipt y recuperación sin replay. Sql16DevW06PinnedHost mantiene holds independientes, raíz física y revisión de cuenta. W07-A distingue neto y reintegro esperado, pero no prueba pago. B+C se fusionan porque se necesita un seam de revisión comprometida a los términos exactos del mismo Apply; una Review externa seguida de aprobación silenciosa a otro plan no respeta opción A.

## B2
Reusar SQL16 DEV pinned witness, RealityStore y ejecución W06 ya probados; conducta V4.4 de revisión/recibo atómicos, sin copiar V4.4. No reejecutar matriz W06 completa. Reusar W06 intent key, mismo purchaseRef/principal/generación, para deduplicar canales y no crear un segundo asiento por alternar modo. Ningún schema, operación nueva ni montaje Android. Sólo un egreso conocido de una cuenta confirmada, registro interno DEV, no giro externo.

## B3
Descartar doble Apply, modo pagado derivado de una cotización o de payload UI, y guardar un digest fuera de la identidad ejecutada. Usar flag explícito W07 en composición DEV existente, facts puros Household para la cotización y callback confiable e independiente Finance para una constancia local ya confirmada vinculada a la misma compra, cuenta, moneda, importe y generación. No autenticar un banco ni emitir el pago. La validez se comprueba al hecho y al revisar/aplicar, incluyendo revalidación de hechos/lease inmediatamente antes de COMMIT. El digest completo fija fuentes/revisiones/reintegro y evidencia de pago, sin mezclar booleans/pagos sintéticos ni hace churn por asOf actual. STAMP extra sólo en modo W07 y sólo tras confirmar; el modo W06 sin sello queda byte-compatible.

## B4
Rutas literales:
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW07PaidTerms.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06CanonicalReview.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06PinnedHost.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06Intake.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicAdmission.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16PinnedCore.kt
- .github/workflows/faro-v5-w07-paid-cash.yml
Control de generación completa/identidad, medio opaco (no PAN/token), fecha de pago, revisión y cuenta. Un Ref sólo en este perfil, asociado a purchaseRef (sin doble cuenta; sin cuotas). Household recalcula usando elegibilidad Finance y los términos vigentes. Finance vuelve a observar el pago exacto independientemente, política y grant siguen obligatorios. Review muestra base, rebaja implícita por neto y reintegro separado; el pago observado sigue neto y no se acredita reintegro esperado. Mismo fingerprint se aplica y queda ligado al receipt. Cualquier revocación/cambio invalida o revierte, no falla abierto al modo W06. Cambiar revisión histórica se bloquea sin efectos; no mutar otras unidades. W07-D sobre obligaciones/beneficio acreditado conserva permiso separado.

## B5
GO acotado a seis casos CI: descuento→un COMMIT/receipt por dos entradas; potencial reintegro no es ingreso ni resta de gasto; sin pago / scope distinto no se prepara y no hay fallback de modo; cambio de fuente a mismo monto invalida Review; revocación del hecho Finance tras recibo provisional da rollback; regresión W06 normal conserva forma/efecto. Cubrir en esas pruebas ausencia de stock, outbox y rechazo de duplicado, sin reclamar Android ni banco. Evidencia XML original obligatoria. W07 todavía no global.
