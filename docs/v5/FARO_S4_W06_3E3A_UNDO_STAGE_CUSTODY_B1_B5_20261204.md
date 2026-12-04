# W06-3E3A · Custodia exclusiva de la etapa de Undo (DEV)
Base: c099e197f93920760103f68632ed70043f026107; guardia documental 47420549383 SUCCESS. W06-3E2 B7 3/3. T17 sigue abierto.

## B1
Reality v17 tiene ledger recíproco append-only, origen v2 verificado y Review nueva. No tiene ruta de montaje admisible: `W06RealityWitness` exige el pin POST de SQL16 y su bootstrap; los montajes existentes y FBS2v13 rechazan 17. Verificado en FileDevRootLease, FileSql16DevRootLeaseOwner, RealityW06DevUndoLedgerSchema y B7 3E0. Desactivar esos rechazos mezclaría nuevas tablas con lectores que no las interpretan. Necesitamos una custodia física distinta para la copia inactiva; un callback que dice “está cerrada” no prueba raíz, lock, ABA ni archivos.

## B2
Conservar exclusión, cierre y recibos de V4.4 como comportamiento, sin modificar V4.4. Reutilizar FileDevRootLease (FileLock real, stamp del préstamo sincrónico, gate y quarantine) y la forma de cinco inodos de W06-2B2C1. No reutilizar pin/rutas de Apply original, grants, ni la autoridad de un plan APPROVED.

## B3
Alternativas: prestar testigo POST 16 (descartado: distinto perfil y apuntaría al original); confiar en Path/booleano (descartado: no asegura identidad ni exclusión); hacer una prueba tipo FileDevRootLease con pin canónico y digest exacto esperado desde el staging verificado (seleccionado). Ver el contrato de FileLock: exclusión de participantes cooperantes, no garantía frente a escritores externos que ignoren lock. La prueba devuelve evidencia física, no autentica por sí sola la procedencia del contenido SQL. No aceptar un hash leído del mismo archivo como autorización; el futuro staging deberá suministrar su digest previamente ligado al handoff legítimo.

## B4
Rutas exactas:
- v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt
- v5/kernel/contracts/src/test/kotlin/ar/com/faro/v5/maintenance/W06UndoStageWitnessTest.kt
- .github/workflows/faro-v5-w06-dev-undo-stage-witness.yml

Perfil Linux/JDK21 aislado, raíz prefijada faro-w06-undo-stage-, subdirectorio stage, pin exclusivo .w06-undo-stage-pin. Pin v1: cabecera, hashes UTF-8 de source/target, ambas secuencias positivas (id distinto), identidades de raíz/directorio y cinco DB en orden canónico. El digest esperado cubre estos campos; validar atributos con NOFOLLOW, nlink=1, inodos todos distintos y directorios canónicos. Snapshot del pin (inodo y digest) y las cinco identidades se vuelven a comprobar en cada uso; cualquier desacuerdo material envenena ese testigo aun si luego se restaura el pathname. Funciona únicamente con el mismo gate, hilo y borrow stamp; el puntero del usuario tiene que ser exactamente igual. Sin SQLite, abrir ficheros de datos, despertar runtime, activar generación, crear grants ni mover punteros; sin cambio al testigo legado. La futura validación de esquema/origen, creación del pin por el staging, sidecars, conexión cerrada verificada, permisos duales y COMMIT quedan fuera de este checkpoint, no se dan por satisfechos.

## B5
GO acotado a custodia física / 4 pruebas Linux: raíz de prueba válida y libranza al terminar, puntero o digest ajeno, archivo reemplazado con restauración y testigo envenenado, gate/hilo/préstamo ajenos y hardlink. Verificar que no cambia ningún DB. No alegar aislamiento contra escritores ajenos al protocolo. T17 y aceptación global siguen NO RUN; W07 BLOCKED.
