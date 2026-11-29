# FARO V5 — A3A1C4J1 · B7 RED_FIX1: nulabilidad del journal Kotlin

## B7 — RED_FIX1, NO PASS

Unidad `S4_W05_A3A1C4J1_SQL16_TICKET_VALIDATED_ONLY_DEV`; B1–B5 blob `18f6326152c3f5244055676c5af4bc97278cd3ec`; guard documental `46212805593` SUCCESS; READY exact3 `8e3d999512b965148e8a17df1771e7cc17fcb770` y guard `46212891069` SUCCESS.

B6 original `22321fbb79f20d83a5dfa79d782efa2e956ebfac` (tres rutas: owner SQL16 NUEVO, test NUEVO y workflow NUEVO), guard de protocolo `46213085924` **SUCCESS**. CI dirigida `46213085945` **FAILURE ANTES DE TESTS**: task `:store:generation:compileKotlin` marca `UNSAFE_CALL`, archivo `FaroV5Household16Evidence2DevJournaledCutover.kt:229`, acceso `current.phase` cuando `current` fue declarado nullable con `journal.read(...)`. Kotlin compiler exige receptor no nullable. Resultado original XML: **NOT_RUN**, 0/8 tests ejecutados; no existe XML (upload falló por ausencia de archivo), no atribuir 8 FAIL o 8 PASS. Guard del código prueba permiso, no compilación.

Corrección mínima permitida RED_FIX1: cambiar **solo** la inicialización en `advanceValidated` a una expresión elvis que devuelve `BootstrapJournalEntry` no nullable:
```kotlin
var current = journal.read(ticket.operation) ?: run {
    check(foreground() && journal.pending().isEmpty())
    BootstrapJournalEntry(ticket.operation, RESTORE, ticket.origin.generationId, ticket.target,
        BootstrapPhase.PREPARING).also {
        journal.create(it)
        afterJournalCreated()
    }
}
```
Mantener las dos transiciones PREPARING→STAGED→VALIDATED y revalidaciones exactas. No variar esquema, ticket, lógica de J0, `hasCompletedSelection`, tests ni workflow. En caso de crash simulado `Error` dentro de `afterJournalCreated`, el journal PREPARING se conserva y se reanuda sin segundo ticket. Test de crash y 7 tests restantes todavía requieren evidencia real.

Permiso READY de la **misma unidad** exact3 se conserva: B1–B5 VERIFIED, B6 READY_TO_IMPLEMENT, B7 PENDING_FINAL_AUDIT; `last_code_review` debe apuntar al SHA funcional `22321fbb79f20d83a5dfa79d782efa2e956ebfac` con resultado RED_FIX y este documento/blob. Guardia documental SUCCESS antes de otro B6. Al publicar el RED_FIX, solo se modifica la ruta:
`v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt`.

C4J2 SQL16 ACTIVE/cutover/read host, V2 productiva, pagos, stock real, Auto/Noche OFF. No tocar `main`, V4.4, S2, A1/A2 ni trabajo anterior certificado. En nueva CI, B7 PASS solo si compila y el XML original certifica 8/8 tests, guard SUCCESS y writer RELEASED.
