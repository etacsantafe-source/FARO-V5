# FARO V5 · G1B1 · selector común y health Core DEV
## B7 — PASS acotado JVM
- Unidad `S4_W05_A3_P1_G1B1_CORE_DEV_SELECTOR_BORROWED_CLOSE_AND_LIVENESS`. B1–B5 guardia 47016726339 SUCCESS; READY exact6 `43095d4fca6ded4e57a0b5d2c79f3e83049b93a4` guardia 47016882733 SUCCESS y B6 `bcedbeef3cbc0660d7674d064bc1b43a0f96594a` guardia 47017201253 SUCCESS, writer RELEASED 2758.
- CI 47017201067: tests ejecutados PASS, oráculo esperaba 13 en primera clase donde había 11. Original ZIP `15677427481` `sha256:5e9c403ae8ab7c7cd806c36d4adde2e1d322ec35e74f8c2294af1f9735f7e003`: 41/41, incluidas dos nuevas. XML SHA256:
  - `FaroV5V2CoreDevRootLeaseTest`: 11, `cf57c25bb4f87c9d4b97205bce4e2aa7ef8c8c34cdd84bcbd3d790ad9d72a96e`.
  - `FaroV5V2Planning8DevHostTest`: 8, `817e40762aa438bfbe36efc4e83400741175b3193842031260779addfe6aa537`.
  - `FaroV5V2CoreDevAuthorityTest`: 10, `58c5b96df3ef592cf4f06114ce6bcfcd190fbc61a3ed4a6201f435ab39fbae75`.
  - `FaroV5ActiveGenerationGraphOwnerT2Test`: 3, `9cdb16b0ecc0f8c321bf1163224260512866cb39425d380b7f2cffb386d92085`.
  - `FaroV5ActiveGenerationGraphOwnerPlanning8OpenT2Test`: 6, `e8b94c6a238c99e6b8cd748b1114caf3cb748364d3fc51c9b2cc64ea35639e95`.
  - `FaroV5ActiveGenerationGraphOwnerPlanning8ReadinessT2Test`: 3, `cfd3c787cc6e65d7965ba912ee04e722fa18b119924d6c66e6b1a0d1034353ed`.
- RED_FIX sólo workflow `a5a6917e66847b27a23a220e2e5dbbe6c437b75c`; guardia 47018263734 SUCCESS, writer RELEASED 2761; preauditoría 47017980364 SUCCESS y READY exact1, guardia 47018100470 SUCCESS. CI 47018263748 SUCCESS, ZIP `15677172977` `sha256:df6838cb28b965f64d7c3c2a37a9c3194c073f64fb7765360d62a6a4c36cecb1`, XML `TEST-ar.com.faro.v5.app.FaroV5CoreDevRootLeaseCharacterizationTest.xml` SHA256 `c499e052a9979368b9655ed15c9ba1119f013f98f4d361b0bd2c623cb4f5c233`. Dos casos originales: proceso extranjero bloqueado hasta close y otro gate/identidad revocada. Ambos ZIP descargados y validados. No se cambió producto ni se repitieron 41 casos.
- **43/43** JVM (dos nuevas y 41 regresiones). Core DEV mantiene pin completo, cierra health comprobado y retiene lease del owner Core/Finance9 ante cierre temprano incierto, incluso suprimido. V1 shipping no cambia. La evidencia interproceso es del Core DEV de esta suite Linux, no de toda la cadena; aún falta Android y otras fronteras.
- Consumir permiso. F2 aislado post-switch/API35 sigue en B1–B5, no READY; G1B global abierto, G2–G5 pendientes. V2 productiva, SQL16 ACTIVE, pagos, stock real y Auto/Noche OFF.
