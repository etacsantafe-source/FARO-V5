# FARO V5 · P1 G1B1 · Core DEV: mismo lease + cierre verificado de sesión

Preauditoría B1–B5 **diferencial** sobre `0af61e872f045570bd394fcf640df46f49272f84`. Unidad `S4_W05_A3_P1_G1B1_CORE_DEV_SHARED_LEASE_CLOSE_DEV`. No es permiso READY, no activa producción.

## B1 — Hallazgos verificados en fuente
- `FaroV5V2CoreDevAuthority.kt` define `private FaroV5CoreDevRootLease` con FileChannel, tryLock y chequeos de inode, pero **no usa el mismo registro** `FileDevRootLease` empleado por Finance9 y SQL16. Es una segunda implementación del mismo root lock, no una garantía de lifetime compartida.
- `openWithLease` adquiere este shim antes de bootstrap. Cuando Finance9 es runtime, `financeOwnsGraph=false` permite grafo distinto bajo lease del runtime. Su catch puede llamar close legacy en `openSession`. `Session.close` revoca puertos y luego `graph.close()` legacy antes de liberar runtime/core lease, sin comprobar que los cinco stores cerraron realmente.
- `FileDevRootLease` conserva raíz canonical/fileKey, el mismo `finance9-dev-root.lock` y cuarentena con strong-ref; B7 7/7. `FaroV5GenerationStoreGraph.closeVerifiedDev` B7 57/57 con `StoreCloseUnverified`. Runtime Finance9 mounted y health B7 10/10 y 30/30. El resto de app y Household no puede asumirse cubierto.
- `FaroV5V2CoreDevRootLeaseTest` tiene 7 pruebas reales; `FaroV5CoreDevRootLeaseCharacterizationTest` 2 y `FaroV5V2CoreDevAuthorityTest` 10. El fixture Linux usa Bundled SQLite nativo, no Android emulator.

## B2 — Reutilización
Sustituir la clase privada de transporte Core por un shim mínimo sobre `FileDevRootLease.acquire(root, gate)`, conservando `assertLive()` y `close()`. No crear nuevo canal ni cambiar `SingleProcessMaterialWriteGate`, pointer, tickets, journal, SDK ni API productiva. Agregar un método interno de cuarentena explícita al runtime Finance9 para cuando el Core abre un grafo NO propiedad de Finance9 bajo el mismo lease prestado. No tocar flujos V1 ni `main`.

## B3 — Contrato de cierre y excepciones
- Sesión Core DEV debe revocar lecturas primero, luego llamar `closeVerifiedDev()` bajo gate WRITE para grafo propio, y SOLO liberar root lease después de cierre comprobado. Ante `StoreCloseUnverified`, llamar al dueño Core o Finance9 correcto para anclar el lease, no ejecutar `close()` ni reabrir en otro host; conservar error tipado y grafos. La sesión queda revocada incluso si falla el cierre.
- Limpieza de apertura posterior a creación de graph debe hacer igual verified close y quarantine antes de permitir al catch externo liberar runtime/core lease. Una falla de cierre se convierte en error tipado prioritario con error inicial suppressed. Errores ordinarios con cierre comprobado deben mantener liberación y capacidad de reinicio.
- La clase Core privada sólo delega identidad al `FileDevRootLease`; no hacer second FileChannel ni promover SQLite/SQL16. El sender externo conserva quiescence original.
- `FaroV5ActiveGenerationGraphOwner.open` antes de entregar graph y otros hosts con canales directos no están cubiertos: B5 NO-GO ahí.

## B4 — 4 rutas exactas y aceptación
1. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevCutoverRuntime.kt`
3. `v5/app/src/testV2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevRootLeaseTest.kt`
4. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-core-shared-close.yml`

Suite Core root 7 existentes + 2 nuevas = 9 (propiedad compartida y cierre en transacción SQLite con retención de FileLock); caracterización original 2 y `FaroV5V2CoreDevAuthorityTest` 10 sin cambios. Total XML 21/21, sin errores/omitidas. Prueba foreign OS process y no adquisición tras close incierto; reapertura sana tras verified close. CI Gradle testV2CoreDevUnitTest con Java21 y SDK DEV, guardar XML y APK DEV si se construye. Preflight sobre HEAD padre, revisión B7, guard SUCCESS.

## B5 — Disposición adversarial
**GO condicionado sólo para el dueño de sesión Core DEV y su relación con Finance9**, tras guard documental, READY exacto y CI original. Fallo no tipado de cierre debe envolverse en `StoreCloseUnverified` con graph retenido; ningún callback puede hacer upgrade READ→WRITE bajo gate. No modificar `FaroV5ActiveGenerationGraphOwner.open` pre-session ni CompositionRoot.
**NO-GO** global G1B, G2–G5 y P1: faltan selector de grafo/health V2, Household10–16, borrowers, pruebas host e interproceso integral API35, graph parcialmente abierto. SQL16 ACTIVE, V2 productiva, pagos, stock real, Apply y Auto/Noche OFF. No habilitar G15 físico ni cambiar main/V4.4.
