# FARO V5 · H12/H13 restore antecesor bajo lease · B7
## B7 — PASS acotado
Unidad `S4_W05_A3_P1_G1B1_CLOSED_ARCHIVE_ANCESTOR_RESTORE_CLOSE_DEV`, B6 `5a0ae6960a02a6e377c256fb73b45bbb6d60e121`; guard B1–B5 47069702065 SUCCESS, READY exact14 `3e75e971d0c9ead4e72b7fc97922ab0a598a056d` guard 47070004527 SUCCESS y guard código 47070290491 SUCCESS. CI 47070290605 job 144127662122 SUCCESS. Writer liberado antes de CI.
Original 15701724153 ZIP SHA `b71c7754f86ea622251a8f6b0823c3a7749bd82627fa40cccd6f50f57f213e41`, verificado contra Actions:
- V8 base 9/9 XML `a1b2fc62e89e90828184c0e47036330aaa6b636438efc028b4883f7a134ee5e5`.
- V8 Full Evidence1 10/10 XML `f86811cd9b154d308e7466b7d0bf564407aab2847595f221d1a600abf5523963`; Evidence2 7/7 `6d51886958fb32e2c0671fc35fb37f2c6b4489777270a40b32e00cbfa54971fb`.
- H12 1/1 `4a699c0bd66794249851dacaaa0df092b0b1cccdcd10d6c796138e4010590c62`; H13 1/1 `5b06249223af206750a48ff66eb027d339cc7a0100468f296d2b268b9d5b1bf1`. 
28 casos: 2 nuevos (señales de cierre anidado después de restore de Aux y durante Full tras pasar a SQL10) + 26 regresiones. Los nuevos comprueban propagación, operación no avanza y pin original; no son pruebas de error nativo. Se verificaron propietarios de la base y se tiparon cinco SQLite directos del target. No cambia el comportamiento legacy sin opt-in ni el contrato de origen. 
G1B no cerrado; siguiente puertos directos del target SQL12/13: `docs/v5/FARO_S4_W05_A3_P1_G1B1_H12H13_STAGED_WRITER_CLOSE_B1_B5_20261203.md`. G2–G5 no iniciados hasta aceptación. main/V4.4 intactas, V2 productiva, SQL16 ACTIVE, Apply adicional, pagos, stock real y Auto/Noche OFF.
