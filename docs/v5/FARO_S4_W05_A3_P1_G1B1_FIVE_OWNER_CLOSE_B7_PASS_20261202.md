# FARO V5 · P1 G1B1 · cinco almacenes, cierre verificable DEV

## B7 — PASS DEV JVM del grafo y probes comunes
- B6 `239b01008e80b5c56ff417c0706f0a4f5eea3ceb`, 12 rutas exactas sobre READY `fe81d808e866e6065c5a2535ba78fc0acdd3f479`. Guardia READY 46823804937, guardia B6 46824389095 y guardia del checkpoint de espera 46825150423 SUCCESS.
- CI dirigida 46824389040 SUCCESS. Artefacto 15577454549 descargado y verificado por SHA-256 `b2d554d07b437f37ddee9a429fc0907f9629cd18a380d4cc3aacb9bbfdd50129`. Siete XML, 57/57 pruebas, cero fallas, errores u omitidas.
- Cinco casos nuevos del grafo: cierre de Reality, Commercial Evidence, Web Evidence, Auxiliary y Workspace con SQLite real y reapertura; cierre incierto bajo transacción Reality que permanece incierto después de cleanup legacy; fallo de admisión tras abrir Web que conserva la causa y permite reabrir; cierre legacy de cuatro stores; acumulación de fallos suppressed. Se preservó la caracterización previa en 3 casos impactados.
- Los adaptadores cubren Bundled en los cinco propietarios y los probes comunes Active, Staged y Finance9 sealed. Se mantienen el flag de apertura y los drivers externos inyectables. La comprobación de descriptores en fixtures cubre las rutas nominales de DB y sidecars. La frontera de statements nativos se verificó aparte en el B7 de vida de recursos.
- Afectados: V2 graph 17, Finance9 preflight 12, Reality staged preflight 6, Auxiliary gate 3, Workspace schema 4, Evidence constructor 7.
- El permiso se consume. Transferencia de exclusividad y exclusión entre hosts siguen B5 NO-GO, con gaps en `docs/v5/FARO_S4_W05_A3_P1_G1B1_HOST_LEASE_CLOSE_DELTA_20261202.md`. Sin nuevo API35, APK, G2–G5 o P2–P6. SQL16 ACTIVE y flags productivos OFF.

| Suite | Pruebas | SHA-256 XML |
| --- | ---: | --- |
| FaroV5GenerationStoreGraphCloseCharacterizationTest | 8 | `b3509d3513120c627bd4227ea503f4a2b11d25f2d1311ade7ae8ef4d4da91e30` |
| FaroV5GenerationStoreGraphV2T2Test | 17 | `99e8b19984cfd9da4234cf941fe3b8ad3d5fc4fcac8ed3c9adfdaf7b14bc8507` |
| FaroV5Finance9DevCutoverPreflightTest | 12 | `d5d4e0a541baf384255773ec34eb36032e484d6c77de7ce84668807ab635f6e4` |
| StagedSqliteFourVersionPreflightT2Test | 6 | `c7d01ff6c063a7ac2128cb76401dcfd0c9f6351c97f7b7fc3c0816fef0023db7` |
| AuxiliaryMaterialAdmissionT2Test | 3 | `994b3e48eb818ba8e1624a3b1c45a4e098b690aea71048ca4e6b20068d1d4a5f` |
| WorkspaceExistingSchemaT2Test | 4 | `6af198a20f6449f514853fb50a772974fd22927c2b38e3bdd3ca9fd035777d4b` |
| EvidenceConstructorCleanupT2Test | 7 | `842de278179c10eccf2f69a7902f09ea8be91e1068e0ae57b8538fa4ae33a77d` |
