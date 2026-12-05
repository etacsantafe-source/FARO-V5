# A3D · distinguir procedencia FBS2 y origen activo en ticket SQL14 auténtico
SHA 35cf9a80a4ac8594cfaf8f488373843fd2fb1fd2 · sólo DEV y evidencia.

## B7 — RED_FIX, no PASS
[CI 47258339919](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47258339919), guardia 47258339851 SUCCESS. XML original 15804663818 (sha256:e92a61862b5ac480e016149796bcd0f56d13e26300d0c76fc404281f4d27519b): JVM ejecutó compras/recepciones/reserva auténticas, captura de cinco, rechazo de archivo adulterado, restauración V13, readback, J1 e INTENT. El materializador P2 se detuvo antes de crear la imagen en readOriginalSql14TicketDevOnly:205, B3C3C1B original SQL14 ticket fields invalid. Sin Android/APK en este intento.

## B1 — Hallazgo real
El emisor certificado FaroV5Household14Evidence2DevJournaledCutover escribe source a partir de verifyStage (la generación de procedencia del backup), y origin es el puntero SQL13 actualmente seleccionado. Ticket V1 exige que ambos sean distintos de target, no que source == origin. El SQL14 real del flujo A2 cumple contrato pero el lector P2 y su owner exigían por error source == origin, condición que sus fixtures con igualdad no distinguían.

## B2 — Reutilización
Conservar emisor, bytes V1, orden decodificado y evidencia B7 anterior. El parser ya comprueba suma, nombres literales, no-follow, enlaces y fin exacto. Owner ya verifica SHA completo enlazado al priorTicketHash del SQL15 original, operaciones y secuencia completa, journal COMPLETED/aceptación, replay-fence y vigencia de lease. No volver a redactar tickets ni cambiar controles históricos.

## B3 — Decisión de mínimo alcance
En lectura histórica SQL14 reflejar el contrato del emisor: source (archivo) != target y origin (origen activo) != target. No usar source como autoridad para elegir un directorio, journal ni puntero; toda selección sigue enlazada a origin/target y el SHA previo. Mantener los checks en el owner y el fail-closed ante cambio de bytes o revocación. No tocar SQL15/SQL16 ni producción. No usar parches a fixture para convertirlo en sintético.

## B4 — Rutas exactas
- v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05InventoryGlobalDevAcceptanceTest.kt
- v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05KitchenGlobalDevAcceptanceTest.kt
- .github/workflows/faro-v5-s4-w05-a3-global-kitchen-acceptance.yml
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
El cambio funcional sólo toca ambos testigos validados; 3 pruebas nuevas (procedencia distinta, alias origen-target y alias procedencia-target) más 12 regresiones B3C3C1B y 2 crash afectadas; en el mismo CI repetir A3D y Android/APK con XML originales.

## B5 — GO condicionado y NO-GO de cierre
Permitir sólo el diferencial si el caso original auténtico y la procedencia histórica distinta pasan y se rechazan aliases/huellas inválidas, sin ensanchar autoridad de Apply o writer. No declarar B7 hasta que todo A3D sea verde. Fuente material real/finanzas/pagos/Auto/Noche y SQL16/V2 productivos OFF; no main/V4.4 ni Moto G15.
