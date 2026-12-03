# FARO V5 · G1B1 · H12/H13 cutovers y health prestado
## B7 — PASS acotado JVM
- Unidad `S4_W05_A3_P1_G1B1_H12_H13_BORROWED_HEALTH_CUTOVER_SHARED_LEASE`; B1–B5 guardia 47012345325 SUCCESS, READY exact7 `ea7bd96957743b3fa63f845d979ed43178ef7060` guardia 47012594731 SUCCESS, B6 `bbea4d533e28f2b4692249c3206af4a95dd32885` guardia 47012897195 SUCCESS. Writer RELEASED 2744, ref `2ee978fcd90acacf74eb8236a35d5ce29ac866bb`.
- CI 47012897740 SUCCESS. ZIP original `15674707642` `sha256:e1686e99b941360f704351cd7d69415fca42edda7e2bb6d29934347de6bbae3a` descargado y verificado; **20/20** en dos XML sin fallo, error, skip ni duplicados:
  - `FaroV5Household12Evidence2DevJournaledCutoverTest`: 9/9, XML SHA256 `d21f41ed32c837fbf9d6c272ff541e2400db74f777f6bc8388945a11949464f9`.
  - `FaroV5Household13Evidence2DevJournaledCutoverTest`: 11/11, XML SHA256 `ddace6016dac2e47d47718c406a9bdb5185adf95a59cf080ef6304ba9667f6a0`.
- Dos negativas nuevas: un cierre incierto suprimido no se traduce a health falso/rollback ni libera root; la identidad cambiada antes de CAS no autoriza pointer, replay ni writes. Dieciocho regresiones de los dos cutovers. El health prestado cierra los cinco owners de forma comprobada; conserva fallo primario y limpieza suprimida y no adquiere segundo lease.
- No es inyección nativa física ni prueba interproceso/Android. No cambia lectores o Apply existentes. Consumir permiso. Siguiente H10 dos perfiles, con guardia y permisos independientes. H11, selector, API35 y G2–G5 siguen pendientes. V2 productiva, SQL16 ACTIVE, pagos, stock real y Auto/Noche OFF.
