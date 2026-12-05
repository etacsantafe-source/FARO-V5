# FARO V5 · G1B1 · H10 sesiones de grafo DEV
## B7 — PASS acotado JVM (2026-12-02 ART / 2026-12-03 UTC)
- Unidad `S4_W05_A3_P1_G1B1_H10_GRAPH_SESSIONS_SHARED_LEASE_DEV`. Preauditoría `18af4e3376597a4dd0a11a0445ebb6b9fb2efc9a` guardia `47005274275` SUCCESS; READY exact3 `00d358ab7c2b3ce00d2cfda3fa659ce75b25e2f5` guardia `47005406127` SUCCESS. Preflight exact3 local y CI PASS. B6 `9c266492e3d43d355a35de414e103e5def9b2964`, guardia `47005634207` SUCCESS; writer RELEASED 2725, ref `ca666f7b7ba04efa2669f3e52e138e8236846e44`.
- CI `47005634259` intento 2 SUCCESS sin cambiar el SHA. Intento 1: 28/28 Generation en ZIP original `15672271241`, corte infra HTTP 429 Maven Central antes de las 30 pruebas app; un reintento del job sin cambio funcional.
- Artefacto original intento 2 `15673565551` descargado, ZIP `sha256:5bfe4ec0be1d6f425d34af2692cf02bbb9ecafbd09ae161282dfa3a327458bd4` verificado. **58/58** en ocho XML originales, cero errores/fallos/skips y duplicados, con hashes por suite:
  - `FaroV5Household10Evidence2ActiveReadSessionTest`: 6/6, SHA256 `acd0abd9538247c48b39eae83f0ffd05fd0f41781046a0d98de40514c1e102dc`.
  - `FaroV5Household10Evidence2DevSelectionReadPortTest`: 10/10, SHA256 `5bc3314d716ad45f38312399c61f0062373e1dd0dd3d9f0a73ecbecb6feb29ab`.
  - `FaroV5Household10CommittedPlansArchiveTest`: 5/5, SHA256 `7ff7f26a32e80bf50c8bcb4c8f6087e541bbe152a5867e3fcf96a874f92585c9`.
  - `FaroV5Household10ActiveGraphTest`: 7/7, SHA256 `50a7e0253a800b79e2dcb423bc49a49e7f848875061b14de2b6f4e747369358e`.
  - `S4W04HouseholdNeedApplyHostTest`: 6/6, SHA256 `98a3fca123ce6447ef60f2b9e9e27ebc959d7ff00e344492a63604cf7d99373f`.
  - `S4W04HouseholdNeedUndoHostTest`: 6/6, SHA256 `99cfcd9d497b1fcf7285f6b35373276685c2d4c97ad77558dc894482d4c3aae2`.
  - `S4W04CommercialPriceReadHostTest`: 9/9, SHA256 `318b66217af60cda80df21fdcd37fb0fa196c5181eae2f9f5b68635ea8eb30c7`.
  - `S4W04ManualPriceObservationHostTest`: 9/9, SHA256 `0c72b0627d831fe10d2cead3646b0dbf202dcfc23cb58ddecce92d70095fdbdc`.
- READ de Evidence1/Evidence2 y Apply DEV ya existente comparten FileDevRootLease y cierre verificado de cinco owners. Casos nuevos excluyen otro gate hasta cierre y rechazan raíz con inode sustituido, sin liberar autoridad en falso. Otras rutas cubren integridad, selector pinned/ABA, grants, decisiones, receipts, Undo y observaciones manuales del scope impactado.
- No Scope Android físico/API35, cutovers ni selector global. NO-GO G1B/P1 global y G2–G5. No expandir Apply. SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF. Sin créditos de Work/Codex ni intervención humana para el CI.
