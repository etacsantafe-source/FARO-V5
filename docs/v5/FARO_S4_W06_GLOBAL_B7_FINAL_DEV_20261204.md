# FARO V5 — W06 B7 global · Atomicidad Household + Finance DEV

## B7

PASS GLOBAL en DEV aislado. Código `d17dc438f59fc8592928eba9bc2b5e2afb868e7e`; siete blobs exactos verificados. B1–B5 y READY/preflight exact7 con guardia 47430699416 SUCCESS. [CI final 47430932186](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47430932186) SUCCESS; [guardia del código 47430932344](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47430932344) SUCCESS. Matriz íntegra 20/20, cero errores/fallos/skips; el auditor vinculó los ZIP/XML originales históricos a sus respectivos SHA/CI/guardias y verificó los dos casos físicos nuevos de este SHA. No contó reejecuciones disimuladas ni tomó GREEN de workflow ajeno. Detalle por fila e hashes: docs/v5/FARO_S4_W06_T01_T20_MATRIX_EVIDENCE_WORKING_20261204.json.

- [Original del auditor 20/20](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47430932186/artifacts/15893248571), ZIP `a729436fb5fd4a71e08924364ba142b19691bc72885c62a3735a39c209a54155`, XML `e4a27d1976e8512e558ff5bc6f199f1fd206d98f114d9bab8da81002d2181d3a`.
- [Original de las 2 pruebas físicas finales](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47430932186/artifacts/15892673474), ZIP `71e09932ecb381c4f772d24aa9c2ed2bb09bf1683952b5e7e0302caf44736c14`, XML `b1d1a6a2f146fca7a996728431b034fb018329f55c6a0b1872b19b1094c6fa63`.
- Compra Household y gasto Finance auténticos: Review humana única, permisos de roles independientes, dos nodos y un SQLite COMMIT/receipt. Falla del primer o segundo nodo, revocación y expiración no dejan efectos parciales. La revocación tardía Finance viva se produce en ventana provisional antes del COMMIT y revierte ambas filas, uso del grant y receipt, con policy durable sin borrar. Cuenta ausente no prepara.
- Idempotencia de ambas entradas DEV JVM, ABA de archivos, punteros y permisos, bloqueo de proceso paralelo, crash antes/después del COMMIT, reconciliación sin replay y UNKNOWN fail-closed. Restore desde WAL por archive autenticado de cinco stores; Undo autorizado y enlazado con el mismo recibo de la reversa, sin duplicar borrado o ingreso.
- Sin cambio Android ni prueba física Moto G15; no queda implícita habilitación productiva. V2/SQL16 productivos, pagos externos, stock de usuario, Auto/Noche, egress y servicios pagos OFF. Main y V4.4 no tocados.

Permiso funcional consumido BLOCKED, rutas vacías. Writer RELEASED previsto al publicar este checkpoint, epoch 3103. Confirmar lectura remota y guardia final de este SHA antes del anuncio.

W07 BLOCKED/READ_ONLY. Handoff docs/v5/FARO_S4_W07_READ_ONLY_HANDOFF_AFTER_W06_20261204.md.
