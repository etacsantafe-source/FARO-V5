# W06-4A · Ingresos DEV diferenciados Chat/SmartCompra y faltantes de matriz
Base funcional a79c69b7b770bb1bbf321719cd7430a0be637ea8 y B7 de la composición Undo 3E4C en este checkpoint. W06 global no se declara aquí.

## B1
W06 original ya enlaza compra y gasto en SQLite real por PinnedW06Host. La revisión, root, COMMIT de dos owners, idempotencia, crash, WAL y Undo autenticado tienen evidencias anteriores. T11 exige dos entradas distintas, no llamar dos veces al mismo comando etiquetado. Chat porta payloads propuestos y SmartCompra resuelve una selección tipada contra su owner. El IntentKey vigente usa principal, generación completa y referencia, no el canal. T03 requiere fallo real de primer binding. Completar además el caso Finance revocado tras Review/antes de APPLYING, distinto de la expiración tardía ya verificada.

## B2
Reusar lección V4.4 de efecto+receipt indivisibles, sin tocar V4.4. Usar contratos HouseholdManualPurchaseReview y FinanceEntryRecordPayload, la normalización, Workspace y autoridad ya certificados del PinnedW06Host. Ninguna ruta llama dos Apply, crea policy ni altera stock/finanzas productivas. No usar maestro W05 para producir efectos W06.

## B3
Descartar cambiar la app productiva, dos chats con el mismo stub, texto libre remoto o exponer Apply por los adapters. Dos puertos JVM DEV: Chat valida dos payloads por decode/roundtrip; SmartCompra pide al owner su selección y verifica generación completa, principal y objeto exactos. Resolver un único Review con facts actuales y compartir receipt, sin aceptar referencia igual con fingerprint distinto. Android no se toca; no afirmar click UI ni API35 en este paquete.

## B4
Rutas exactas:
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06Intake.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w06-dev-matrix-intake.yml

Dos intakes sólo llaman submit del host DEV pinned; el mismo Workspace seleccionado es el coordinador. Verificar ambos órdenes con una Review auténtica y un solo COMMITTED/receipt. Rechazar payload malformado, hechos de compra distintos y selección fuera del scope, preservando primera Review. Fallo físico primer binding sobre colisión preexistente: preserva fila y no cambia Finance, grants usados, stock ni receipt. Revocación Finance real por CAS después de la aprobación, sin entrar a APPLYING ni ejecutar.

## B5
GO a 4 pruebas originales: convergencia con ambos órdenes; conflicto/malformado; primer binding aborta; Finance revocado después de Review. Matriz reutiliza XML originales de unidades anteriores sólo donde realmente cubren el caso, no repite trámites ni deduce un PASS agregado. W07 BLOCKED y producción OFF.
