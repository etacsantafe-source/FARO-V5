# FARO V5 · G1B1 · selector y health común Core DEV
Unidad `S4_W05_A3_P1_G1B1_CORE_DEV_SELECTOR_BORROWED_CLOSE_AND_LIVENESS`, base `acd0bc0350624be69c9f4ceb67fd9aa6adb65ffe`. Requiere B7 del probe STAGED.
## B1 — delta real
Core DEV toma FileDevRootLease propio o presta al runtime Finance9 y ya tiene cierre verificado de sessions. Aun así, sus rutas de bootstrap y health prestado usan graph.use legado; el selector común cierra por graph.close() al rechazar health. openSession evalúa coreRootLease.assertLive tras adquirir el grafo pero antes de su bloque de limpieza y openWithLease puede liberar raíz si una incertidumbre se propagó en causas/suprimidas. Su ready revisa full pointer pero no siempre liveness física. La vía shipping en FaroV5ActiveGenerationGraphOwner.open no se cambia y el inspector post-switch F2 no comparte estos callers (queda aparte).
La inspección adicional contra HEAD mostró que el selector Planning8 llama al opener de generación `reopenVerifiedActivePlanning` y éste todavía cierra legado **antes de devolver un grafo** si falla el pin/health. No alcanza con envolver en app. El alcance crece en una ruta real: `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`. No tocar los callers legacy; añadir opt-in temprano de cierre comprobado únicamente para las entradas bajo el owner Core DEV (incluida la rama Finance9 montada por Core), y degradar ningún cierre incierto a health falso.
## B2 — reuso
Cierre verificado de cinco owners y tipo StoreCloseUnverified, guardias de préstamo de H12/H13, lease de Core y Finance9 existentes. V4.4 no tiene el mismo contrato; no crear lock adicional.
## B3 — cambio uniforme acotado
Entrada DEV especializada del selector con full pointer y callback de lease mantenido por el caller; preservar método shipping y semántica V1. Health Graph V2 y fallas de inicialización: cierre comprobado, no false PASS ni rollback si quedó cierre incierto, retener en el propietario real de raíz (Core o Finance9). Mantener las causas suprimidas sin convertirlas a health falso. Cubrir liveness desde el montaje dentro del try y en el predicado de sesión. No devolver permisos de lease ni modificar transiciones, flags, perfil/schema ni contratos DEV existentes. Case V1 conserva su cierre de cuatro stores sin atribuirle el de cinco.
## B4 — exact6
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/FaroV5ActiveGenerationGraphOwner.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevCutoverRuntime.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/app/src/testV2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevRootLeaseTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-core-dev-selector.yml`
Java21 pruebas dirigidas V2CoreDev 13 RootLease (11+2), 10 Authority y 8 Planning8; Debug 3 selector, 6 Planning8 Open, 3 Planning8 Readiness: 43 originales, sin fallos/errores/skips. Nuevas: selector DEV rechaza full-pointer ABA con liveness prestada y cierre de health conserva error tipado (inyección sintética). Las regresiones existentes incluyen segundo proceso bajo sesión DEV, no se extrapola a todo el inventario ni Android/API35.
## B5 — GO condicional
Sólo selector/health del Core DEV y su owner Finance9, después de guardia/READY. Mantener el mount Finance9 no-Core y su cutover health fuera de este delta; mantener inspector F2 post-switch, resto Android/API35, pruebas globales G1B y G2–G5 sin habilitar. SQL16 ACTIVE, V2 productiva, pagos, stock real, Apply nuevo y Auto/Noche OFF.
