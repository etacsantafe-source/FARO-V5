# FARO V5 · G1B1 · Core DEV: cierres parciales y cinco stores en API35

## B1 — Frontera pendiente
El B7 del selector Core (JVM 43/43) cubrió el ciclo del grafo abierto y un proceso competidor. No lo invalida este delta: `openSelected` bajo lease y los dos probes STAGED de bootstrap todavía llaman los reopeners antiguos; `openActivePlanning8ForHeldCoreDev` verifica el cierre temprano pero no transmite el flag de partial cleanup a `openValidatedV2Internal`. F2 comprobó esta diferencia de clasificación en el ensamblado. Los constructores Bundled y preflight ya tipan los cierres nativos. Manifest G1A y F2 Android debug no prueban el target `ar.com.faro.alpha.v2coredev`.

## B2 — Reutilización
Usar la primitiva de cierre parcial y los clasificadores existentes; no crear otro root lock ni crear una sesión auxiliar. Mantener selección, quiescencia, full pointer, verificación WAL y cinco owners. Dejar F2 y callers shipping con la semántica existente. Sin equivalente de la variante en V4.4. No tocar el workflow G5 histórico ni repetir sus casos.

## B3 — Ingeniería
Compartir el opener activo con cleanup verificado para F2 y el selector que ya tiene lease; mantener delegación idéntica del punto F2. Proveer opener STAGED equivalente para las dos health probes ya bajo lease. Pasar el flag de verifiedEarlyClose existente al camino interno de Planning8 sólo donde ya está habilitado. No instalarlo en selector sin lease o shipping, no ampliar activación. Cuando salga la falla tipada/suprimida, la frontera Core conserva lease y no intenta un segundo open. Tras cierre saludable verificable, liberar y permitir una sesión nueva.

## B4 — CI dirigida y exact5
Unidad `S4_W05_A3_P1_G1B1_CORE_DEV_PARTIAL_CLOSE_AND_ROOT_LEASE_API35`:
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/FaroV5ActiveGenerationGraphOwner.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
- `v5/app/src/g5AndroidTest/kotlin/ar/com/faro/v5/app/FaroV5CoreDevRootLeaseApi35Test.kt`
- `.github/workflows/faro-v5-p1-g1b1-core-dev-root-lease-api35.yml`

Emulador API35 con opt-in ya existente `faroG5AndroidTestV2CoreDev`, únicamente clase nueva. Fixture temporal canonical fuera de noBackup; abrir sesión real y verificar cinco bases con identidad de selector, mantener puntero completo, comprobar rechazo desde otro gate mientras está viva, transferencia sólo tras cierre, rechazo de Core mientras el peer tiene lease y reapertura coherente. Verificar V2_ACTIVE_ENABLED false. Obtener XML original y adb SDK. Dirigir JVM sólo al delta de entradas Core si se requiere una prueba adicional, sin declarar que la clasificación genérica se volvió a probar por todo el grafo: F2 guarda la evidencia del helper. No instalar en G15 ni declarar evidencia interproceso Android.

## B5 — GO condicional
Sólo tras F2 B7, guard documental SUCCESS, READY exacto y preflight; si aparecen consumidores fuera del lease, STOP. Planning8 cutover previo, ClosedHousehold12 y certificación global G1B siguen abiertos; no iniciar G2–G5 por esta aceptación. V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche OFF. main/V4.4 intactos.
