# FARO V5 · P1 G1B1 · H12 sesiones DEV compra/recepción
Unidad `S4_W05_A3_P1_G1B1_H12_PURCHASE_RECEIVE_SHARED_LEASE_DEV`, base funcional `9c266492e3d43d355a35de414e103e5def9b2964`. H10 debe tener B7 PASS y guardia antes de READY.
## B1 — delta
H12 purchase y receive comparten `openHousehold12DevForApplyHost` y `Household12PurchaseDevSession`, con lock de canal crudo dentro de READ. El wrapper de recepción delega el cierre. Hoy `graph.close()` puede absorber errores antes de la liberación incondicional; el fence sólo observa FileLock. `openActiveHousehold12ForHeldDevHost` tiene tres clases de consumidor: owner writable (purchase/receive), el lector H12 ya certificado, y health prestado en `FaroV5Household12Evidence2DevJournaledCutover`. No alterar el camino de los dos últimos.
Los dos hosts app existentes abren en inicialización sin READ exterior. El panel v2CoreDev usa SingleProcessMaterialWriteGate y el opener secuencial sin READ exterior. Mantener comprobaciones de ticket SQL12, full pointer, principal, revisión, comprobantes y consentimientos.
## B2 — reutilización
Mismo FileDevRootLease, material gate y closeVerifiedDev de H10 y H12/H13 read. Reutilizar fixture existente de compra manual SQL12. V4.4 no ofrece un contrato equivalente de cinco SQLite/WAL.
## B3 — alternativa y decisión
Mover la adquisición del owner antes de READ, agregar liveness READ al fence y cierre de cinco owners bajo WRITE con idempotencia sólo tras éxito, retener ante apertura incierta o comprobación de identidad/cierre fallida. Conservar modos purchase/receive y los puertos existentes. En el helper de apertura, usar cierre verificado con error suprimido sólo si se pidió compra o recepción; fuera de READ el dueño reconocerá errores de cierre y retendrá el lease. No cambiar cierre ni política de health en el camino read/borrowed. No degradar READY o el ticket en fallas tempranas. Restituir limpieza comprobada ante rechazo temprano sin auto-recuperar cuarentena.
## B4 — scope exact3
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05ManualPurchaseDevApplyHostTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h12-purchase-receive-lease.yml`
Pruebas nuevas: el owner compra excluye a recepción en otro gate hasta cierre comprobado; inode sustituido revoca snapshot y impide nuevo owner. Regresión dirigida: Debug compra 10 (8 previos + 2 nuevos), recepción 8, stock undo 9 (setup de recepción H12), y aceptación V2CoreDev JVM 1; total 28 originales sin errores, fallos ni skips. No extender evidencia a instrumentación Android/API35, otros perfiles ni a dos procesos no cooperantes.
## B5 — dictamen
GO condicional para las dos sesiones DEV que poseen el lease, únicamente estas tres rutas, luego de guardia de este documento y READY exacto independiente. No autorizar nuevos Apply, candidatos SQL16 ACTIVE, cutover, selector ni operación productiva. G1B/P1 global y G2–G5 siguen NO-GO.
