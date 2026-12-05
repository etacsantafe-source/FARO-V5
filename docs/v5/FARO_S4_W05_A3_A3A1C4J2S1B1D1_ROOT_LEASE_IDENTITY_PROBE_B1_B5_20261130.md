# FARO V5 — W05 A3A1C4J2 S1B1D1 · sondeo de identidad de root lease (B1–B5)

Fecha 2026-11-30 (Argentina). Rama work/s3-night-20261102; baseline b1d12f1e68223ff420182d4f8b1cb90e481a30e9.
Unidad funcional prevista: S4_W05_A3A1C4J2S1B1D1_ROOT_LEASE_IDENTITY_PHYSICAL_PROBE_DEV.

**Disposición B5 GO limitado exclusivamente a B6 test-only después de guardia y permiso READY independiente.** No se autoriza src/main, cambiar el verdadero owner C4J1, switch, writer productivo, SQL16 ACTIVE ni Android. El riesgo de lease/objeto suplantado no está mitigado: esta unidad sólo lo caracteriza.

## B1 — evidencia y problema delimitado

- S1B1D0 contrato cross-module B1–B5: docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D0_CROSS_MODULE_ROOT_OWNER_BOUNDARY_B1_B5_20261130.md, commit b1d12f1e68223ff420182d4f8b1cb90e481a30e9, guard 46413282840 SUCCESS. Dependencia store/generation -> maintenance sin inversa. C4J1 tiene root/channel/lease/gate privados y ticket VALIDATED; no CAS.
- FileSql16WalIntentLedger.kt blob 8133a14a31cd7ab8e6291425ae688fdd8dd81862, método observeCanonicalWithBorrowedRootLeaseDevOnly líneas 350–416. Comprueba caller ownerLease.channel===ownerChannel, ownerLease.isValid y solapamiento sobre root lock detectado en JVM. Esa conjunción por sí misma no certifica que el lease del caller bloquea el mismo inode que el path root. El objetivo es medir esa diferencia *sin llamar al método de aplicación ni modificar producción*.
- FileActiveGenerationPointer sigue ID-only (blob 9b101a489819297ddf70406b990e5e5952de2a7b); test anterior S1B0 reprodujo bypass y ABA. S1B1C Linux físico XML5/5 verificó interproceso FileLock cooperativo, CREATE_NEW, ATOMIC_MOVE replacement, registro incompleto y symlink-toRealPath (CI 46408196222; B7 guard 46408755127). No duplicar esos testcases.
- SingleProcessMaterialWriteGate.kt está en kernel/contracts MaterialWriteGate.kt blob 27dac274e63e228204e444a36b890a53c4572ff5. Sus instancias no son una credencial global contra otro gate/proceso.

## B2 — reutilización y V4.4

V4.4 es referencia UX y no tiene protocolo root SQL16. Aprovechar JUnit Jupiter @TempDir + JDK21, FileChannel.tryLock(), Files.createLink, Files.move y gate existente, sin dependencias nuevas. No tocar los cinco SQLite Cocina ni RDBMS; la suite sólo actúa dentro de un root temporal por testcase. No repetir S1B0, S1B1C ni trabajo B7 histórico.

## B3 — documentación externa y alternativas falsables

- Oracle Java21 FileLock https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html: no reentrante por JVM, advisory ante escritores no cooperativos.
- Oracle Java21 Files https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html: createLink/move/isSameFile y diferencia entre ruta e identidad física.
- Oracle BasicFileAttributes https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/attribute/BasicFileAttributes.html: fileKey no garantiza identidad eterna cuando cambian los files.
- Kotlin modularidad https://kotlinlang.org/docs/visibility-modifiers.html: internal no cruza proyectos Gradle.

Opciones: A parchear C4J1/ledger durante prueba -> DESCARTAR (permiso sólo test). B simular solapamiento con mocks -> DESCARTAR como evidencia física. C medir filesystem Linux real con root temporal, dos FileChannels y asserts negativos -> USAR en test-only. D asumir que gate de otra instancia controla la verdadera -> DESCARTAR; testear su independencia. No se reclama comportamiento Android ni poder contra malware/procesos que ignoren el protocolo.

## B4 — alcance congelado y acceptance tests (NO RUN)

Sólo DOS rutas NUEVAS exactas:
1. v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16RootLeaseIdentityProbeT2Test.kt
2. .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d1-lease-identity.yml

Clase JUnit 5 Sql16RootLeaseIdentityProbeT2Test con cuatro métodos originales, nombres comienzan s1b1d1:
- s1b1d1ForeignLeaseAndOtherRootOwnerCanSatisfyShapeOnly: @TempDir root FileLock genuino A y otro fichero+lease B. Demostrar que B es válido y está unido a su propio canal, que el probe tryLock(root) ve OverlappingFileLockException por A, **pero Files.isSameFile(rootLock,foreignFile) es false**. Esto prueba insuficiencia lógica de combinar ambos hechos, NO exploit del ledger ni CAS.
- s1b1d1RenamedLiveLockLeavesOldLeaseButChangesCanonicalPath: en Linux runner mover el fichero del lock retenido a ruta temporal, crear nuevo fichero bajo el nombre original, verificar old lease aún válido, root path ahora distinto inode (Files.isSameFile=false), y el nuevo inode admite otro lock. Sólo evidencia física de path replacement; sin claims de funcionamiento Android.
- s1b1d1HardlinkAliasesLockInodeAndViolatesSingleLinkRule: crear hardlink al lock de @TempDir, observar unix:nlink==2 y Files.isSameFile=true, borrar alias, comprobar nlink==1. Mostrar por qué regla nlink=1 del owner es relevante; no dejar alias.
- s1b1d1IndependentMaterialGatesDoNotFenceEachOther: crear dos SingleProcessMaterialWriteGate diferentes y demostrar que quiescence de gate A NO bloquea un write admitido por gate B (en otra hebra con timeout y cierre en finally). No afirmar identidad de host o exclusión multi-proceso.

CI en GitHub Actions Ubuntu+Temurin21: preflight protocolo en HEAD^ con permiso READY exact2 y rutas iguales, prohibir src/main, ejecutar sólo :maintenance:test --tests ar.com.faro.v5.maintenance.Sql16RootLeaseIdentityProbeT2Test. Verificar XML JUnit original exactamente 4 tests, 0 failures, errors y skips, nombres distintos s1b1d1, artifact original upload if:always. Fail closed en filesystem que no soporte las condiciones esperadas, no usar SKIP ni adaptar test para simular PASS. Sin scripts de producción, sin Android/G15, sin API paga.

## B5 — auditoría adversarial y disposición

GO acotado sólo de la implementación TEST-ONLY descrita y únicamente DESPUÉS de guard documental y permiso READY nuevo de dos rutas. No instalar mecanismos de publicación, no reconvertir caracterización de un fallo a PASS de seguridad; si el collaged witness resultara aceptado por un código real, abrir defect-specific review antes de tocarlo. S1B1D2 y S1B2 siguen NO-GO hasta root owner genuino, bloqueo de escritores legados, crash/no-replace/rollback/phase y nuevas pruebas.

B1–B5 DOCUMENTADO, B6/B7 NOT_RUN hasta permiso. NEXT guard documental -> READY exact2 separado -> guard READY -> B6 test-only -> CI XML4 -> B7 de caracterización y consumir permiso. SQL16 ACTIVE, V2 productiva, Apply/pagos/stock real, Auto/Noche, G15 OFF.
