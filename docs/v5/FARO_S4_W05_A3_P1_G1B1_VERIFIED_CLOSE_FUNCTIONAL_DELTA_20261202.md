# FARO V5 · P1 G1B1 — cierre físico verificable y liveness sin ascenso

Base de lectura: 57a66258b3926dcfe03a024eea15e319291a5db8. Reutiliza el integral G1B, la precocción original y las certificaciones DEV SQL16 Owned/Borrowed y Observer. Alcance de esta decisión: primitiva de cierre y primitiva de liveness. El paquete de integración de hosts requiere su propia aceptación.

## B1 — Diferencial observado
- Reality, Commercial Evidence, Web Evidence y Auxiliary marcan `closed` después de que vuelve el driver. Reality también rechaza el cierre si hay transacción activa. Auxiliary notifica listeners una vez que su conexión cerró. Workspace marca `closed` antes de llamar al driver, por lo que un segundo `close()` puede ocultar la falla inicial.
- Web y Commercial abren la conexión antes de ejecutar su inicialización con gate, sin cleanup en el constructor cuando la admisión o inicialización falla. Workspace, Reality y Auxiliary intentan cleanup, pero hoy descartan su error. El grafo también descarta errores tanto al cerrar como al limpiar aperturas parciales.
- Finance9 hace `isCurrent` dentro de READ y chequea su FileLock sin ascenso. Sus entradas de montaje, recovery y close operan bajo WRITE. Household 12–15 abre y ejecuta sus fences bajo READ. Android DEV Core obtiene el lock físico antes de SQLite/journal, pero sus dos ramas de cleanup y su cierre normal dependen de que el grafo cierre realmente.
- Reproducción local aislada Linux/JDK21/Python: un segundo proceso queda excluido por el FileChannel owner. Un segundo canal JVM sobre el mismo inode recibe OverlappingFileLockException. Cerrar ese canal invalida el lock del kernel y el segundo proceso lo adquiere aun cuando `FileLock.isValid` del primer canal sigue true. Por eso un guard local diferente, un check de `isValid`, o compartir sólo el nombre del fichero no alcanza.
- El path físico también aparece en ActiveGenerationStorageLocator, las familias Household10/11/12/13/14/15 y los helpers de autorización/cutover. Cualquier declaración G1B global requiere demostrar que todo competidor de cada raíz admitida entra por el mismo registro anterior a FileChannel.open, o que la arquitectura excluye ese entry point.

## B2 — Reutilización
Mantener el lock `finance9-dev-root.lock`, el gate de cada host, la autoridad OWNED/BORROWED de Maintenance y el orden existente de cierre del grafo. Ninguna recreación de AtomicApply, journal, receipts o V4.4. La prueba nueva debe usar conexiones nativas y fakes de driver sólo para inducir un fallo verificable, además de una corrida física normal.

## B3 — Decisiones
Elegir una frontera de cierre explícita para transferencia. Intentar los cinco cierres aunque alguno falle, preservar el primer error y los demás y fijar incertidumbre acumulada. Un close repetido no debe convertir incertidumbre previa en permiso de transferencia. Conservar el comportamiento del close legacy y registrar sus fallas para que una comprobación posterior tampoco pueda certificarlas. Usar un tipo de fallo de cleanup compartido por los stores para que el host pueda diferenciar rechazo de apertura limpio de estado físico incierto. Cerrar constructor parcial en el propio store y conservar la causa primaria y la falla de cleanup. No interpretar la desaparición de WAL como prueba de cierre.
Mantener liveness exclusivo para los préstamos existentes. Añadir una variante de comprobación liveness con READ reentrante, bajo el mismo gate y con invalidación de identidad irreversible y sincronizada. Para adquirir/liberar un lease se mantiene orden gate → registro → canal, fuera de callbacks READ. Si se añade una raíz a cuarentena durante la integración, el objeto lease/graph debe quedar bajo referencia fuerte y sin permisos de operaciones nuevas. Un flag y un canal abandonado al GC son insuficientes.

## B4 — Paquetes y casos
1. **Primitivas**. Cinco archivos store, grafo, clase común de fallo de cleanup en contracts, FileDevRootLease, tests dirigidos de grafo/lease y workflow. Separar estos casos de caracterización legacy. Validar cierre normal con cinco descriptores, fallo del driver inyectado, errores múltiples y ordering, legacy seguido de cierre verificable, cleanup antes y después de inicialización parcial, liveness durante READ y exclusión con proceso externo. Verificar que los usos previamente autorizados de Maintenance y los casos OW/BORROWED impactados sigan funcionando.
2. **Hosts Finance9 y Android Core DEV**. Adoptar la misma reserva JVM, sustituir limpieza silenciosa en devolución normal y rechazo de mount, retener graph/lease cuando falle el cierre, impedir operaciones siguientes y demostrar adquisición externa sólo tras cierre comprobado. Mantener semántica existente de contención y autorización. API35 y APK DEV cuando se verifique la integración.
3. **Household y cierre G1B**. Aplicar la misma frontera a callers de lectura, Apply DEV y cutover que compiten dentro del mismo root. Mantener callbacks sin ascenso y probar segundo gate/proceso. Si exceden 20 rutas exactas, dividir por conjunto de propietarios sin emitir cierre G1B hasta que todos los entry points requeridos tengan B7.

## B5 — Disposición
GO de diseño para el paquete de primitivas, condicionado al cierre B7 de la caracterización y a un READY con lista literal, tests y CI revisados. No autoriza escritura de código. NO-GO para transferencia global de lease hasta integrar hosts, cerrar rutas de apertura fallida y comprobar exclusión JVM y de proceso. G2–G5 y SQL16 DEV siguen sujetos a sus dependencias. SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF.

### Rutas exactas candidatas a READY de primitivas
- `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/WebEvidenceStore.kt`
- `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/CommercialEvidence.kt`
- `v5/workspace/src/main/kotlin/ar/com/faro/v5/workspace/ConversationWorkspaceStore.kt`
- `v5/store/auxiliary/src/main/kotlin/ar/com/faro/v5/store/auxiliary/AuxiliaryDeliveryStore.kt`
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/kernel/contracts/StoreCloseUnverified.kt`
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraphVerifiedCloseTest.kt`
- `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/FileDevRootLeaseLifecycleTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-verified-close.yml`

### G2–G4, pretrabajo de sólo lectura
`FileSql16WalIntentLedger.observeCanonicalUnderIntent` ya suministra una fence vinculada a operación y selección. El comprobante de `FileSql16WalPhysicalVerificationReceiptDev` ya separa observación y publicación. El test G2 debe demostrar que la admisión depende de la vida de la autoridad y del full pointer, además de comprobar el recibo. La captura G3 tiene cinco bases y hasta diez sidecars independientes, es decir de 5 a 15 entradas físicas. El manifiesto debe registrar la presencia/ausencia de cada WAL y SHM y el conjunto no debe depender de la cifra fija de diez mencionada en el mapa preliminar. No hay permiso G2–G4 en este delta.
