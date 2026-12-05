# FARO V5 · selector Core DEV · RED_FIX sólo workflow
## B7 — 41 originales PASS, una suite adicional faltante
B6 `bcedbeef3cbc0660d7674d064bc1b43a0f96594a` guardia 47017201253 SUCCESS. CI 47017201067 tests SUCCESS, step XML FAILURE porque RootLeaseTest obtuvo 11 (ambas nuevas incluidas) en vez de 13. Los dos métodos restantes del archivo pertenecen a FaroV5CoreDevRootLeaseCharacterizationTest. Artefacto original `15677427481` `sha256:5e9c403ae8ab7c7cd806c36d4adde2e1d322ec35e74f8c2294af1f9735f7e003` descargado y leído: 41/41 de seis suites sin fallos/errores/skips.
- `FaroV5V2CoreDevRootLeaseTest`: 11, XML SHA256 `cf57c25bb4f87c9d4b97205bce4e2aa7ef8c8c34cdd84bcbd3d790ad9d72a96e`.
- `FaroV5V2Planning8DevHostTest`: 8, XML SHA256 `817e40762aa438bfbe36efc4e83400741175b3193842031260779addfe6aa537`.
- `FaroV5V2CoreDevAuthorityTest`: 10, XML SHA256 `58c5b96df3ef592cf4f06114ce6bcfcd190fbc61a3ed4a6201f435ab39fbae75`.
- `FaroV5ActiveGenerationGraphOwnerT2Test`: 3, XML SHA256 `9cdb16b0ecc0f8c321bf1163224260512866cb39425d380b7f2cffb386d92085`.
- `FaroV5ActiveGenerationGraphOwnerPlanning8OpenT2Test`: 6, XML SHA256 `e8b94c6a238c99e6b8cd748b1114caf3cb748364d3fc51c9b2cc64ea35639e95`.
- `FaroV5ActiveGenerationGraphOwnerPlanning8ReadinessT2Test`: 3, XML SHA256 `cfd3c787cc6e65d7965ba912ee04e722fa18b119924d6c66e6b1a0d1034353ed`.
## B1 — falla real
Líneas 201+ del mismo fichero definen una segunda clase con los dos métodos inter-gate e interproceso; --tests apuntó únicamente a la primera clase. No hubo falla funcional.
## B2 — reuso
Preservar flags Gradle de v2CoreDev y el alcance original; usar la segunda clase existente. V4.4 no aplica.
## B3 — decisión
Cambiar sólo el workflow propio y correr FaroV5CoreDevRootLeaseCharacterizationTest; no cambiar producto ni repetir las 41 originales. Mantener carácter scoped de la exclusión interproceso.
## B4 — exact1 y evidencia
`.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-core-dev-selector.yml`. Preflight y 2/2 XML original, ambas identidades por nombre. Combinar con los 41 originales para 43/43 sin afirmar G1B global.
## B5 — GO condicional
Sólo workflow del mismo unit_id con guardia y READY separados. Mantener V2 productiva, SQL16 ACTIVE, pagos, stock real y Auto/Noche OFF.
