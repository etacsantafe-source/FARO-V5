# FARO V5 · G1B1 · H10 cutover DEV ambos perfiles
## B7 — PASS acotado JVM
- Unidad `S4_W05_A3_P1_G1B1_H10_BOTH_PROFILE_CUTOVER_SHARED_LEASE_DEV`; B1–B5 guardia 47013415944 SUCCESS, READY exact7 `94291e61035f4b0d5500f9d8e8606bc7ce031563` guardia 47013570305 SUCCESS, B6 `88d887ccd36376baf353dc795f77de41de70fea7` guardia 47013951164 SUCCESS, writer RELEASED 2748 ref `cbc9f982cc84a36a3d4693de80853bef6dff7465`.
- CI 47013951325 SUCCESS; ZIP original `15675304074` `sha256:c79f9595e56b038aa5cf3d4f4144665cbad0f17138e1931cc0c4cb541028e657` descargado y verificado. **23/23** en tres XML originales sin fallo, error, skip ni duplicado:
  - `FaroV5Household10DevCutoverRuntimeTest`: 10/10, XML SHA256 `067662853b434e01b5459276296d04d8b5297694b4865146b4f0ccd614f4fe9e`.
  - `FaroV5Household10Evidence2CutoverRuntimeTest`: 7/7, XML SHA256 `50969301a208ca26af4d655029609602250d681eb0b9e7ca7a7bbbdd2fa05a0b`.
  - `FaroV5Household10DevCutoverPreflightTest`: 6/6, XML SHA256 `b29a2d78a02c21f6fdfe95ef6bda5544fa10ff0fc4af42a3afc9eda9dbb19029`.
- Dos negativas nuevas y 21 regresiones. Both profiles: excluye perder identidad entre autorización y CAS; health conserva cierre incierto tipado y no efectúa rollback ni libera root. El grafo prestado tiene cierre comprobado; no se vuelve a adquirir lease y los perfiles/tickets se conservan. No prueba nativa física ni interproceso.
- Consumir permiso. H11 authorizers/switch, selector común, API35 y G2–G5 todavía abiertos. V2 productiva, SQL16 ACTIVE, pagos, stock real y Auto/Noche OFF.
