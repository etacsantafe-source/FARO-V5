# W07-D3A · Prueba de origen y candidatos postventa · B1–B5 diferencial
Base 923e4bd249e92ce55a85180e0198c0fe59ab05c6, W07-A/B+C/D1/D2 certificados para sus respectivos alcances. No constituye permiso para ingresar dinero real ni prueba de mutación postventa.

## B1
P07 D08, D11, D12, C02/PX02/PX16/PX18. B+C deja COMMITTED y sello de condiciones, pero no separa plazo de acreditación de la vigencia de oferta. No es válido inferir plazos de reintegro desde anuncios, ni convertir una previsión o una reversa local en movimiento de dinero. D1 distingue hechos candidatos. Workspace TrustedCommittedConversationPlanReadPort conserva el sobre canónico en Review COMMITTED y Reality verify histórico exacto valida ambas filas y el recibo sin re-ejecución.

## B2
Reusar custodia cinco stores y test físico de W06, los dos hechos independientes de B+C, y observaciones/IDs de D1. No ampliar ENTRY_RECORD ni habilitar Undo histórico de W06 para un reintegro/retorno comercial. V4.4/P07 preservan trazabilidad y el original; no reutilizar autoridad V4.4.

## B3
SQLite upstream (https://sqlite.org/lang_transaction.html, https://sqlite.org/wal.html, dominio público según sqlite.org/copyright.html): la lectura duradera y COMMIT no autentican semántica comercial. Usar prueba exacta del receipt en la misma generación; no confiar en un saldo coincidente, texto del usuario ni un plazo inferido. Alternativa rechazada: tratar expiración de oferta como fecha de acreditación, reconstruir recibos de cuadros o repetir Apply. Pruebas con origen manipulado/revisión no COMMITTED. SQLite y W06 solos no prueban acreditación externa.

## B4
En modo W07 local ya asentado: vincular campaña y ventana esperada opcionales al sello canónico de pago. Sin metadatos se preserva la interpretación actual de beneficio sin acceso a crédito; legacy Work permanece sin sello nuevo. Cargar historial canónico exacto del chat activo, comprobar COMMITTED y sello contra hechos archivados de Household/Finance vigentes a su fecha histórica, revalidar receipt y filas en el root autenticado; comprobar que revisión, principal, cuenta, generación y moneda coincidan. D1 autoriza sólo un candidato con acreditación positiva enlazada; final revisar datos vivos de Finance. No otorgar grant, no tocar asientos, no aceptar fecha nueva que cambie el sello, no fallback a W06 o financiación. Falta el commit de crédito/retorno, con exclusión real mutua, reglas de mayor, fuente y recuperación propias; requiere D3B.
Rutas literales:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16PinnedCore.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW07PaidTerms.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06PinnedHost.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW07AfterSaleTerms.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w07-aftersale-origin.yml

## B5
GO acotado a lectura verificada y frontera de candidatos: origen W07 realmente COMMITTED y acreditación posterior exacta, sin modificar sus filas; sello de campaña/plazo modificado o recibo ajeno rechazado; sin ventana no confundir estimación con acreditación aun con hecho. Regresión pago local W07 intacta, pagos externos, stock, AI Auto/Noche, Android y producción OFF. W07 global sigue abierto. 
