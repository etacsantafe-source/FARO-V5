# FARO V5 · G1B1 · H10 cutover DEV ambos perfiles
Unidad `S4_W05_A3_P1_G1B1_H10_BOTH_PROFILE_CUTOVER_SHARED_LEASE_DEV`; base funcional `bbea4d533e28f2b4692249c3206af4a95dd32885`; espera B7 H12/H13.
## B1 — evidencia
Los perfiles legado/Evidence2 comparten FaroV5Household10DevCutoverRuntime y el canal crudo, no un registro de identidad. FaroV5Household10DevCutoverOwner crea pointer/journal/replay-fence, y el preflight de health absorbe Exception como false. Ambas rutas verifyReopenedHousehold10* abren cinco owners y usan cierre legado. El helper de restauración sellada no es un segundo owner; ya consulta el assert de root en sus operaciones.
## B2 — reuso
FaroV5DevCutoverLeaseFence y su verifiedGraph probados por H14/H15 y H12/H13; conservar tickets independientes, digest, seal, fase y evidencia. V4.4 no define este contrato.
## B3 — cambio único
El runtime adquiere el shared root lease antes de cualquier escritura y lo cierra verificando identidad. Pasar el fence al owner y preflight para envolver hooks, publication del ticket y mutaciones de pointer/journal/replay. Abrir health del grafo bajo el mismo lease prestado y verificar cierre; no acquire adicional. Opt-in acotado al caller dueño. Mantener el fallo nativo tipado hasta el coordinador; no ocultarlo como health false ni iniciar rollback. Preservar orden de callbacks, perfil, confirmaciones y flags. No extender garantía a no cooperantes.
## B4 — exact7
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household10DevCutoverRuntime.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household10DevCutoverOwner.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household10DevCutoverPreflight.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household10DevCutoverRuntimeTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household10Evidence2CutoverRuntimeTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h10-cutover-lease.yml`
Java21: H10 legacy runtime 10 (9+1), H10 Evidence2 runtime 7 (6+1), preflight 6, total 23 originales sin fallos/errores/skips. Nuevas: identidad de root reemplazada desde el hook de autorización antes de CAS bloquea pointer/fence y retiene lease; Evidence2 falla tipada/suprimida en health no autoriza escrituras ni rollback. Synthetic adversarial boundaries, no native fault injection y no Android.
## B5 — GO condicional
Sólo estos dos perfiles del owner H10 DEV tras guardia/READY. No cambiar H11, selector, API35, SQL16 ACTIVE, V2 productiva, pagos, stock real ni Auto/Noche. G1B/P1 y G2–G5 siguen abiertos.
