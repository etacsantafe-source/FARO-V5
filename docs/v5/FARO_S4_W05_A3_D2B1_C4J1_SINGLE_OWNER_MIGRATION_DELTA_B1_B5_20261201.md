# FARO V5 — W05-A3 D2B1 C4J1 migración al owner único: B1–B5 diferencial adelantado

Argentina 2026-12-01; baseline `f570540ca6f79f72536207581129afb3f94b60da`. **B5 NO-GO B6, NO READY; tercero en la cadena de preparación.**

## B1 — código auténtico y riesgos
C4J1 `FaroV5Household16Evidence2DevJournaledCutover.kt` blob `54a708b51616d2744ae121b65c0e563da8b7e74d` mantiene `channel`/`lease` raw e invoca `FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly`, que recibe lease crudo y sólo comprueba que ALGÚN lock root está ocupado en JVM (collage S1B1D1 caracterizado); C4J1 `acquire` crea lock y `close` cierra su channel, `requireLive` mira el par legado. Nuevo `FileSql16DevRootLeaseOwner` blob `00a2c57924ab6c199650d07832d3595a6ef05e0b` sólo obtiene el owner DEV y perfiles B3C3A; no ofrece lectura WAL física ni PRE/POST real. B3C3B target hashing y B3C3C fuente+WAL son prerrequisitos, no pruebas de migración.

## B2 — reuse y compatibilidad
Mantener firma `acquire` C4J1 y el gate; preservar C4J1 ticket/journal VALIDATED y pruebas PRE/POST DEV históricas. `:store:generation -> :maintenance`, no inversión. No crear otro root FileLock ni usar permiso C4J1 previo.

## B3 — alternativas
A: C4J1 propietario del segundo lock y root owner adicional: RECHAZAR doble titularidad. B: getters `owner.channel/lease` públicos: RECHAZAR autoridad transferible. C: refactor C4J1 completo + SQL16 ACTIVE/CAS: RECHAZAR acoplamiento y riesgos. D: C4J1 obtiene/cierra SOLO owner Maintenance, delega PRE al puente WAL owner-bound ya B7, POST a lectura runtime bajo verificación misma raíz/operación/puntero; no exponer un callback que pueda mutar. Seleccionar D **para auditar cuando B3C3C tenga B7**.

## B4 — contrato y pruebas posteriores
Separar `D2B1A` adquisición/cierre del owner con test de único lock y fracaso limpio, `D2B1B` PRE owner-bound WAL sin borrowed raw, `D2B1C` POST runtime recertificado con fase/fence/puntero FULL/SQLite y scope efímero. Cada cambio independiente con guard+READY+CI/XML, sin cambiar estado SQL16 ACTIVE ni publicar puntero. Antes del primer READY congelar rutas exactas y asegurarse que constructores no crean DB/directorios inesperados. Documentar fallos, duplicación, crash, host abierto, alias root, sidecar material, scope expirado.

## B5 — NO-GO
D2B1 global no tiene fuente/target WAL física bajo un único owner, `closedDevHost` es predicado cooperativo, FileLock advisory, descriptor vs Path no es prueba atómica frente a escritores ajenos, CAS FULL/atomic no-replace aún sin cerrar. NO B6, NO READY. D2B2 host/crash, S1B2 5 writers ID-only, S1C fase y Android pendientes. V2 productiva, SQL16 ACTIVE, Apply, pagos/stock y Auto/Noche OFF; `main` V4.4 intactos.
