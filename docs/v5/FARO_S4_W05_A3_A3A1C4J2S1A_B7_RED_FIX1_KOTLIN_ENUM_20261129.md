# FARO V5 — W05 A3A1C4J2 S1A · B7 RED_FIX1, enum Kotlin usado como valor

Fecha local 2026-11-29. Código observado 989d70897141a973a50261fe6f17422fb3a7319b. Unidad exacta S4_W05_A3A1C4J2S1A_SQL16_FULL_POINTER_RECOVERY_POLICY_DEV.
**B7 RED_FIX1 — NO PASS.** CI 46330800609 COMPLETED FAILURE, sin XML JUnit válido (Kotlin compileTestKotlin). Guardia código 46330800525 SUCCESS. Writer RELEASED epoch2415 antes de esta preauditoría. SQL16 ACTIVE, S1 global, pointer CAS real, rollback, writes, pagos, V2 productiva, Auto/Noche OFF.

## B1 — evidencia directa

- CI dirigida 46330800609, job 141559901183, SHA 989d70897141a973a50261fe6f17422fb3a7319b: preflight parent READY exact3 PASS, Java21 y SDK PASS; falla en la etapa JVM antes de ejecución de tests. Log original: Kotlin compiler NO_COMPANION_OBJECT, "Classifier 'enum class Decision' does not have a companion object, so it cannot be used as an expression". Gradle BUILD FAILED in 2m 1s. Paso de XML original SKIPPED. No decir 40/40 o 56/56 PASS.
- La causa está en la ruta nueva v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/Sql16FullPointerRecoveryPolicyDevTest.kt: \`private val d = Sql16FullPointerRecoveryPolicyDev.Decision\`. Es una declaración inútil que usa un tipo enum como expresión. No se utiliza \`d\` en las 40 pruebas ni en el código principal. El error también fue reproducido en Kotlin local mínimo como fallo del compilador; el log CI constituye evidencia final.
- Protocolo guardian 46330800525 SUCCESS; el diff original contiene exactamente las tres rutas autorizadas. No hay evidencia de fallos de comportamiento de la policy; sólo compilación no superada.

## B2 — reutilización y mínima corrección

Mantener sin cambios el archivo principal Sql16FullPointerRecoveryPolicyDev.kt, su lógica de N/N+1/N+2, la matriz replayFence con HEALTH_VERIFIED accepted=false y las 40 pruebas. Conservan B1–B5 del documento de reauditoría blob 4529717b3dc9b7c418a71769cbc5c71dd45e99e0, con guard 46330530796 SUCCESS, y permiso inicial exact3 que permitió compilar. No reabrir S0B1C2A/B/C ni W1/W2/W3. V4.4 es referencia UX, no aplica a corrección de sintaxis Kotlin.

## B3 — alternativas

- Corregir la declaración asignando un enum arbitrario: DESCARTAR por código muerto y semántica falsa.
- Cambiar la definición del enum en producción o su tipo: DESCARTAR; la interfaz actual es correcta y no hay error demostrado en esa ruta.
- **USAR** eliminación de la única línea sin uso \`private val d = Sql16FullPointerRecoveryPolicyDev.Decision\`. Kotlin requiere una instancia enum para una expresión, no el identificador de clase; documentación https://kotlinlang.org/docs/enum-classes.html . Sin dependencias o APIs pagas.
- Ajustar workflow dirigido exact3 a **RED_FIX exact2** (archivo test + workflow) para preservar preflight estricto parent READY, XML original y artifact. No expandir permiso.

## B4 — rutas exactas para RED_FIX1

1. v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/Sql16FullPointerRecoveryPolicyDevTest.kt — ELIMINAR exactamente la declaración inútil del enum. No alterar tests ni semántica.
2. .github/workflows/faro-v5-s4-w05-a3a1c4j2s1a-full-pointer-recovery.yml — preflight parent READY exact2, diff exact2, rutas exactas test + workflow; conservar JVM dos suites, counts 40+16 y parseo XML + artifact. No reescribir gradle, no bajar checks ni tocar programa principal.

## B5 — auditoría adversarial

Conservar negative matrix de replay fence después del runtime HEALTH_VERIFIED, full pointer ABA, rollback source N+2, overflow, foreign operation y fases no permitidas. Rechazar cualquier commit que toque fichero fuera de las dos rutas, que suprima una prueba o que declare PASS sin original XML parseado. No usar una aprobación anterior: exigir guard de este RED_FIX documental, nuevo permiso READY exact2, preflight parent y guard código por SHA.
**B5 GO sólo para intentar B6 de reparación de las dos rutas tras guard documental SUCCESS y READY independiente.** Si la CI resultante falla por otra causa, documentar RED_FIX2 antes de otro cambio funcional; S1A B7 permanece abierto.


## B7 — disposición formal RED_FIX1

B7 es RED_FIX, no PASS: el test Kotlin no compiló en CI46330800609. La única reparación admitida es eliminar la línea sin uso que trata Decision como expresión y adaptar el workflow de preflight exact3 a exact2. La nueva CI debe verificar los 40 tests nuevos y los 16 de S0A por XML originales antes de declarar PASS. S1B-E siguen sin READY.
