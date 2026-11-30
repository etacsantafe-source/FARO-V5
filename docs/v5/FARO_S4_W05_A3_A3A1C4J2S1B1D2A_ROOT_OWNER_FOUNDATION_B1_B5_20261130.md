# FARO V5 — S4 W05 A3A1C4J2 S1B1D2A · Foundation de dueño root DEV (B1–B5)

Fecha Argentina 2026-11-30; baseline dfecb2f926789c8ee0e09afebeadd46f1f2accd9; rama work/s3-night-20261102.
Unidad exacta S4_W05_A3A1C4J2S1B1D2A_MAINTENANCE_ROOT_OWNER_FOUNDATION_DEV.
**B5 GO EXCLUSIVO para construir un owner root con lease válido y comprobador de integridad DEV que NO tiene método de publicación de puntero, NO se usa todavía desde C4J1 y NO garantiza arbitraje global.** S1B1D2 entero sigue NO-GO para CAS, switch, rollback y SQL16 ACTIVE.

## B1 — evidencia, requisitos y límites verificados

- HEAD previo dfecb2f926789c8ee0e09afebeadd46f1f2accd9; S1B1D1 B7 PASS sólo caracterización: commit test 999774299a05ecb4de23ea1671fd4a7d7341cf7c, CI 46413903146 SUCCESS, XML original 4/4 artifact 15374479609, guard final 46414450128 SUCCESS; B7 docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D1_B7_PASS_ROOT_LEASE_XML4_20261130.md blob 1ba91c366a3be5867aafaa175a47b50e234dff92. Riesgos reales: FileLock vivo tras reemplazo de ruta, collage de lease distinto vs root lock en JVM, hardlink nlink 2, gates independientes. No repetir sus 4 testcases.
- FileActiveGenerationPointer.kt blob 9b101a489819297ddf70406b990e5e5952de2a7b: compareAndSet(expectedGenerationId,targetGenerationId) valida ID sin sequence; DurableRecordFiles.kt blob 608097f740bcbabf927db13bc18983e74df81c37 usa exists + ATOMIC_MOVE. S1B1C CI 46408196222 XML5/5 demostró que ATOMIC_MOVE reemplazó destino existente en runner Linux. Ninguna API nueva de pointer publish se autoriza hoy.
- FaroV5Household16Evidence2DevJournaledCutover.kt blob 54a708b51616d2744ae121b65c0e563da8b7e74d: C4J1 constructor private/objeto internal de :store:generation, channel+lease+gate privados, acquire en líneas 440–463, y requireLive/guarded 417–433; actualmente llega sólo hasta journal VALIDATED. No migrarlo durante esta subunidad.
- v5/store/generation/build.gradle.kts blob 50ca3806b25e3b323a2c093fdff67e5be54743db depende de :maintenance; maintenance/build.gradle.kts blob b34dd444a36ff307cd6be5874584387af6365b65 NO depende de :store:generation. El owner futuro va en Maintenance y C4J1 podrá depender de él sin ciclo.
- FileSql16WalIntentLedger.kt blob 8133a14a31cd7ab8e6291425ae688fdd8dd81862 tiene préstamo READ_ONLY con ownerChannel/ownerLease caller, NO autenticación de autoridad de escritura. Contrato S1B1D0 en docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D0_CROSS_MODULE_ROOT_OWNER_BOUNDARY_B1_B5_20261130.md blob 080c9e3881d2d30e4c8b2ee68a5354abea6ed0ec. No sustituirlo sin preauditar C4J1 y tests actuales.

Criterio D2A: un solo canal+FileLock sobre finance9-dev-root.lock bajo canonical root, sin raw FileLock escapable, no publicar puntero, y fail closed cuando ruta cambió, nlink>1, symlink, host DEV revocado, owner cerrado. El productor del FileLock será el propio objeto que lo retiene; no permite pasar un lease arbitrario del llamador. El test sólo prueba invariantes en @TempDir bajo JDK21.

## B2 — comparación V4.4 y reutilización

V4.4 no tiene CAS root SQL16 homologable; sirve de referencia de UX, no de arquitectura. Reutilizar SingleProcessMaterialWriteGate, FileChannel.tryLock, comprobaciones filesystem de C4J1 y Gradle Maintenance/JUnit5. NO convertir D2A en segundo propietario mientras C4J1 real siga poseyendo canal/lease: clase dormant, no enlazada a C4J1 ni app, sólo instanciada en pruebas aisladas. Dejar S1B0/S1B1C/S1B1D1 certificados sin repetir.

## B3 — investigación y alternativas

Fuentes primarias revisadas 2026-11-30:
- Java21 FileLock https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html: locks JVM no solapables; advisory para escritores ajenos.
- Java21 FileChannel https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileChannel.html: tryLock y force(true); no prueba fsync de directorio.
- Java21 Files https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html: toRealPath, NOFOLLOW_LINKS, move/symlink/hardlink; la ruta puede cambiar tras renombrado.
- Java21 BasicFileAttributes https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/attribute/BasicFileAttributes.html: fileKey único sólo mientras filesystem/files permanecen estáticos, no identidad universal.
- Kotlin internal https://kotlinlang.org/docs/visibility-modifiers.html: visibilidad por módulo, no runtime capabilities infalsificables.

Alternativas:
A) Añadir CAS nuevo directamente al FileActiveGenerationPointer: DESCARTAR (sin owner C4J1 ni no-replace).
B) Exponer raw FileLock o aceptar boolean/callback que afirma poseerlo: DESCARTAR (D1 collage).
C) Refactorizar C4J1 + owner + CAS + bootstrap en un commit: DESCARTAR (faltan fase, rollback y S1B2).
D) ADOPTAR DEV-ONLY: objeto root-owner final de constructor privado con factory acquire, posee file channel+lock, huella runtime fileKey de ruta root y lock, unix:nlink==1, NOFOLLOW_LINKS y gate quiesced, sin método para escribir. Una discrepancia de identidad lo inutiliza permanentemente.
E) POSIX openat/fstat o JNI para identidad descriptor-inode robusta: REFERENCIA futura, aún no disponible ni autorizado. D2A Java NIO no prueba fstat del descriptor ni elimina carreras TOCTOU.
F) Writer lease vía SQLite o mutex JVM: DESCARTAR como sustituto de FileLock cross-process.

## B4 — alcance congelado y prueba mínima

ÚNICAS tres rutas NUEVAS exactas para eventual B6 con permiso READY separado:
1. v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt — NEW src/main, clase pública final FileSql16DevRootLeaseOwner con constructor privado, companion acquire(storageRoot, SingleProcessMaterialWriteGate, closedDevHost), método assertFilesystemLeaseLiveDevOnly() sin callbacks de negocio, y close idempotente. Channel/FileLock privados, sin función para publicar puntero, sin getter raw de lock, sin operar journal, SQL, o pointer.
2. v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevRootLeaseOwnerT2Test.kt — NEW JUnit5 @TempDir Sql16DevRootLeaseOwnerT2Test, exactamente CINCO casos prefix s1b1d2a: exclusive owner+reacquire; instancia envenenada por rename+replacement; hardlink nlink envenena; host DEV revocado envenena; symlink root o lock rechazado antes de adquirir. Tests CI Linux no equivalen a Android.
3. .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2a-root-owner-foundation.yml — NEW workflow on push de estas rutas, preflight permiso del commit padre exact3 diff, Java21, :maintenance:test --tests ar.com.faro.v5.maintenance.Sql16DevRootLeaseOwnerT2Test, XML original exactamente (5,0,0,0), artifact incluso ante fallo. No cambiar build.gradle ni otras fuentes.

Matiz crucial: una clase pública con factory y callback closedDevHost() suministrado por caller NO autentica host real contra adversario que puede ejecutar código dentro de la app. La comprobación fileKey de ruta NO equivale a fstat de canal, por lo que tampoco es unión inmutable canal-inode ante carrera. Se autoriza únicamente componente DEV inactivo, no usar assertFilesystemLeaseLiveDevOnly() como permiso para CAS en D2B/D2C.

## B5 — auditoría adversarial y disposición

B5 GO muy acotado a owner inactivo con lock e integridad informativa, sin autorización de mutación, y CINCO tests nuevos originales. Root link alterado, hardlink, host revocado o lease cerrado deben dar excepción y envenenar al owner. Falta de unix:nlink o fileKey es STOP, nunca degradación. El método close es idempotente y la factory cierra recursos ante error.

B5 NO-GO para seguridad global, publicación CAS exacto, migración C4J1, verdadera admisión de host, no-replace/crash, SQL16 ACTIVE, Android/G15, S1B2 y S1C; cada tema requiere nuevo permiso.

B1–B5 PREAUDIT DONE, B6/B7 NOT_RUN. NEXT guard documental, permiso READY exact3 sólo tras guard verde, guard READY, B6 CI XML5 original, B7 y consumo de READY. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real y Auto/Noche OFF.
