# W06-3E3C · Workspace y reconciliación del Undo DEV
## B7
PASS ACOTADO 4/4, cero fallos, errores u omitidos. B6 `f341abd8764f9267a87fd81be94ccf284d5690cc`; [guardia 47423073729](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47423073729) SUCCESS, [CI 47423073780](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47423073780) SUCCESS, READY/preflight exact5 y guardia 47422873320 SUCCESS. Los cinco blobs coinciden con las rutas autorizadas. [ZIP de XML original](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47423073780/artifacts/15888503009) SHA-256 `a17de55b118c6596c3c77cd0770945c4198d6b18edc1d0ac2a3496e35fd7e295`, único XML `a945cc66a9ef5b60d1325f6999eabc5bf725b02025449aaa5c6ff86d1b5d666e`, ligados al SHA exacto.

- Una Review de Workspace SQLite real PROBADA (APPROVED -> APPLYING por CAS con PREPARED real -> COMMITTED) coincide con el único receipt ligado a ambas reversas.
- COMMIT material probado, seguido de excepción que representa pérdida de observación: al reabrir se encontró el receipt exacto, mismo tx, ambas filas, y no se pidió ningún grant ni se repitió el Apply.
- PREPARED sin receipt pasa a RECOVERING_UNKNOWN; otra reconciliación conserva ese estado sin efectos ni receipt. Contexto stale y envelope de origen inválido se rechazan sin preparar ni escribir.
- Interpretación explícita: excepción/reapertura de fixture, no halt JVM en esta unidad. El host es interno y los puertos owner son del fixture. Quedan caída física, autorización operativa/etapa/proyecciones y aceptación T17/global. Sin efectos productivos, W07 BLOCKED.

Próximo delta: docs/v5/FARO_S4_W06_3E3D_UNDO_PROCESS_CRASH_B1_B5_20261204.md, esperar guardia y READY independiente.
