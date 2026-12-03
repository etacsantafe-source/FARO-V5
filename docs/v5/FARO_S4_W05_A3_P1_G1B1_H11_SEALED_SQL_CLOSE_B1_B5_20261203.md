# FARO V5 · G1B1 · H11 conexiones sealed y señal de close
## B1 — Delta del inventario
Los dos perfiles H11 ya tienen B7 de autorización/cutover/health bajo FileDevRootLease; no repetir su implementación. Los lectores directos de Evidence2 y de presupuestos/recibos/needs en la composición canónica hacen BundledSQLiteDriver.open(READONLY, NOFOLLOW, URI immutable) con use crudo. La falla nativa de cierre no llega como StoreCloseUnverified. La fence existente sí normaliza y conserva el root si llega esa señal. RealityFinance9SealedReadPort y preflight activo ya aplican tracking. Excluir los opens READWRITE y rutas productivas, no modificar bytes o formato.
## B2 — Reutilización
Reusar wrappers trackBundledResources ya verificados en módulos Evidence/Reality, los mismos opens readonly, canon/ref y lease de cutover; V4.4 no aporta estos archivos. No duplicar ownership ni añadir credenciales. No introducir nuevo camino de release.
## B3 — Semántica
Anexar tracking únicamente a cinco opens read-only en los cuatro archivos; mantener PRAGMA y snapshots congelados, orden, data y fases. Fallo de close se tipa y retiene el recurso, no se transforma en autorización; el caller H11 sigue devolviendo BLOCKED mientras su lease queda retenido al salir del scope. Probar esta frontera con una señal tipada simulada después de la primera inspección real y antes de publicar ticket, usando el seam afterAuthorization ya existente. No afirmar prueba de falla nativa ni cierre de los demás lectores SQL12–SQL16.
## B4 — Scope exact6 y evidencia
Unidad `S4_W05_A3_P1_G1B1_H11_SEALED_SQL_CLOSE_DEV`:
- `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/SealedCommercialEvidence2SnapshotReader.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold10SealedRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold11NeedsRowsPort.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold11ReceiptRowsPort.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11Evidence2DevCutoverAuthorizationTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-h11-sealed-sql-close.yml`
Esperado 45 resultados dirigidos: semantic Evidence2 6, auth Evidence2 10 (1 nueva), cutover Evidence2 11, auth Evidence1 9, cutover Evidence1 9; casos por clase verificados antes de READY. Nuevo: cierre incierto suprimido → no publicar ticket/journal, pin íntegro, competidor sin lease. Originales XML y guard. Las viejas unidades B7 no se recalifican, sólo regresiones de código impactado.
## B5 — GO condicional
Tras Finance9/Aux4 STAGED B7, guard y READY exact6. Mantener no elegibilidad de close global hasta terminar el inventario/aceptación, y G2–G5 bloqueados. No autorizar SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche; main/V4.4 intactas.
