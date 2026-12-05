# P2 S1B: frontera exclusiva del puntero DEV
Unidad S4_W05_A3_P2_S1B_ISOLATED_POINTER_ROOT_DEV. Código base cc978bc78ff5c5866844204ec8e01b8c700a9cbc; guard 47124731209 y CI 47124731490 SUCCESS, XML6 verificado en docs/v5/FARO_S4_W05_A3_P2_S1B_EXACT_APPEND_B7_20261203.md. 

## B1 — delta
FileActiveGenerationPointer.compareAndSet es el publicador file-backed que reciben bootstrap, switch, rollback y recovery legacy; aún admite ID sin sequence. El append nuevo es interno pero acepta una raíz cualquiera si el lease/gate real coincide. Debe existir una raíz nueva que niegue el CAS legacy antes de cualquier publicación. FileBootstrapJournal y FileGenerationReplayFence tienen publicadores separados: esta unidad no cierra esos puertos ni monta hosts.

## B2 — reutilización
Conservar full pointer, inode/mtime, codec, no-replace y FileDevRootLease certificado. No tocar la arquitectura V4.4 (sólo referencia UX) ni copiar datos reales. Los seis casos previos se repiten únicamente por el cambio en la precondición del append.

## B3 — alternativas y proveedor
Reusar la investigación primaria del transporte precedente, más los contratos de Files.createTempDirectory, Files.notExists, Path.toRealPath y FileChannel.force de Java 21. ADAPTAR asignación privada exclusiva antes de exponer la raíz, reserva por basename léxico y canónico y segundo marcador durable privado. No requiere dependencia. DESCARTAR marcar la raíz existente o depender sólo de un callback/marker removible; DESCARTAR reescribir todos los coordinadores ID-only en este paquete. Aplicación acotada al proveedor Linux/JDK21 del transporte; Android no adquiere una API nuevo de escritura.

## B4 — rutas exactas y comportamiento
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPointerRoot.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileActiveGenerationPointer.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevExactPointerAppend.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevExactPointerAppendT2Test.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevPointerRootT2Test.kt
- .github/workflows/faro-v5-p2-s1b-isolated-root-directed.yml
La asignación crea un directorio nuevo, privado, bajo padre real existente no aliasado, con nombre reservado. Crea marcador nofollow exclusivo de tamaño fijo y fuerza archivo/raíz/padre. La clasificación legacy rechaza nombre reservado de la raíz pedida o su ruta real y cualquier presencia/estado incierto del marcador; lectura no cambia. El append requiere raíz canónica con nombre reservado, marcador regular de enlace único y contenido exacto, y coteja su identidad hasta el readback bajo el lease real. Los fixtures arrancan con un N=1 escrito por el codec; no introducir bootstrap funcional ni ampliar autoridad del append. No abrir SQLite ni solicitar Android en esta unidad sin host.

## B5 — GO sólo frontera de puntero en DEV
Pruebas negativas: legacy sobre root reservado directo y alias; marcador malformado o ausente no permite append; reemplazo byte-idéntico de marker en ventana del append se rechaza; raíces legacy normales y lectura no se rompen. Aceptación original XML con seis pruebas del transporte afectado y cuatro pruebas nuevas. No hay garantías frente a un binario legado sin el guard, actor no cooperativo capaz de modificar el árbol o elusión en journal/fence. No montar esta raíz en un host hasta auditar esos puertos y el bootstrap de copia autenticada. Sin cambios fuera de estas seis rutas tras guard y READY. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock, Auto/Noche y Moto G15 OFF.
