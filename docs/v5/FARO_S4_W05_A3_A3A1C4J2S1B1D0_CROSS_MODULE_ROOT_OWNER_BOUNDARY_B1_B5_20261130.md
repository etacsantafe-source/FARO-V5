# FARO V5 — W05 A3A1C4J2 S1B1D0: autoridad raíz entre módulos (B1–B5)

Fecha 2026-11-30 (Argentina). Rama work/s3-night-20261102. Baseline 8bd75a31a39a8de497b40fbe3070d2a34c3a29a1.
Unidad S4_W05_A3A1C4J2S1B1D0_CROSS_MODULE_ROOT_OWNER_BOUNDARY_DEV_AUDIT.

**Disposición: B1–B5 documental completo; B5 NO-GO para código, READY o B6 funcional.** Este documento no certifica CAS físico ni la seguridad de todos los escritores. S1B1C B7 anterior sigue PASS test-only XML originales 5/5 (CI 46408196222, guard 46408196014, guard final 46408755127) y no se repite.

## B1 — evidencia técnica y frontera efectiva

- v5/store/generation/build.gradle.kts, blob 50ca3806b25e3b323a2c093fdff67e5be54743db: declara implementation(project(":maintenance")). v5/maintenance/build.gradle.kts, blob b34dd444a36ff307cd6be5874584387af6365b65, NO depende de store/generation. Invertir esa dependencia causaría ciclo Gradle.
- Kotlin internal es visible dentro del módulo de compilación, no de cualquier módulo que comparta paquete. FaroV5Household16Evidence2DevJournaledCutover en store/generation, blob 54a708b51616d2744ae121b65c0e563da8b7e74d, es internal y tiene constructor private y campos root, channel, lease, gate, closedDevHost privados. Maintenance no puede acceder directamente a ese objeto por dependencia/visibilidad.
- C4J1 acquire, líneas 440–463: raíz toRealPath, finance9-dev-root.lock abierto NOFOLLOW_LINKS, unix:nlink=1, tryLock() una vez y objeto con channel/lease. requireLive, líneas 417–433: channel.isOpen, lease.isValid, closedDevHost y quiescence del material write gate. C4J1 permite ticket/journal VALIDATED y observaciones PRE/POST; NO publica active pointer.
- FileActiveGenerationPointer en Maintenance, blob 9b101a489819297ddf70406b990e5e5952de2a7b: compareAndSet compara ID sin sequence y publica vía DurableRecordDirectory. DurableRecordFiles, blob 608097f740bcbabf927db13bc18983e74df81c37, usa exists + ATOMIC_MOVE. S1B1C demostró en Linux runner que ATOMIC_MOVE reemplazó el archivo destino: no-replace NO probado.
- FileSql16WalIntentLedger en Maintenance, blob 8133a14a31cd7ab8e6291425ae688fdd8dd81862, líneas 350–416, ya incluye un préstamo READ_ONLY observeCanonicalWithBorrowedRootLeaseDevOnly: acepta ownerChannel y ownerLease desde un llamador, requiere ownerLease.channel()===ownerChannel y root lock solapado en la JVM. Su contrato histórico de lecturas no es autoridad de publicación.
- **Riesgo de identidad a investigar, no vulnerabilidad explotada afirmada:** la comprobación separada de (a) un lease válido unido a un canal y (b) ALGÚN root FileLock retenido en esa JVM no prueba por sí misma que ese lease pertenezca al fichero root. Test adversarial D1: owner genuino A retiene root, otro canal B retiene un archivo diferente; medir si la comprobación de solapamiento por sí sola puede ser un falso testigo. Esto NO demuestra que la ruta READ_ONLY haya escrito algo.
- MaterialWriteGate, blob 27dac274e63e228204e444a36b890a53c4572ff5, documenta explícitamente que el gate single-process no sustituye locks de dominio. Un callback closedDevHost() recibido del exterior es precondición de cooperación, no identidad irreproducible.
- S1B0 caracterización legacy XML23, S1B1A inventario 285 fuentes/cinco CAS ID-only, S1B1B contrato y S1B1C CI cinco tests originales son antecedentes certificados sólo en sus respectivos alcances, no reevaluarlos.

## B2 — reutilización, V4.4 y límites

V4.4 sirve como referencia de UX, no como fuente del protocolo root/SQL16. Reutilizar ActiveGenerationPointer(sequence,generationId), el FileLock auténtico de un único owner, ticket RESTORE C4J1, MaterialWriteGateQuiescence, journal y reglas de fallo cerrado. Mantener un solo root owner y evitar adquisición reentrante del mismo lock. No copiar el codec ni el editor de archivos a Store/Generation, no reabrir S0, S1A, S1B0/C ni W1-W4.

## B3 — fuentes primarias y alternativas

Documentación revisada 2026-11-30:
- Kotlin internal y definición de módulo: https://kotlinlang.org/docs/visibility-modifiers.html y https://kotlinlang.org/spec/packages-and-imports.html
- Oracle Java 21 FileLock y advisory/non-reentrant: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html
- Oracle Files: toRealPath, isSameFile, hardlinks y movimientos: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html
- Oracle BasicFileAttributes.fileKey, identidad no universal bajo modificaciones: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/attribute/BasicFileAttributes.html
- Android FileLock: https://developer.android.com/reference/java/nio/channels/FileLock

Alternativa A: Maintenance depende de Store/Generation. DESCARTAR (ciclo Gradle).
Alternativa B: exponer FileLock arbitrario o Boolean "ya tengo root" para CAS. DESCARTAR (no identidad).
Alternativa C: copiar el writer/códec en Store/Generation. DESCARTAR (fuentes de verdad duplicadas).
Alternativa D: reutilizar préstamo READ_ONLY del WAL Intent como autorización de CAS. DESCARTAR (identidad de lease raíz no concluyente).
Alternativa E: Maintenance define un RootOwner final con constructor privado, adquiere y conserva exactamente un canal+lease, lo vuelve titular exclusivo del CAS y lo usa C4J1 en vez de adquirir un segundo lock. ADAPTAR como candidato; no implementado.
Alternativa F: crear método privado de publicación dentro de C4J1 y delegar a Maintenance con capacidad de origen verificable, sin FileLock externo. INVESTIGAR: cualquier factory pública que acepte root/gate/closedDevHost falsificables limita la certificación de autoridad.
CREATE_NEW puede impedir sobrescritura por nombre, pero no hace atómica la escritura posterior de bytes ni asegura fsync del directorio: sigue pendiente investigación de crash/durabilidad.

## B4 — contrato verificable de interfaz y secuencia

Invariantes de futuro S1B1D2:
1. Un root real, un FileChannel y un FileLock; un único owner vivo. No duplicar acquire dentro de C4J1 ni aceptar token Boolean, raw FileLock, lambda de supuesta posesión o objeto reentrante para publicar.
2. Owner validado desde el lugar que abrió el canal y obtuvo lease auténtico. Mantener campos privados, bloquear alias, symlink/hardlink y reemplazo de path de lock en lo comprobable; fail-closed en plataformas sin prueba de identidad compatible. Evitar prometer exclusión contra escritores no cooperativos o reflexión maliciosa.
3. Admisión DEV host y ticket/operación/target/phase/pointer completo pasan juntas bajo quiescence; C4J1 VALIDATED NO es autorización SWITCH_PREPARED. Fase S1C y permisos específicos antes de switch.
4. Resultados separados REJECTED_PREPUBLISH, PUBLISHED_VERIFIED y AMBIGUOUS_RECONCILE. Crash después de publicar no puede generar segundo intento ni rollback automático hasta reconciliar estado durable y journal.
5. No modificar DurableRecordDirectory global sin contrato propio de publicación no-replace/durabilidad y regresiones. No conectar SQL16 ACTIVE, Apply, pagos ni datos reales.

Camino por unidades:
- S1B1D0: este contrato B1–B5, documental.
- S1B1D1: próxima preauditoría B1–B5 de test-only para collage de leases, root/alias, close, fork/callback, sin src/main, test JVM original en @TempDir. Debe usar su permiso READY exacto tras guardia, no heredar ninguno.
- S1B1D2: root owner único y migración C4J1 por fases, posible split de permisos/commits funcionales; sólo tras pruebas que realmente acrediten frontera y semántica de publicación.
- S1B2: convergencia de dos bootstrap null y tres switch/rollback/recover ID-only; sin cerrar eso el CAS nuevo no es exclusión global.
- S1C/S1D/S1E: política de fase, activación/recovery y aceptación global independientes.

## B5 — auditoría adversarial y disposición

B5 NO-GO para fuente funcional, READY o B6 de esta unidad. Riesgos: collage de locks de distinta ruta; host DEV respaldado por callback del caller; FileLock advisory; ATOMIC_MOVE sustituyó destino en Linux; CREATE_NEW no garantiza cuerpo completo ante crash; C4J1 no posee fase SWITCH_PREPARED; existen writers ID-only fuera de cooperación; lectura diferente de root/alias/inodo; Android/G15 no ensayado. Ninguna seguridad productiva se declara.

**D0 B1–B5 DOCUMENTADO; B6/B7 NOT_RUN.** Próxima S1B1D1 B1–B5 de pruebas test-only, sin READY hasta guardia y preflight. SQL16 ACTIVE, V2 productiva, stock real, pagos, Apply, Auto/Noche, G15 OFF.
