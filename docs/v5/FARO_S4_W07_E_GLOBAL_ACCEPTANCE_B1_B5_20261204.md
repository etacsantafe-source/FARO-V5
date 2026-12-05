# W07-E · Aceptación integral DEV · B1–B5 diferencial
Base 6a4178d5e58fdd96e569a3d9dc99aeef15cec905. Reusar A/B+C/D1/D2/D3A/D3B/D3C B7, con SHA exacto y evidencia original por paquete. W07 sigue abierto hasta B7 global, guardia de cierre y writer liberado.

## B1
P07 D01–D12, C01–C08, PX01–PX18. Las capacidades probadas no autorizan producción. Falta unir en una CI final los cambios de anfitrión/runtime y comprobar el retorno de una compra W07 real en la copia autenticada de los cinco stores, no sólo el núcleo v17.

## B2
Reutilizar el exportador y snapshot cifrado FBS2 de W06 y los test suites reales W07 certificados. V4.4: sólo mantener receipts, Undo y diferencia del gasto/comercial; no cambiar ramas. A y D1 no modificados, reusar sus XML exactos (10 resultados); revalidar suites afectadas del host/Reality y no repetir pruebas de W06 que no corresponden.

## B3
SQLite upstream https://sqlite.org/lang_transaction.html y https://sqlite.org/wal.html (https://sqlite.org/copyright.html): el archivo y su recibo no prueban por sí solos que la fuente y la copia fueran una sola transacción; exigir identidad all-stores, autenticación y hashes de originales. Ningún éxito de emulador o test unitario puede sustituir los XML dirigidos. Sin nueva dependencia.

## B4
Exportar desde la fixture SQLite de pago local W07 con recibo auténtico, validar copia de cinco stores, sellar/abrir FBS2 en generación aislada, denegar Undo genérico a ese recibo W07, aprobar devolución probada por autoridad independiente, comprobar doble efecto, receipt único, ausencia de medio estado y leer proyección tras reabrir sin nuevos grants. Ejecutar W07Cash/Financed/AfterSale/Credit/Return en el SHA exacto y verificar XML originales sin skip. La lectura de saldo productivo, pagos reales, stock físico, Android/G15, mezcla de cuentas/monedas, financiamiento no uniforme, retornos parciales/financiados/con crédito previo están excluidos: no hay contrato/autoridad material probado; D11 fail-closed. PX12 recepción física permanece bajo W04, no acción W07; evidencia W07 exige no tocar stock. No activar W08.
Rutas exactas, test-only:
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplayTest.kt
- .github/workflows/faro-v5-w07-global-acceptance.yml

## B5
GO TEST_ONLY. Una compra cash tiene receipt único, el reintegro estimado no se acredita, se registra sólo el hecho con recibo propio, la financiación crea compromiso sin gasto, se respetan dos owners y rollback/recovery. El caso de retorno autenticado debe conservar ambos originales y dos efectos append-only en la copia. Exigir mismos casos y conteo exactos, guardia y XML originales. Si no pasan, no cierre global.
