# FARO V5 P1 G1B0 — CORE DEV default five-store root lease — paquete integral B1–B5
Fecha 2026-12-01, base f58f9c43a579301ac3a2b05f844159da72a7a011. Unidad `S4_W05_A3_P1_G1B0_COREDEV_ROOT_LEASE_DEV`. Este paquete SOLO corrige la ruta inicial del host `v2CoreDev`; no certifica G1B global ni excluye un proceso externo que ignore locks. Reutiliza B1–B5 integral G1B blob d5727be4294781deb01963d588e4409177ab175d y delta G1B en HEAD f58f9c43a579301ac3a2b05f844159da72a7a011. Última guardia 46790604269 SUCCESS. No repetir G1A XML4 ni C1C1C1 XML7.

## B1 — evidencia directa y déficit delimitado
- `FaroV5V2CoreDevAuthority.kt` blob d13a367b23df0da2a345bf41f5cabc42631049ab: `openWithLease` sólo adquiere `FaroV5Finance9DevCutoverRuntime.acquire` si `w01Finance9=true`. Con false, `runtime=null` y se abre bootstrap/J1 y cinco stores bajo gate exclusivamente in-process.
- En la misma fuente, `initializeFiveStores` abre 5 stores RW, y `Session.close` libera graph (con gate) y runtime. Es necesario mantener nuevo lease desde antes del journal/primer constructor SQLite hasta después del cierre del graph.
- `ActiveGenerationStorageLocator.kt` blob 1cae283898540c1aca167c2574d9721419ba51e3, líneas 25–35 y 211–246: `ensureInitialGenerationAndGetDirectoryUnderFinance9DevLease` admite `finance9-dev-root.lock` dentro del root prístino; el entrypoint sin lease rechazará lock file como residuo, por lo que se debe reutilizar la variante bajo lease.
- `FaroV5Finance9DevCutoverRuntime.kt` blob 8dd3d150da134912dca0e7aac5f0ec5995691fc1, `acquire` líneas 341–369 y `close` 316–331: ya poseen `finance9-dev-root.lock`; rama Finance9 debe quedar inalterada, sin segundo `tryLock`.
- `FileSql16DevRootLeaseOwner.kt` blob 882abeb39bc68534d05e330ade891aeb587e0c10: mismo lock físico; es observador DEV cerrado, NO exporta préstamo a un host vivo. Su invocación concurrente deberá fallar por lock ya ocupado.
- `FaroV5V2CoreDevAuthorityTest.kt` blob f7ce14034488611b2ccf704dd6c8bf5769528d36: 10 casos existentes del host; workflow `faro-v5-v2-core-directed.yml` exige XML10 exacto. Mantenerlos sin cambio; probar nueva semántica en clase propia para preservar certificados.
- `FaroV5ActiveGenerationGraphOwner.kt` blob d690f6ea59c6f94ad5c3e9dd966542b43994ad73 valida pointer y graph pero no root lease; este paquete no lo vuelve opener universal. G1B sigue pendiente.

## B2 — reutilización
Sin implementación V4.4 comparable de 5 SQLite bajo WAL. Reutilizar el file lock `finance9-dev-root.lock`, el `SingleProcessMaterialWriteGate` existente, la variante locator under-lease, graph.close y el modo DEV aislado. NO tocar `main`, la app productiva, `FaroV5GenerationStoreGraph`, Maintenance owner ni Finance9. No rehacer 10 pruebas, 4 de manifest o 7 multiwriter previamente certificadas.

## B3 — alternativas evaluadas
A) Hacer que todo `v2CoreDev` pase por `Finance9DevCutoverRuntime.acquire`: RECHAZAR. `recover` de Finance9 consume tickets/estado de corte y da semántica extra a una sesión normal.
B) Confiar solo en sharedGate de clase: RECHAZAR, alcance JVM, no root/FileLock.
C) Un pequeño lease DEV de sesión no exportable, usando exactamente `finance9-dev-root.lock`, `FileChannel`+ `tryLock` + identidad root/lock + cierre idempotente, únicamente para `w01Finance9=false`: USAR; una sesión normal adquiere OWNED, rama Finance9 mantiene su OWNED existente (BORROWED únicamente del runtime ya admitido, sin intentar segundo lock).
D) Bloquear sólo constructor del graph: RECHAZAR, deja journals y primer bootstrap RW sin aislamiento.
Java FileLock: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html. SQLite WAL: https://www.sqlite.org/wal.html. Son locks cooperativos y snapshots por base, no global contra hostiles.

## B4 — paquete único y negativos
Rutas exactas (3, ninguna glob; máximo 20):
1. `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt` — clase privada lease CORE DEV, acquire antes de `openSession` y release después de `graph.close`. Verificar `root` sin symlink/canon igual, lock regular/0 bytes, nlink=1, fileKey estable, `tryLock` fallar cerrado, check antes de exponer la Session. `openSession` con `runtime == null` llama al existing locator `UnderFinance9DevLease` cuando existe lease, preservando la raíz pristine. Nunca adquirir doble lock en `w01Finance9=true`. No agregar permisos Apply.
2. `v5/app/src/testV2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevRootLeaseTest.kt` — tests JVM reales @TempDir: lock vivo mientras sesión, segunda sesión bloqueada, foreign lock previo bloquea bootstrap sin journal, cierre/reapertura y idempotencia, lock hardlinked/symlink rechazado y ningún bootstrap sobre denegación.
3. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b0-coredev-root-lease.yml` — CI dirigida Java21 + Gradle v2CoreDev unit test nuevo + xml exacto, paquete sin secretos. Los workflows existentes de Core DEV/APK podrán dispararse al cambiar la ruta. No inferir Android API35 instrumentado del JVM.
Probar catch before graph failure y close; no soltar lease ANTES de terminar graph. No inventar garantía ante cruce malicioso del inode DESPUÉS de la apertura; ese negativo está reservado a G1B global. Resultados esperados: XML de casos nuevos PASS, XML10 existente sin regresión y APK aislada si CI respectiva concluye.

## B5 — auditoría adversarial, disposición
**GO ACOTADO para G1B0 CORE DEV NORMAL ROOT LEASE**, una corrección concreta de la brecha real observada; NO-GO para G1B GLOBAL y SQL16 ACTIVE. B6 requiere guard de ESTE documento y permiso READY nuevo para exactamente las 3 rutas y B7 PENDING; no emitir READY en el mismo commit documental. CI de código debe traer XML originales y cualquier fallo B7 RED_FIX. En ningún momento habilitar V2 productiva, pagos, stock real, Apply o Auto/Noche, ni tocar `main`/V4.4. Si el diff incorpora una cuarta ruta o modifica semántica Finance9, detener y reauditar.
## Métrica del paquete
Inicio y espera de CI aún no medidos; nuevos casos=pendientes; B6=NOT_RUN, B7=PENDING. Una preauditoría integral y una corrección funcional; no contar subcasos como paquetes independientes.
