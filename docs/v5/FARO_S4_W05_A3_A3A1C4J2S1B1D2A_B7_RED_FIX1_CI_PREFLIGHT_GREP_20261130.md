# FARO V5 — S1B1D2A B7 RED_FIX1 y B1–B5 delta workflow

Fecha 2026-11-30; código 9ebb118efabe2963803d609f308a5cdb911781df; misma unidad S4_W05_A3A1C4J2S1B1D2A_MAINTENANCE_ROOT_OWNER_FOUNDATION_DEV.
**B7 RED_FIX; NO se declaró PASS de CI ni XML.** Corrige sólo falso positivo de la guardia local del workflow; owner Kotlin y 5 tests permanecen inmutables.

## B7 — evidencia de primera implementación y falla original

- Código B6 9ebb118efabe2963803d609f308a5cdb911781df: archivos nuevos exact3, fuente FileSql16DevRootLeaseOwner.kt blob 060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4, pruebas Sql16DevRootLeaseOwnerT2Test.kt blob a5aad3ef65bc404cfd0e862524a59f86d8363637, workflow .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2a-root-owner-foundation.yml blob a75b245dfeb68ee007b1c3ae31efc6b16dba552d.
- Preauditoría original docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2A_ROOT_OWNER_FOUNDATION_B1_B5_20261130.md blob ef8bd6644af3b246b2c0e5a8711f8095cfa88970, guard 46415711356 SUCCESS. READY exact3 emitido con guard 46415916227 SUCCESS. Guardia del código B6 46416182468 SUCCESS.
- CI Actions 46416182707 en 9ebb118efabe2963803d609f308a5cdb911781df: FAILURE durante paso de preflight local workflow, antes de JDK/Gradle/XML. Job 141839340469 registra FARO_PROTOCOL_PREFLIGHT_PASS con padre 642f9d60d9d5265e485c10d2d414240bbe4b8657 y luego grep dio match en línea 71: closed.compareAndSet(false, true). Exit code 1. No hubo artifact XML. Por lo tanto NO certificar 5/5.
- El grep genérico compareAndSet detectó un CAS de AtomicBoolean para close idempotente, no el CAS de puntero.

## B1 — delta y condición binaria

La regla del workflow era: grep -E compareAndSet|DurableRecord|FileActiveGenerationPointer|BootstrapJournal|GenerationSwitch|fun...withLease. Se requiere que no confunda AtomicBoolean.compareAndSet con el puntero. Única modificación autorizable: .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2a-root-owner-foundation.yml. Ningún otro código o test cambiado.

## B2 — comparación y reuse

No repetir D2A B1–B5 originales ni S1B0/B1C/B1D1 CI cerrados. V4.4 no define estas guardias CI, sólo aporta UX. Mantener source+tests exactamente como estaban y conservar todas las reglas de permiso y de exclusión real.

## B3 — investigación de alternativas

A: eliminar grep totalmente, DESCARTAR (quitaría una defensa). B: modificar AtomicBoolean fuente para agradar al grep, DESCARTAR (innecesario, fuera del alcance). C: restringir grep a APIs de puntero y llamadas pointer.compareAndSet / activePointer.compareAndSet y prohibir importaciones específicas, ADOPTAR. D: parser/AST Kotlin, REFERENCIA futura no necesaria en workflow limitado. Oracle Java 21 AtomicBoolean API https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/AtomicBoolean.html confirma CAS en memoria.

## B4 — corrección exacta

Permiso RED_FIX1 READY scope SOLO .github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2a-root-owner-foundation.yml. Cambiar el preflight propio del workflow para exigir permiso del commit anterior READY exact1 y diff de 1 archivo, manteniendo la misma unidad y la validación python faro-protocol-gate.py. Sustituir grep genérico por lista de APIs de puntero: FileActiveGenerationPointer|DurableRecord|BootstrapJournal|GenerationSwitch|pointer[.]compareAndSet|activePointer[.]compareAndSet|fun...withLease. Mantener JDK21, la orden Gradle de cinco tests originales, la validación XML tests=5 failures=0 errors=0 skipped=0 y artifact. No modificar Kotlin source ni test ni dependencias. Prohibido mezclar cambios funcionales y permiso en un mismo commit.

## B5 — adversarial y disposición

B5 GO solamente para FIX del workflow exact1 después de nuevo checkpoint documental + guard SUCCESS. Un grep fuente no es AST, no certifica ausencia de alias/importaciones ocultas; está complementado por revisión humana y permisos exactos. Si luego la CI Kotlin falla, registrar otro B7 RED_FIX de la MISMA unidad antes de escribir. Permiso no se amplía. D2A continúa DEV dormant, sin API de CAS, C4J1 no migrada; SQL16 ACTIVE, V2 productiva, pagos, stock real, Apply, Auto/Noche OFF.
