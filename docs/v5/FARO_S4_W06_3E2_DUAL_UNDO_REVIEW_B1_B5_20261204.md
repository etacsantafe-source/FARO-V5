# W06-3E2 · Una nueva Review para revertir ambos owners
Base 6acafdbf038658611756327bc3b3741258315d43; W06-3E0 y W06-3E1 3/3 cada una, T16 comprobado. No sustituye B7 de T17.

## B1
El testigo sólo de lectura verifica a qué compra y EXPENSE corresponde el COMMIT. No hay Review nueva que fije esos dos objetos y el destino independiente. Catálogo actual v5/spec/generated/contract-baseline.tsv línea 237: N-016/undo.execute/undo-coordinator REALITY_MUTATION BINDABLE, existente. El BindingRegistry no admite registrar un segundo binding global del mismo id; ApplyPlan sí permite dos nodos del mismo contrato con nodeId únicos. Esta unidad prepara el plan, no añade binding global ni ejecutor. Los facts de revisión deben venir de dos lectores de owner, no de la presentación.

## B2
Reusar comportamiento V4.4 de Review nueva para Undo, y PreparedPlan canónico de W06-1; no reutilizar payload de Cocina/Planning que encapsula un único origen y transporta token de Workspace. Adaptar evidencias exactas del origen v2 y dos reportes tipados (compra y gasto). Un único fingerprint preserva atomicidad lógica, no sustituye la transacción real.

## B3
USAR payload con namespace propio y digest canónico, exigir reconstrucción exacta desde facts independientes; no exponer token de Workspace ni crear un nuevo catálogo. El SHA-256 y la canonicalización usan CanonicalHashBuilder y su contrato existente, no una operación nueva; para compensación de negocio https://learn.microsoft.com/en-us/azure/architecture/patterns/compensating-transaction. DESCARTAR dos Approve o payload viejo que pueda reconocer un host existente; no convertir scope de revisión en autorización. La identidad de negocio depende del receipt original, fija para ese Undo; cambiar destino/versions altera fingerprint, invalida la aprobación pero no crea otra identidad.

## B4
Rutas exactas:
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoReview.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt
- .github/workflows/faro-v5-w06-dev-undo-review.yml
Perfil interno DEV: dos facts de los owners deben coincidir con testigo verificado en principal, objetos, monto, cuenta, moneda y el mismo destino DEV (ID+seq, distinto de origen); versiones observadas no se heredan. Plan ordenado household→finance con stamps y payload roles separados, uso de N-016 exacto. Validar los dos nodos contra re-preparación. Prueba sobre origen vivo W06 v2 en stage y Workspace SQLite DEV real, con una Review PENDING/APPROVED y ninguna mutación en Reality. No persistir acl, no abrir anfitrión ni autorizar la ejecución.

## B5
GO acotado a 3 pruebas dirigidas: orden/identidad y una sola Review persistida, no reconocida por codec legacy, sin mutar ambas filas; rechazo de datos cruzados o cantidad monetaria/cuenta incompatibles; aprobación stale por nueva revisión y por ABA de puntero destino, con dedupe original estable. Sin nueva autoridad ni cambios de producción. Runtime de Undo, pruebas físicas de revocación/COMMIT, proyecciones y restore del ledger nuevo siguen NO RUN. W07 BLOCKED.
