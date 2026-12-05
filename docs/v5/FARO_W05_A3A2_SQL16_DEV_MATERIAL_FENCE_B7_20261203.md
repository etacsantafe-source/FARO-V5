# W05-A3A2 · Barrera durable SQL16 DEV aislado

## B7 — PASS 13/13, XML original
Unidad `S4_W05_A3A2_SQL16_DEV_MATERIAL_FENCE`. B6 `2b9655ef26ce76ca06a14f6ceafd2698be0e54e2` exact4, preauditoría `ff5fd5e186130af573b481954585318d4076e9a5` guardia 47171441552 SUCCESS, READY `152c106f28ecc5263be9b9623aababf467ade167` guardia 47171660259 SUCCESS. CI 47172088851 SUCCESS, job 144487886871; guardia del código 47172089006 SUCCESS. Linux/JDK21 DEV. El artefacto original 15757383842 corresponde al SHA exacto de B6. ZIP SHA-256 `63e10c3b8c13c48ed77aad56adc8da11c00ea75e3e62624cfb1bc344c0a64d76`, coincide con digest GitHub; XML `TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml` SHA-256 `fb1f96c27627c4df03103346611905af5886bb8199c1615bedaa5a0d97f4243f`. Descarga independiente, parseo y verificación: 13 pruebas, cero fallos, errores y skips.

- `p2AdmissionForeignThreadAndRevocationFailClosed` PASS
- `p2CutoverResumesAfterFreshProcessFindsDurableSwitchPointer` PASS
- `p2AdmissionWrongSealOrRootCannotOpenScope` PASS
- `p2CutoverRecoversPreparedThenResumesInterruptedRollback` PASS
- `a3FenceProcessDeathBeforePublicationLeavesRollbackAvailable` PASS
- `p2CutoverNeverRollsBackAnAcceptedWrite` PASS
- `a3FenceProcessDeathAfterFsyncNeverReopensRollback` PASS
- `a3FenceRecordsExactlyOneDurableReservationWithoutChangingStores` PASS
- `p2AdmissionPostAcceptsOnlyCanonicalPointerAndTwoJournalAdvances` PASS
- `p2AdmissionPreIsOwnerAndOperationBoundAndExpires` PASS
- `p2CutoverDoesNotAdoptUnknownPublicationResidueOrForeignOperation` PASS
- `a3FenceRejectsPreSwitchForeignOperationPointerAbaSealAndRevocation` PASS
- `p2CutoverSwitchIsIdempotentAndNeverAltersTheOriginal` PASS

Cuatro casos nuevos: reserva durable de registro único e idempotente, PRE/ABA/sello/operación/revocación ajenos rechazados, y dos muertes reales JVM antes/después de publicar. Antes permanece posible rollback; después se lo rechaza y un dueño nuevo valida la reserva. SHA-256 comprueba que el origen no cambió; en el caso positivo también se preservan todos los bytes de la copia preexistente y se añade exactamente un journal. Nueve regresiones P2 de las rutas afectadas, sin reabrir su certificación.

No abre host ni writer SQLite, no acredita una operación COMMITTED ni expone grant Apply. A3A2 CRUD y W05 quedan abiertos; no Android/API35 ni APK en esta subunidad Linux. SQL16/V2 productivo, pagos, stock real, Apply automático y Auto/Noche OFF; main/V4.4 intactos. Permiso consumido/BLOCKED, rutas vacías; liberar writer antes de esperar la guardia del cierre.

## Siguiente paquete: sesión material SQL16 DEV, todavía sin READY
El fence sólo prueba bloqueo durable de rollback; el cierre A3A2 sigue pendiente. La ruta P2 no admite usar un digest leído del propio sello como ancla independiente y el lease de verificación exige host cerrado. La apertura SQLite READWRITE puede cambiar WAL/SHM aun sin transacción de negocio; por eso debe ocurrir estrictamente después del fence.
Revalidar un único handoff que no libere ni reacquiera el lease entre mantenimiento y apertura, que fije el puntero completo y un ancla durable de la identidad de los cinco targets en la copia DEV, y que rechace revocación, alias, reemplazos y cierre incierto. Separar bytes inmutables (controles, sello e imagen SQL15) de cambios exactos esperados en main/WAL/SHM de los cinco targets SQL16, sin excluir directorios enteros ni reseal de datos desconocidos. Probar apertura real, muerte JVM, reapertura de las cinco bases, un recibo COMMITTED por AtomicApply, reintento y preservación SHA-256 de los originales antes de declarar habilitado el CRUD. Contrastar `Sql16DevBootstrapImage.kt`, `FileSql16DevRootLeaseOwner.kt`, `FaroV5GenerationStoreGraph.kt` y `RealityStore.kt`; no hay ruta READY heredada ni permiso Android/productivo.
