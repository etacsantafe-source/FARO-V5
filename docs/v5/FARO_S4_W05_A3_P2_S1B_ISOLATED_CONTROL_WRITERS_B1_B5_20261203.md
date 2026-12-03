# P2 S1B: frontera de los escritores de journal y replay fence
Unidad S4_W05_A3_P2_S1B_ISOLATED_CONTROL_WRITERS_DEV. Base 178e3686cefcc508bd9b6db2f0b4904770a23534, guard 47142611408 SUCCESS. B7 de identidad, append y frontera de puntero se conservan.

## B1 — delta
En el código auditado las tres transiciones mutantes de control todavía admiten el root reservado: FileBootstrapJournal.create, FileBootstrapJournal.compareAndSet y FileGenerationReplayFence.install. El coordinador heredado puede preparar rollback y mutar journal antes de fallar en el CAS de puntero. Un fence heredado también podría quedar instalado sin la evidencia de S1C. No se pretende que el guard detenga binarios ajenos o escrituras raw fuera de los publicadores de FARO.

## B2 — reutilización
Reusar la clasificación de root reservado certificada por nombre canónico y marker (sin inventar nuevo flag) y el comportamiento de lectura actual. V4.4 sólo orienta UX, no provee mecanismo compatible. Mantener reglas y codec de los árboles normales. Ningún permiso de writer DEV en este paquete.

## B3 — alternativas
La investigación primaria del paquete anterior (`docs/v5/FARO_S4_W05_A3_P2_S1B_ISOLATED_ROOT_B7_20261203.md`) se reutiliza: mismo Path.toRealPath/File.notExists, sin dependencia nueva ni cambio de proveedor. ADAPTAR denegación en el primer punto de las tres operaciones; DESCARTAR bloquear lectura o esperar al fallo de pointer CAS; DESCARTAR mezclar un permiso para escribir nuevo journal/fence con este cierre de rutas. No prometer que los constructores sean read-only: pueden materializar el directorio, pero no crear registros de control.

## B4 — rutas exactas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileBootstrapJournal.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileGenerationReplayFence.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevIsolatedControlWritersT2Test.kt
- .github/workflows/faro-v5-p2-s1b-isolated-control-writers.yml
Bloquear las tres mutaciones antes de comparar/leer para publicación. Preservar read/pending/isInstalled. Probar denegación directa, journal preexistente vía alias, fence sin marker pero en nombre reservado y legado normal e idempotente. Correr también los cuatro tests de FileBootstrapJournalT2Test afectados.

## B5 — GO acotado
GO después de guard y READY exact4; 8 XML originales esperados. Si una lectura legítima se rompe o se modifica metadata preexistente, no PASS. No habilita bootstrap, escritor de journal P2, PRE/POST, SQL16 ACTIVE, rollback, producción, Apply, stock, pagos, Auto/Noche ni G15. Siguiente dependencia separada: materializar de forma comprobable el bootstrap de la copia autenticada y ligar sus pruebas físicas al owner/operationId.
