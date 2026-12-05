# W05-A3A2 · Ancla durable de reapertura SQL16 DEV

## B7 — PASS 9/9, XML original
Unidad `S4_W05_A3A2_SQL16_DEV_TARGET_PIN`. Base `227ddd632570c987e6d937f8c6dc9ae12b54ef24`; preauditoría `7b6249e872cebb4e8895cb66cb0b722c5a93cf28` guard 47177607342 SUCCESS y READY exact5 `922139ec20aa3e0475ed10eb75e1e3bc2878871e` guard 47177828363 SUCCESS.
B6 `ecf0ceb0fa355939150a4064c83962335cd8a7b9` guard 47178264370 SUCCESS; CI 47178264721 falló compilación por checkpoint ausente en una llamada. Primera corrección `55374467bbdbba60a6f3da5da1d2d1c13d5e55e4` guard 47178871537 SUCCESS; CI 47178871554 XML 8/9, aserción de hash físico incorrecta al configurar WAL (ver los dos RED_FIX). Corrección final `bd8007f9fcca6718cee744e1fa5c56031cfc4b0f`, guard 47179816203 SUCCESS, CI 47179816338 SUCCESS, job 144515632980.

Artefacto original 15761303351 asociado al SHA final. ZIP SHA-256 `7e5fdf5bbd27417f91b74546fa78278d6885d595542fdbaa01c613d765443a82` coincide con digest GitHub; `TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml` SHA-256 `d17b47c23297bccb7f082719a19f3dd01f6419b873140b5cf4a0f021a6a35278`. Descarga, cálculo y parseo independiente: 9 tests, 0 fallos, 0 errores, 0 skips.

- `a3PinRejectsForeignExpectationAndRevokedOwner` PASS
- `a3PinRejectsSameBytesDifferentTargetInode` PASS
- `a3FenceProcessDeathBeforePublicationLeavesRollbackAvailable` PASS
- `a3FenceProcessDeathAfterFsyncNeverReopensRollback` PASS
- `a3FenceRecordsExactlyOneDurableReservationWithoutChangingStores` PASS
- `a3PinRejectsLinkedSidecarExtraAndChangedSource` PASS
- `a3PinRequiresDurableFenceAndPublishesAnExactIdempotentAnchor` PASS
- `a3FenceRejectsPreSwitchForeignOperationPointerAbaSealAndRevocation` PASS
- `a3PinReopensFiveSqliteStoresAfterWalOnlyCommitAndProcessDeath` PASS

Resultado: pin vinculado al fence, raíz, archivo del puntero, operación y cinco inodos sobre Linux/JDK21 DEV. Tras parada real de JVM, una copia sin sidecars no ve el dato del fixture y la reapertura WAL-aware sí. Se verificaron versión, quick_check y claves foráneas de las cinco SQLite; originales inmutados. Se rechazan sustitución por mismos bytes con otro inodo, alias, extras, origen modificado, digest ajeno y revocación. Mantener prueba fuerte de P2 y no otorgar escribir por solo poseer el pin. No es recibo de negocio ni host productivo; A3A2 y W05 continúan abiertos.

## Siguiente unidad de A3A2: sesión Household DEV y primer receipt real
Rutas a revalidar: FileSql16DevRootLeaseOwner y FileDevRootLease (el dueño y el lock no cambian), FaroV5GenerationStoreGraph (un solo grafo, cierre verificado de los cinco stores), RealityStore y RealityHousehold16KitchenSchema (perfil exacto 16, sin migración al abrir, fila de receta y sus ingredientes unidas al receipt por FK diferida), y S4W05StockConsumptionDevApplyHost sólo como patrón de aprobación, no como autorización reutilizable. El catálogo ya distingue recipe.save, recipe.delete, meal.plan y meal.cancel.
No llamar a requireLive() desde la sección compartida de withMaterialWrite: intentaría elevar read lock a write lock. Separar verificación inicial/toma de custodia bajo quiescencia, comprobación de lease por requireLiveForMaterialAdmission dentro de la transacción, guardia final y cierre exclusivo antes de devolver custodia. Si hay cierre parcial incierto, cuarentena sin liberar el lease. No adaptar el pin a un digest leído de su propio disco; hace falta expectativa desde un origen confiable también al reanudar el runtime.
Primera operación candidata recipe.save, con plan canónico, review y confirmación explícita; usar ApplyTransactionExecutor + ApplyRetryReceiptGate/ApplyRecoveryResolver. El receipt COMMITTED debe salir del flujo real, no de un INSERT del test, y mantener FK a la misma transacción Reality. Negativas: revocación, puntero/version stale, owner ajeno, doble intento, cierre parcial, muerte después de commit y antes de reconciliar Workspace; no cambiar inventario, pagos, finanzas ni originales. Este registro no otorga READY ni habilita SQL16 productivo/Android.
