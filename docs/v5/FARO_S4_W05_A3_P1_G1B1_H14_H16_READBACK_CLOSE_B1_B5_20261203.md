# FARO V5 · G1B1 · readback autenticado H14–H16 y owner C4J1
## B1 — Delta
Los cutovers H14/H15 poseen el lease común, pero sus verificadores FBS2v11/v12 usan observeForVerification del lower H13 y su reopen de cinco stores queda en close legado para perfiles altos. C4J1 posee el mismo FileDevRootLease para H16, y su FBS2v13 usa ese mismo reopen; guarded no retiene el root si observa cierre incierto antes de traducir a BLOCKED. Los puertos Reality12–16 directos usados por esos verificadores incluyen cinco opens readonly immutable y un readonly WAL-aware sin tracking; los open READWRITE son otro contrato y quedan fuera. FaroV5Household16V13StagedReplay que crea el STAGED sólo tiene callers de test en este HEAD, no es parte del readback canónico. SQL16 ACTIVE no se añade ni habilita.
## B2 — Reutilización
Reutilizar trackBundledResources, cleanup parcial y useVerifiedStagedOwner del B7 H12/H13, StoreCloseUnverified/terminalUnverifiedDevClose y el root único existente. Mantener full pointer, origen, tickets, hashes, journal y stages. No otro writer, socket, cambio de schema ni parte funcional equivalente en V4.4.
## B3 — Semántica
Opt-in de close verificable sólo para los callers de readback autorizados H14/H15/H16. Los tres reopeners de archivo pasados por H13 usan cleanup parcial verificado allí. Los readers directos Reality12–16 tipan cierre nativo reteniendo resource sin cambiar archivos/flags. H14/H15 usan la fence previa para conservar el lease; C4J1 conserva su propio lease ante causa/suppressed tipado sin permitir que un retorno BLOCKED lo libere. Mantener conversión original de errores comunes. No tocar restore genérico, retries, receipt nuevo ni PRE/POST de activación; revalidar si un caller adicional usa ese archivo.
## B4 — Exact14 y evidencia
Unidad `S4_W05_A3_P1_G1B1_H14_H16_READBACK_VERIFIED_CLOSE_DEV`:
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold12PurchaseRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold13CompensationRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold14ReservationRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold15ConsumptionRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold16KitchenRowsPort.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13V10StagedReplay.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household14V11StagedReplay.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household14Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15PreCutoverReadback.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16PreCutoverReadback.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16TicketJournalPrepareTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-h14-h16-readback-close.yml`
Dirigir 42 resultados: 7 H14 cutover, 15 H15 cutover, 9 H16 pre-readback, 8+1 H16 C4J1 preparación, 1 método H12 y 1 H13 de recaptura de archivo porque comparten Reality. El caso nuevo usa seam afterTicketPublished para simular una señal de cierre incierto: ticket puede quedar, journal/replay y pointer no avanzan, segundo owner denegado y no hay reanudación en el proceso. No afirmar fallo nativo por ese caso. XML originales y ci sólo afectada.
## B5 — GO condicional
Sólo después de B7 H11 readers, guard documental SUCCESS y READY exact14. No ampliar ACTIVE/Apply ni permisos. Mantener P1/G1B abierto hasta aceptación integral e inventario final, G2–G5 sin iniciar por este paquete. V2 productiva, SQL16 ACTIVE, pagos, stock real, Auto/Noche OFF; main/V4.4 intactas.
