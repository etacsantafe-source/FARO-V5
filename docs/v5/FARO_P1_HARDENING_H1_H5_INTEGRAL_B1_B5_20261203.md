# FARO V5 — P1 hardening H1–H5 · B1–B5 integral diferencial
Fecha: 2026-12-03. Unidad propuesta: `S4_W05_A3_P1_HARDENING_H1_H2_H3_TEST_ONLY`. Alcance únicamente Linux/JDK21 DEV; no P2, activación, Apply ni pagos.

## B1 — Evidencia verificable
HEAD de entrada `922f1d80b8d1def5e24b5d46a07973f649c9f1b3`; guardia P1 47091139073 SUCCESS. P1 G3A 5/5, G3B 6/6, G4 8/8, G5 2/2 (XML originales registrados en cierre G5). Están presentes `FileSql16DevRootLeaseOwner.stageSnapshotWithWalPolicy`, `stageOfflineCopy` y el fixture `Sql16DevOwnerOperationPhaseBindingT2Test`. Se copian MAIN/WAL/SHM vía descriptor y se validan hashes por archivo; la aceptación histórica compara estructura original, pero no hace un inventario SHA256 transversal de TODOS los originales materiales antes/después ni una regresión encadenada independiente. G4 caracteriza un crash y deja la carpeta sin reutilizar. CAS remoto observado RELEASED epoch 2843 en `faro-v5-writer-lock:writer.json`; el puntero del mismo HEAD declara 2844. El remoto prevalece.

## B2 — Comparación y reutilización
V4.4: no se le concede autoridad ni se modifica; AtomicApply/receipts/Undo y recovery históricos son contexto, no permiso de extender staging. V5 P1 ya autentica operación J1/INTENT, lease, epoch y hashes, separa originales del output, comprueba WAL y permite un fresh owner tras crash. Reusar EXACTAMENTE las primitivas actuales y fixtures desechables, sin nuevo store, snapshot loader ni API pública.

## B3 — Alternativas examinadas
(1) SHA-256 mediante `MessageDigest` JDK en test: USAR, cero dependencias y comparación binaria explícita. (2) hashes de estructura/inodos: ADAPTAR como evidencia adicional, no sustituyen bytes. (3) reabrir SQLite de originales para verificar: DESCARTAR, podría alterar WAL/SHM. (4) reusar carpeta que quedó de un crash o hacer GC automático: DESCARTAR, autoridad no persistida y riesgos de borrar evidencias. (5) agregar un protocolo de manifest sellado/reanudación: DIFERIR a auditoría separada, implicaría nuevo consumidor, nuevo contrato y otra autorización; no está justificado para el API in-memory DEV actual.

## B4 — Diseño unificado, rutas exactas y aceptación
B6 TEST_ONLY en exactamente:
1. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
2. `.github/workflows/faro-v5-p1-hardening-h1-h3-directed.yml`
Nuevo prefijo de pruebas `hardenP1*` (no ejecutar de nuevo los 637 casos previos):
- H1: digest SHA-256 relativo de cada regular file en árbol original, incluidos ambas generaciones MAIN/WAL/SHM, ticket, INTENT, journal, fences, selección y lock. Comparación pre/post en staging material positivo y en un WAL adversarial rechazado; originales sin abrir por SQLite y sin retoque.
- H2: continuidad ownership/lease + epoch autenticado + WAL offline + revocación irreversible del owner + fail-closed y recuperación por owner nuevo, usando root y salida desechables.
- H3: crash controlado ya implementado por child G4; constatar salida incompleta, aislamiento y no-reutilización al generar una nueva copia, sin borrar la abandonada. Reutilizar helper G4; no definir carpeta válida sólo por el prefijo temporal.
- H4: reconciliar el campo del puntero solamente con CAS observado, documentar origen no probado y prohibir epochs proyectados. Sin cambios de CAS/epoch remoto ni history rewriting.
- H5: guardia de B1–B5, READY estrictamente 2 rutas y una unidad, B6, CI propia con XML y SHA256 originales, B7, checkpoint y writer RELEASED.

## B5 — Auditoría adversarial y decisión previa
Fail closed: ninguna apertura SQLite sobre source, ninguna escritura a source, no autorizar reuso vía ruta ni borrado automático de abandonadas, no exportar lease/epoch, no pasar la copia a PRE/POST ni a Apply. Incompletas permanecen fuera del árbol y son diagnósticos NO_VALIDATED: retener para revisión, posible limpieza futura sólo con inventario, edad, prueba de no propietarios/lease y autorización separada, nunca al arrancar. Un directorio existente NO equivale a `OfflineStage` devuelto bajo autenticación en memoria. SHA-256 evidencia de igualdad al observar, no garantía contra escritor no cooperante en todo instante. No se afirma solución universal de orphan folders: si se necesitara consumo persistente, B5 actual es NO-GO hasta diseño de sello verificable y rechazo de árbol no terminado. GO CONDICIONAL para dos archivos TEST_ONLY después de guardia documental y permiso READY independiente. Permiso previo de G5 BLOCKED; no heredarlo.

## Resultados B6/B7
PENDIENTES. No atribuir PASS a estas pruebas sin CI dirigida, XML originales y revisión final.
