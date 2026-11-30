# FARO V5 — W05-A3A1C4J2 · S1B1B contrato de CAS de puntero completo con dueño raíz (B1–B5, DOC ONLY)

Fecha Argentina: 2026-11-30. Rama `work/s3-night-20261102`; baseline `d4fa504eebd11a03a75e0e2867b3c0b8291edec8`.
Unidad: `S4_W05_A3A1C4J2S1B1B_FULL_POINTER_ROOT_OWNER_CONTRACT_DEV_DOC_ONLY`.

**DISPOSICIÓN: B1–B5 documental completado, B5 NO-GO para implementar o emitir READY.** No hubo B6/B7 funcional, nuevos XML ni Android; no activar SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, material writes, Auto/Noche ni G15. Este contrato no demuestra exclusión universal ni durabilidad ante corte eléctrico.

## B1 — evidencia, superficie real y objetivo binario

- S1B1A inventario fuente `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1A_ACTIVE_POINTER_WRITER_INVENTORY_B1_B5_20261130.md` (blob `d09694c181c7b883f34f68d9e0727464dde6bd73`), 285 fuentes main Java/Kotlin en cuatro módulos, cinco CAS directos (dos bootstrap en `ActiveGenerationStorageLocator`, tres switch/rollback/recover en `GenerationSwitchCoordinator`) y un publicador `FileActiveGenerationPointer`. No se probó cobertura de writers externos ni de reflexión; tampoco gate real de bootstrap.
- `FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b`: `ActiveGenerationPointer(sequence,generationId)`, pero API `compareAndSet(expectedGenerationId,targetGenerationId)` compara ID solamente. La prueba S1B0 B7 de *caracterización*, XML 23/23 CI `46336934544`, reprodujo ABA y bypass de FileLock: no es corrección.
- `DurableRecordFiles.kt` blob `608097f740bcbabf927db13bc18983e74df81c37`: `exists + move(ATOMIC_MOVE)` carece de garantía propia de CAS multi-proceso y no acredita fsync del directorio en el caso genérico. No sustituir este helper global en S1B1B.
- `FaroV5Household16Evidence2DevJournaledCutover.kt` blob `54a708b51616d2744ae121b65c0e563da8b7e74d`: el dueño C4J1 auténtico abre el `root.toRealPath()/finance9-dev-root.lock` con `FileChannel.tryLock`, verifica `channel.isOpen && lease.isValid && closedDevHost()`, usa el gate de quiescencia y liga ticket `RESTORE` a operación, origin full, target y hashes. **C4J1 hoy sólo VALIDATED**, no autoriza `SWITCH_PREPARED` ni switch real.
- `ActiveGenerationStorageLocator.kt` blob `1cae283898540c1aca167c2574d9721419ba51e3` acepta archivo lock de tamaño cero, NO una posesión de FileLock; tratar bootstrap `expected=null` en unidad posterior separada.
- `GenerationSwitchCoordinator.kt` blob `d6819bf17b5d45a365908257a31b7e2fdd39006f` compara IDs en switch/rollback/recover; hoy no sirve como prueba para CAS completo. Mantener contrato actual sin ampliarlo en esta unidad.

**Objetivo verificable del futuro CAS:** si `origin=(sequence, generationId)` no coincide EXACTAMENTE con el durable más reciente bajo el **mismo** owner raíz genuino y vivo, no escribir nada; una publicación válida debe ser única, monotónica, rastreable por operación y comprobable tras lectura. Aun cumpliendo esto, no alegar exclusión global hasta S1B2 y pruebas interproceso.

## B2 — comparación V4.4 y reutilización

V4.4 sólo es referencia de UX, no tiene autoridad para el root CAS de V5. Reusar `ActiveGenerationPointer`, root real y FileLock de C4J1, `MaterialWriteGateQuiescence`, ticket C4J1 autenticado, journal y política de transición existentes, y fixtures `@TempDir` de S1B0. No repetir S0B1C2B/C, S1A, S1B0, W1–W4 ni el inventario S1B1A. No introducir otro root owner, no tomar FileLock reentrante, no extender permiso BLOCKED.

## B3 — alternativas externas y selección

Fuentes primarias contrastadas el 30/11/2026:
- Oracle Java 21 `FileLock`: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html — es advisory en algunos sistemas, y un lock solapado en la misma JVM no es reentrante.
- Oracle Java 21 `Files.move`: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html — con `ATOMIC_MOVE`, reemplazo de destino existente depende de implementación. No equivale a no-replace.
- SQLite WAL: https://www.sqlite.org/wal.html — atomicidad por base, no como conjunto de bases adjuntas bajo WAL.

Alternativa A: comparación full seguida por CAS ID-only sin owner: **DESCARTAR** (TOCTOU/ABA). B: mutex/`@Synchronized` en proceso: **DESCARTAR** (otros procesos). C: `Files.move(ATOMIC_MOVE)` y `exists` usados como CAS: **DESCARTAR** (colisión de destino no excluida). D: método encapsulado en C4J1 con owner vivo, ticket, full pointer, gate y política fail-closed: **ADAPTAR** a DEV-only en S1B1D, nunca desde una firma que acepte `FileLock` o `Boolean isLocked` arbitrarios. E: publicación no-replace y sincronización de directorio específicas del proveedor de archivos: **INVESTIGAR** y demostrar con ensayos S1B1C antes de elegir implementador. No se certificó comparación externa de proyectos open-source equivalentes ni la semántica en Android: esa investigación complementaria queda pendiente antes de READY.

## B4 — contrato propuesto, sin código ni permiso

1. **Autoridad y encapsulación.** La operación futura sólo será invocable desde el C4J1 que adquirió `channel + lease` auténticos para la raíz canónica. Conservar ambas referencias *privadas*; validar en el interior `channel.isOpen`, `lease.isValid`, host DEV cerrado, gate quiesced, foreground presente, identidad de `root.toRealPath` y del archivo lock (sin symlink y un enlace) **antes** del tramo de publicación. Prohibido `Boolean hasLease`, `FileLock` sin procedencia y token público falsificable. No reacquirir el lock ya retenido.
2. **Identidad de transacción.** Exigir `operationId` RESTORE, ticket C4J1 firmado/autenticado con origin full y target, origen sellado, etapa target, hashes y journal exactos. Validar fase autorizada **por nueva unidad**; `VALIDATED` de C4J1 es insuficiente para un switch. Permitir `SWITCH_PREPARED` solamente después del contrato de fase S1C y nuevo permiso. `materialWritesAccepted` debe ser falso y el gate seguir cerrado.
3. **ExpectedFullPointer.** Tomar `expected=(sequence, generationId)` del ticket original. Dentro del mismo owner, comprobar `pointer.read()==expected` justo antes de publicar; `null` no pertenece a esta operación. `target != expected.generationId`, `nextSequence=Math.addExact(expected.sequence,1)`. Un ID que vuelve con distinta secuencia (ABA) es rechazo, no reintento.
4. **Publicación con no-replace verificable.** Probar secuencia exclusiva bajo *todos* los escritores cooperativos; bloquear colisión del archivo destino, sustitución, raíz cambiada y path alias; definir persistencia de archivo y directorio en filesystem soportado. Hasta esas pruebas, el contrato NO afirma un CAS físico atómico. No modificar `DurableRecordDirectory` genéricamente sin su propia preauditoría.
5. **Resultados y crash.** Diferenciar `REJECTED_PREPUBLISH`, `PUBLISHED_AND_READBACK_VERIFIED`, `AMBIGUOUS_RECONCILE_REQUIRED`. Lectura posterior debe confirmar la totalidad `ActiveGenerationPointer(nextSequence,target)` en el mismo root; si falla después de intentar publicar, **no** repetir ni rollback automático. Recuperación posterior debe distinguir expected original, next exacto con journal pendiente y puntero ajeno; sin comprobación inequívoca, STOP/READ_ONLY. Notificar listeners sólo tras publicación durable confirmada.
6. **Casos separados.** Bootstrap `expected=null`, rollback, reset, `GenerationSwitchCoordinator.recover`, host Android y transición SQL16 ACTIVE siguen bajo S1B2/S1C/S1D, no cubiertos aquí. Ninguna API legacy ID-only se declara segura por agregarse esta nueva operación.

### Contrato de pruebas futuro S1B1C (NO RUN)

Fixtures JVM `@TempDir` y al menos una prueba de dos procesos / dos instancias; validar: ABA secuencia distinta; root lease ajeno, inválido o cerrado; reentrancia misma JVM; root por symlink/hardlink; ticket/operación/target equivocados; fase VALIDATED vs SWITCH_PREPARED; foreground retirado; gate sin quiescencia; material writes aceptados; bootstrap null; overflow Long.MAX_VALUE; dos writes misma secuencia; sustitución preexistente; crash tras persistir y antes de avanzar journal; readback divergente; listener sin commit; writer legacy no cooperativo. Cada uno debe demostrar no escrituras o un estado inequívocamente reconciliable. CI y XML originales por SHA, guardia SUCCESS y autorización READY **nueva y de rutas exactas** antes de cualquier B6.

## B5 — auditoría adversarial y decisión

**B5 NO-GO funcional.** Persisten brechas: (a) writers ID-only sin protocolo global, (b) bootstrap null sin lease probado, (c) publicación no-replace y durabilidad de directorio sin certificación, (d) fase SWITCH_PREPARED y autoridad de root no transferibles desde C4J1 VALIDATED, (e) rechazo seguro de crash/reintento y (f) ensayos interproceso y filesystem Android pendientes. La preauditoría define interfaz y negativas, NO implementa ni prueba una solución.

**Próximo paso: S1B1C B1–B5 de fixtures/adversariales DEV-only; obtener guardia documental, luego permiso test-only individual para B6, nunca src/main ni SQL16 ACTIVE.** S1B1D raíz exacta y S1B2 cerco de writers se mantienen posteriores. V2 productiva, Apply, pagos, stock real, Auto/Noche OFF.
