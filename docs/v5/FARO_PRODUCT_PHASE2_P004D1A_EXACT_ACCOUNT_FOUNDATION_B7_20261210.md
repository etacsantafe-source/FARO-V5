# Producto Primero · P0-04D1A · base de alta sintética a saldo cero

## B7
**PASS acotado JVM/SQLite DEV.** Unidad `S4_PRODUCT_FIRST_F2_P004D1A_EXACT_ACCOUNT_FOUNDATION_DEV`. Fuente exacta `4bbd2cc18e2e3c15cce7375badafdf42cdaf04ec`, [CI 48526224992](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48526224992) SUCCESS y [guardia 48526225109](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48526225109) SUCCESS. Desde la preauditoría, el delta no documental es exactamente las seis rutas aprobadas. B6 inicial `c9ca803c303e0163934277e1ad5f00d9c4537bb2` y RED_FIX funcional `b44d588843a440da0e65bd7bbe1a91f3ef138104`; el último delta sólo ajusta test/CI. El checkpoint consume READY y libera el writer, época prevista 3851, a confirmar en remoto.

[ZIP original 16395861317](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48526224992/artifacts/16395861317), SHA-256 `772c817ee7a1b827d1b523e31eb5eb45bac68f5543cf4325d34075907236a443`; XML original `e4844c1fc57918aadfa5b7d782124f3f380a7095c84949531e08e82451eddb8a`. Verificados ZIP/digest publicado, archivo de SHA de fuente, clase, seis nombres exactos y cero errores, fallos u omisiones.
- `productExactBudgetAcknowledgesOriginalAfterCommitInterruption`: PASS.
- `productExactAccountDiscardsWithoutWriting`: PASS.
- `productExactBudgetRevocationAtCommitRollsBackMaterialEffect`: PASS.
- `productExactAccountRecoversOriginalZeroOpeningCommit`: PASS.
- `productExactAccountRejectsForeignProfileAndReplacedFile`: PASS.
- `productExactAccountRevocationRollsBackBeforeCommit`: PASS.

Probado con SQLite real en fixture sintética aislada: un alta ARS con apertura material cero, una fila de procedencia, revisión +1 y un único COMMITTED/receipt. Sin asiento, transferencia, presupuesto adicional ni Outbox. Reapertura del almacén después de una interrupción simulada posterior a COMMIT recupera ese mismo recibo, no ejecuta Apply de nuevo. A→B→A invalida el gesto anterior; descartar no escribe el dominio. Revocación antes de COMMIT revierte cuenta, procedencia y recibo. Se deniega la secuencia ajena, el principal/época equivocados, el recibo ajeno y la sustitución de Reality por otro inode incluso con mismos bytes; se preservan los cuatro stores compañeros y la fuente. Se mantienen dos regresiones de presupuesto. No se afirma persistencia Android ni reinicio físico de proceso de esta unidad JVM.

Historial conservado: CI 48524419467, original 16393383423 SHA-256 `e9a47123be6dbc04f6cfca5f90275fe783841a3f01095099baf64addf0b917fd`, XML `03cced71f85a9026d05102f4ea312f5a50465196b37ba7d470f10cd6906abb8c`, 2/6: la sonda inicial del fixture produjo sidecars y el pin se mantuvo estricto. CI 48525440209, original 16396435104 SHA-256 `a772be6e587dada8942bbaebf21f959f2f6b2b0bf5ecfa1e1ae26da6ca1b5229`, XML `57c6b66dfedd5874b58940dd291ea25caa918c6bb79ed1f516197cb6205c88b7`, 5/6: el puntero ajeno fue denegado con una excepción de archivo ausente distinta de la esperada; quedaba sin verificar el inode. El pase final no reemplaza la evidencia de esos intentos.

No se tocó app Android, Moto G15, W11, producción, main, V4.4, pagos o datos reales. No regresión física ni W06 global reclamada. P0-04D1B READ_ONLY: separate Android DEV enrollment and selected Chat integration; requires own differential audit and exact approval. Posting, transfer, G5 global and P0 global remain open; G15 human-only.
