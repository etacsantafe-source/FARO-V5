# FARO V5 · G1B1 · H14/H15 cutover DEV con health WAL READONLY
Unidad `S4_W05_A3_P1_G1B1_H14_H15_READ_HEALTH_CUTOVER_SHARED_LEASE_DEV`. Base funcional `ab9873e1da7a5b13e6f780fb4ad51c9636be08bb`. Requiere B7 anterior.
## B1 — delta
H14/H15 abren lock por canal propio. `currentLease` sólo verifica canal, lock y host cerrado. Los callbacks de backing revalidan full pointer, pero las mutaciones del coordinador no tienen borde de identidad de root. H14/H15 usan ActiveSqlitePreflight READONLY rastreado sin grafo prestado. H12/H13 sí abren grafo completo y su cierre prestado se trata aparte. El coordinador preserva un StoreCloseUnverified directo, no el que llega suprimido en otro error.
## B2 — reuso
Reusar FileDevRootLease, gate, cuarentena, identidad, perfiles WAL, tickets, journal y pruebas certificadas aplicables al delta. V4.4 no ofrece equivalente.
## B3 — progreso funcional
Tomar el mismo lease bajo WRITE y mantenerlo hasta terminar los propios recursos. Validar identidad y host en callbacks, y antes/después de mutar pointer, journal y replay fence mediante delegados locales. Tipar pérdida de cierre nativo (incluida excepción suprimida) antes de atravesar ramas que lo puedan traducir a rollback/health false. Retener raíz ante fallo de identidad o cierre incierto; no confundir rechazo ordinario con incertidumbre. Conservar los formatos, registros y transiciones; no cambiar coordinador genérico ni las otras familias. Límite: verificación entre bordes bajo gate, no exclusión demostrada para mutaciones no cooperantes.
## B4 — exact6 y aceptación
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household14Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5DevCutoverLeaseFence.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household14Evidence2DevJournaledCutoverTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household15Evidence2DevJournaledCutoverTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h14-h15-cutover-lease.yml`
CI Java21 H14 7 (6+1) H15 15 (14+1), total 22 XML originales, sin fallos/errores/skips. H14: cambio de la identidad del lock desde callback SWITCH_PREPARED no autoriza CAS/rollback o fence. H15: cierre incierto sintético suprimido durante health no reabre origin ni autoriza writes; ambos retienen exclusividad. Las inyecciones verifican el contrato de fase, no sustituyen pruebas de cierre nativo o G4.
## B5 — GO condicionado
Sólo estos dos cutovers DEV y estas seis rutas, luego de guardia y READY exacto. H10–H13, selector, API35 y G2–G5 no habilitados. No modificar V2 productiva, SQL16 ACTIVE, pagos, stock real o Auto/Noche.
