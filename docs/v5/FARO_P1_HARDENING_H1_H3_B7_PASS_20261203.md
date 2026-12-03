# FARO V5 · P1 Hardening H1–H3 B7 PASS (TEST_ONLY)
## B7 — Certificación independiente del original
Unidad `S4_W05_A3_P1_HARDENING_H1_H2_H3_TEST_ONLY`. Código definitivo `0941643ba470698751678ae672837c04c6465c67`; guardia de código `47098430026` SUCCESS; CI dirigida `47098430117` SUCCESS, job 144225491785 y step XML PASS. Artefacto GitHub Actions original 15715540630: ZIP SHA256 `1154d7a79d83e9cf19249d81f4bfd16355bb0b95326e4acbc1d8259455c0eb3f`; XML único `TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml` SHA256 `a26ea6f6c8150e3d28edd6cf17c2666bd2e933a9c40724a8bd78cc0c98bb34b0`. ZIP y XML descargados y hashes recomputados de los bytes originales; XML parseado 4 tests, 0 failures, 0 errors, 0 skipped, nombres exactos:
- `hardenP1H1OriginalSha256PositiveIncludesWalShmAndRecords`
- `hardenP1H1OriginalSha256NegativeWalChecksumFailureIsNonMutating`
- `hardenP1H2TransversalLeaseEpochStagingRevokeAndNewOwnerRecovery`
- `hardenP1H3CrashOrphanIsRetainedButNeverSelectedByFreshStaging`
H1 verifica SHA256 de archivos materiales originales MAIN/WAL/SHM, J1 ticket, INTENT, journal, replay fences y root lock en escenarios positivo y negativo. H2 encadena owner, epoch autenticado interno G3B, revocación, cierre y owner nuevo. H3 verifica caída real de proceso y que un nuevo staging no consume ni borra abandonado. Sin nuevas escrituras a los originales ni Apply; alcance DEV.
## Historial honesto de RED_FIX
Código inicial `15ae787f`: CI `47096367378` intento 1 sin tests (Maven 429), intento 2 3/4 H2 falló G2 LEGACY. Primer RED_FIX `f3665135`, CI `47097621434` 3/4 H2 (segunda llamada G2). Segundo RED_FIX `0941643ba470698751678ae672837c04c6465c67` 4/4 PASS. Las 30 unidades certificadas del P1 anterior NO se volvieron a ejecutar ni contar como nuevos tests. No hubo cambios de producción en esta unidad.
## B5 riesgos y continuidad
El API DEV no reabre snapshots por path; una copia abandonada no tiene `OfflineStage` vivo y no se reutiliza. Aun así queda una mejora de nombre/disco pendiente, diseñada en `docs/v5/FARO_P1_H3_CRASH_ORPHAN_ATOMIC_SEAL_B1_B5_20261203.md`: separar PENDING y VERIFIED con rename atómico en fuente. No borrar automáticamente abandonadas. Este B7 no autoriza todavía su ejecución: requiere nuevo permiso y guardia específicos.
El CAS remoto es autoritativo (P1 cerró remoto 2843 mientras pointer declaraba 2844). La corrección H4 de puntero se hará con epoch vivo verificado al checkpoint final, sin reescribir history. P2 READ_ONLY, SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF; main/V4.4 sin cambios.
