# FARO V5 · P1 G1B1 — liveness del lease DEV B7 PASS

## B7 — PASS DEV JVM de liveness
- B6 e5e25c8f369422ad20384145ebf79f97866fe3f1; permiso padre 7a872bfa7fcd3f863b5c51e86ab2e6c7682a1aa8; guard READY 46818247409 SUCCESS y guard B6 46818517037 SUCCESS. Exactas tres rutas y preflight válido.
- CI 46818517088 SUCCESS. Artefacto original 15574521005, ZIP SHA256 c9b0a30a120b06dbdc1321d23d34e55634ec73cc8e9c28f5b5adca8a2abd2113, descargado y verificado. Tres XML con 7/7 y cero fallas, errores o skips.
- Cuatro nuevas: callback READ anidado y otro lector concurrente completan sin ascenso; inode sustituido invalida ambas entradas aun restaurado; liveness falla tras close. XML SHA256 b4f52c9a5ef83e7d43a5aeb1aa21ef417a8cbd8badae51397b03fcb918b50e2a.
- Regresiones afectadas 3/3: identidad de owner vía WRITE (XML b8a8df952029ed944f767907ff120a19508054bf822e78824dfab9550d07aa51); expiración y exclusión de préstamo (XML 93473f80b396c9f101b2f45eaed04e758101b6960edc098978c6e9c8e2552a7d).
- Consume permiso. Los callers Finance9, Household y Android deben adoptar la primitiva al integrar el cierre verificable. API35/APK corresponden a esa integración. Cierre físico, G1B y P1 siguen abiertos por el diferencial `docs/v5/FARO_S4_W05_A3_P1_G1B1_PHYSICAL_CLOSE_REMAINING_DELTA_20261202.md`. P2–P6 esperan P1. SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF.
