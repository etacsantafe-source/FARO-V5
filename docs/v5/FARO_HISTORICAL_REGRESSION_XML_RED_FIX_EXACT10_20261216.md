# FARO V5 — historical regression exact19 B7 RED_FIX exact10 · NO READY
16/12/2026. Unidad FARO_HISTORICAL_REGRESSION_GATE_ALIGNMENT_V1. Source 7d5961f51d845222973ddf7034c311ecc8673646; READY 2b602b99452a9fcdb523510dadc30f299fb004b3 guard 49792577686 SUCCESS. Diff exact19, 38 additions/302 deletions; contenido fuera de los bloques preflight idéntico. No cambio productivo.
## B7
RED_FIX de la misma unidad; no PASS global. 20 workflows terminados: 10 SUCCESS (guard 49794286542 y nueve suites: 49794286854, 49794286652, 49794286887, 49794286690, 49794286705, 49794286647, 49794286685, 49794286669, 49794286663), 10 FAILURE. 19/19 pasos de auditoría de cadena SUCCESS. Los diez fallan únicamente al verificar XML después de BUILD SUCCESSFUL. Diez ZIP originales descargados y SHA256 cotejados con digest GitHub, CRC OK; 30 XML de 21 clases, 258 ejecuciones /176 casos únicos por clase/nombre, todos sin failure/error/skipped, sin duplicados en cada suite; inventarios de clases repetidas iguales. Los nombres se contrastaron con los @Test fun de las 21 fuentes en el SHA. A2E0 APK compilado y presente, SHA256 05b7aadfdecfc835db2532f77688c67835cae12995b8d7eedbc95f4d871bcdfc; comprobaciones posteriores de badging/permissions NOT_RUN por assertion XML; no certificar APK todavía. Preservar nueve workflows verdes y M4B sin rerun; no afirmar revisión independiente de los nueve artefactos en este turno.
## B1 — diagnóstico y originales por workflow
- faro-v5-s4-w05-a1c2g0-sql13-undo-write-admission.yml · run 49794286660 · artifact 16996722427 · SHA256 103ce0f13c8cdfffaf9d2784f53316414622daaad488fe7a95ca7761ba051c36 · 20 casos PASS · SQL13 ActiveDevReadHost 6→8; compensation 6+6 unchanged.
- faro-v5-s4-w04-b1a-household10-active-read.yml · run 49794286697 · artifact 16998502074 · SHA256 9aed54f7fe079e29bf2d407dc1137f79bbf692c6dfd4c4ab26499de1df23ec12 · 11 casos PASS · Household10ActiveGraph 5→7; Reality 4 unchanged.
- faro-v5-s4-w05-a2b0b3-fivestore-replay.yml · run 49794286811 · artifact 16997676982 · SHA256 76e599a84169047206c9060d7abc474808fc23842c431378ed78d56535083ce1 · 15 casos PASS · Household13V10 8→10; Household14V11 5 unchanged.
- faro-v5-s4-w05-a1c2e-sql13-active-dev-read.yml · run 49794286636 · artifact 16998337430 · SHA256 326c5d2fb1624fd6beefca28028e18f4d7bef6b4b1998b48c6a4eb375064ab2f · 28 casos PASS · SQL13 host 6→8; V10 8→10; V9 8→10.
- faro-v5-s4-w05-a2c0c1a-sql15-fivestore-semantic-readback.yml · run 49794286633 · artifact 16996832737 · SHA256 9720ca18826d1095f2e6577b64136f9e9c54bf777a65cd5402358d84098cc922 · 39 casos PASS · V12 15→19; V11 5, codec 8, rows 7 unchanged.
- faro-v5-w06-sql16-atomic-core.yml · run 49794286684 · artifact 16997572804 · SHA256 ad7968eb08455de5e95b506f5c85026934809451ce8985d431cfe14163ae7e64 · 34 casos PASS · 5→34; preserve all five original exact names and add 29 current cases.
- faro-v5-s4-w05-a1c2d-fbs2v10-five-store-replay.yml · run 49794286676 · artifact 16998221861 · SHA256 a7e65414feb8d2587778a765eec301e4e3c5c0876535bb00229de093540c3595 · 29 casos PASS · V10 8→10; V9 8→10; V8 8→9.
- faro-v5-s4-w05-a2e0-sql15-reservation.yml · run 49794286661 · artifact 16998052145 · SHA256 433d70a2b7bf19251a3cea8281ca438ddda5dc2b48882937736ef488a9c07936 · 20 casos PASS · Undo host 8→9; reservation 4, consume 5, global 2 unchanged; APK checks still NOT_RUN after XML assertion.
- faro-v5-s4-w05-a2c0c1b-sql15-active-wal-readonly.yml · run 49794286805 · artifact 16997353050 · SHA256 9b4fa30598ff2c422b808822b3da824bbb80f707289e0395e0792a202f95e4ad · 48 casos PASS · V12 15→19; total 44→48; other five suites unchanged.
- faro-v5-s4-w05-a2b0c0-active-read.yml · run 49794286571 · artifact 16998056937 · SHA256 a901a37f2aab5338e93cffc4843fcbd396f08ddbb00c2deda72920db0fb92a4f · 14 casos PASS · SQL14 host 5→7; cutover 6→7.
## B2 — inventario independiente de casos
Columnas: clase, cantidad, Git blob del test actual, SHA256 de nombres ordenados lexicográficamente, normalizados con removesuffix('()'), separados por LF y LF final, UTF-8. Los nombres observados coinciden con las fuentes inspeccionadas; no inferir nuevos casos de un informe futuro. Conservar los nombres originales y añadir los históricos nuevos. Rutas fuente: S4W05* v5/app/src/test/kotlin/ar/com/faro/v5/app; FaroV5Household* v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation; Reality* v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality.
```
S4W05StockConsumptionDevApplyHostTest 5 a200790e977a4a310f74c1c7761ec6f134a5c40f 89737a6ec9951849a3f9fb3c9acfdbdfbe5f01f3ecc7abdf370ae3d32d09f99e
S4W05StockConsumptionUndoDevApplyHostTest 9 220a4d76f44efd553e08a9b572209892c8b04741 86fe1df74f0354cf07832244e570a67ad244a1e7428d0de80021965ad142ec88
S4W05StockReservation15DevApplyHostTest 4 ea35fcb34f934a1091e319189129f0af1a1767f0 464da0269f6332956d967eb2da940ee3397e07d4661c668ddb1825b63999307d
S4W05StockReservationGlobalDevAcceptanceTest 2 227c7f3a9f8f67ddb8874159c30ec6d8f141d43f 9a73e02e2b39dc09066f0622d6dbfacd7a230fed22173188995cf05c84340a72
FaroV5Household10ActiveGraphTest 7 5294341cc5ad27bac423a666302ab2587aeff249 c4e5644e564916305d0ddb1745dde0f4b5047c82cec76b9a886c1cf468541a06
FaroV5Household11V8BaseReplayTest 9 d5ac1010ee1e5713a368bba9799db4b700554b7c 4f56043261e19c1c76f4b79f9cf5a0186e9da266b4896abf65c13df2cdd1a345
FaroV5Household12V9StagedReplayTest 10 117ffa4a9ef8393db1f8fa67827bbec8173d1f76 ba4f04c8cc9948a27184dde461a3342ed30641650fba388f527bdcd47dfa01e7
FaroV5Household13ActiveDevReadHostTest 8 ed7b3390ca8c89af9af40d94daf49d54aa317e0b 47264abaff40b573167901c2e69f94bff4f80313b907895f3f08535224e9f729
FaroV5Household13V10StagedReplayTest 10 f68c365515be1ac0550aec4a921635e872c82982 3be227f46218d8374db138489b6f1986e204f352990e7148c68eb27dee13a8ea
FaroV5Household14ActiveDevReadHostTest 7 a0839dbff5ad4225413cee46f0b07f9eb7190c03 a90fa6e7e8af30085374ffbf1e056869aa2b745f144189b95bd7d2eaef7ccc7b
FaroV5Household14Evidence2DevJournaledCutoverTest 7 75cc23cb17d334c30a56ccd4a54a1d0dc908c460 d310b875f63ed81e9852596ba0cd72e7af078ce0484977e0619ac2475804c83b
FaroV5Household14V11StagedReplayTest 5 8da3cacc9bc0bd6b7f233b8731f40f0792d42315 9d6daa3ce570f8bae36fc297076389ed5d25513662a98ca871604b53104fb580
FaroV5Household15ActiveDevReadTest 5 2c5e381fc5455523b2012182acb06d0005e73a04 2c7f83a6ddcf129d9d67e8facd5dfd7526e989f5987056519c16bc29eca19a4f
FaroV5Household15Fbs2CodecTest 8 10d194735ce4c837a25ac5e68b9bacd2359f0a55 f7cb69e818d5f31d945af4965057434e01f82f842a5c0f14130fd5cd6c087bf5
FaroV5Household15V12StagedReplayTest 19 0d85736b314431a33c350fdb942b8129bf2c2719 effba2614b795de467461353be8c1995799d9e5f8ceaf0c11b6b17124b303be6
RealityHousehold10ActiveDevReadTest 4 95a67f7ad9b3d444c927092fda1a5b73d77f6bc5 4b7b58addb2e8406775b88a3689d8481b8ee1cc94ef6afb4b8368bffebab6321
RealityHousehold13CompensationApplyPortTest 6 087b70fb414161f9cb00ca85f52c6aa2f3dcba0c 452fe8b0cba9aca54d5ccc680c0d7794e67fe704ba7cad5dc1cf5f52abbdf934
RealityHousehold13CompensationRowsPortTest 6 9a6b27bd1ff56cf911147770d238a6a517e658e5 5c88c2e6383c52a23d613a88e9912a778bbe087f469c37549e6c5998c157675f
RealityHousehold15ActiveDevReadTest 4 b6f255163c014773b7009f0ebdeeb7a228d21cc3 dbbb99767af76cf98d69273dd04a7f2e5b75d0eb704811312a94169fc8417793
RealityHousehold15ConsumptionRowsPortTest 7 2f5e00b55f12e3e1b9737bd125d93120c581b75a 9dcaff284e5144bfc2066c868d6b508bfea15e8021e216efe4df73a028886a05
RealityW06Sql16AtomicCoreTest 34 19d4ed55ff2e0a2afc114509b4644f8fd3afd810 d58b168a968e72818cd1f03a629c6747217f31ea2bc9ec98dd252370f5f00a83
```
## B3
Corrección mínima del mismo unit RED_FIX; sólo los 10 bloques de validación de XML, no se modifican motores, Kotlin, tests, triggers, jobs, checkout, gate, fixtures o artefactos. Usar constantes independientes de nombres exactos (o sus SHA256 fijados en esta auditoría) más conteo, unicidad, clase completa, cero failure/error/skipped en suite y casos. No usar mínimos, tolerancias, nombres autoaprendidos del XML ni quitar pruebas. En A2E0 conservar íntegro el bloque APK, su package/launcher/permissions y hash; cambiar únicamente la validación de casos. No alterar los nueve workflows verdes.
## B4 — alcance literal exact10
- .github/workflows/faro-v5-s4-w05-a1c2g0-sql13-undo-write-admission.yml
- .github/workflows/faro-v5-s4-w04-b1a-household10-active-read.yml
- .github/workflows/faro-v5-s4-w05-a2b0b3-fivestore-replay.yml
- .github/workflows/faro-v5-s4-w05-a1c2e-sql13-active-dev-read.yml
- .github/workflows/faro-v5-s4-w05-a2c0c1a-sql15-fivestore-semantic-readback.yml
- .github/workflows/faro-v5-w06-sql16-atomic-core.yml
- .github/workflows/faro-v5-s4-w05-a1c2d-fbs2v10-five-store-replay.yml
- .github/workflows/faro-v5-s4-w05-a2e0-sql15-reservation.yml
- .github/workflows/faro-v5-s4-w05-a2c0c1b-sql15-active-wal-readonly.yml
- .github/workflows/faro-v5-s4-w05-a2b0c0-active-read.yml
## B5
Revalidar las fuentes/test inventory y cada ruta en HEAD; READY separado RED_FIX tras guardia y autorización expresa del delta de oráculos (autorización previa exact19 limitaba cambios a preflight). Antes de publicar código, ensayar verificadores contra originales positivos y negativos: nombre sustituido, caso omitido, duplicado, fallo, error, skip, XML ausente, clase ajena; exigir rechazo. Preservar todos los controles preexistentes, en particular APK A2E0. CI sólo de diez rutas más guardia; cotejar originales e inventarios de nuevo y APK cuando corresponda. STOP ante fallo real o desviación; no expandir el paquete, no rerun de 9 ya verdes ni repetir M4B. No producción/Inicio/main/V4.4/G15/Auto/Noche. M4C y refinamiento visual pendientes. B6 de este RED_FIX NOT_RUN. Writer release esperado 4235.
