# FARO V5 · G1B1 · cinco sesiones propietarias H13–H15
## B7 — PASS acotado JVM
- Unidad `S4_W05_A3_P1_G1B1_H13_H15_OWNED_STOCK_DEV_SHARED_LEASE`; B1–B5 `889f5293f782fa4fef2e648d54abf5c3e30beee8`, guardia 47008900845 SUCCESS; READY exact4 `70b03da1a4d72c6125e0a0ed70644612c45ec7d6` guardia 47009042802 SUCCESS. B6 `ab9873e1da7a5b13e6f780fb4ad51c9636be08bb`, guardia 47009354800 SUCCESS y writer RELEASED 2735, ref `d56f17825ff6feca3d951957d24c7d1d949b013c`.
- CI 47009354598 SUCCESS, preflight exact4 PASS. ZIP original `15673824616` descargado y verificado, `sha256:293dae3bca42e73194f60ec6561913ee6944bef9610346b4026c3b86f99af209`; **38/38** en ocho XML originales, sin fallo, error, skip ni duplicado:
  - `S4W05StockUndoDevApplyHostTest`: 10/10, XML SHA256 `dbeea711f32dd11f25cb16d6c5a2c15da5c179c283c5a55590b8e3b306a50d25`.
  - `S4W05StockConsumptionDevApplyHostTest`: 5/5, XML SHA256 `93fb7c025fea6f9bf2a88352f7f6f1ebd764da28f0b7e149902b0909a9770c50`.
  - `S4W05StockReservationDevApplyHostTest`: 5/5, XML SHA256 `3203cd7aa76dba342825bab58fec753e41d5b824409b3b1ae217045967c48334`.
  - `S4W05StockReservation15DevApplyHostTest`: 4/4, XML SHA256 `2f8014f5a49ff232d4e9952de3f6817063e8ac88cd2b3c6fadbef949fe346ae8`.
  - `S4W05StockConsumptionUndoDevApplyHostTest`: 9/9, XML SHA256 `4f60977c143e2d679e3ae06a0a134f696bbbee8bc001d33b9d4abeab9e5eedac`.
  - `S4W05InventoryGlobalDevAcceptanceTest`: 2/2, XML SHA256 `9b7121e24bf67078eb23d1eade3118ee90b6567fd2faf340358f403389050613`.
  - `S4W05StockReservationGlobalDevAcceptanceTest`: 2/2, XML SHA256 `d350c93781dccab4397a7dfa3fdbbf4816a8b5df847a420592b3194f886421e4`.
  - `FaroV5W05A1DevAcceptanceTest`: 1/1, XML SHA256 `d0216d1aac9c3264238cc8777f3b6d92f2e9efc5d9dc0499153610c8199e8fe5`.
- Una política de adquisición antes de READ y cierre de cinco owners verificable para H13 Undo, H14 Reserve/Release y tres modos H15 separados. Dos negativas nuevas: otro gate H13 queda excluido hasta close; H15 compite entre modos, cambio de identidad revoca snapshot y close retiene lease en cuarentena. 36 regresiones de las interfaces afectadas.
- No se tocaron lectores certificados ni cutovers prestados. No se certifica exclusión interproceso, Android/API35 ni G1B/P1 global. Consumir permiso; siguiente B1–B5 H14/H15 cutovers con health READONLY. G2–G5 siguen bloqueados por G1B. V2 productiva, SQL16 ACTIVE, pagos, stock real y Auto/Noche OFF. Sin Work/Codex.
