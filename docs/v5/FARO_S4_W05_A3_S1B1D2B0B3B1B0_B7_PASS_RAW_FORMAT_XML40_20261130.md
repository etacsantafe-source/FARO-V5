# FARO V5 — W05-A3 S1B1D2B0B3B1B0 — B7 PASS acotado RAW Workspace V2 marker
Fecha 2026-11-30; repo `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`.
Unidad `S4_W05_A3A1C4J2S1B1D2B0B3B1B0_RAW_WORKSPACE_V2_FORMAT_DEV` **B7 PASS SCOPED Linux/JDK21 DEV de marcador raw, SIN PRE/POST ni SQL16 ACTIVE ni migración C4J1**.

## B7 — evidencias verificadas

- B1–B5 diferencial `docs/v5/FARO_S4_W05_A3_S1B1D2B0B3B1B0_RAW_WORKSPACE_FORMAT_B1_B5_20261130.md`, blob `63b10e92e6801c767fd5b52d65b6269963f1ae2b`, guard B1–B5 `46518055300` SUCCESS.
- Permiso READY exact3 del parent `e03182e3100740ccd578105bd3c2304d708a603b`, guard `46518274211` SUCCESS. Commit B6 `a2e934387242aefff03fef99a691f8a8db520d69`, mensaje `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3B1B0_RAW_WORKSPACE_V2_FORMAT_DEV`, `fetch_commit` verificó SOLO 3 rutas: lector común B3B0, test NEW B3B1B0, workflow exclusivo B3B1B0. B3B0/B3B1A suites no fueron modificadas; se reejecutaron por regresión impactada del lector común.
- Guardia funcional `46518576142` **SUCCESS** sobre SHA B6.
- CI de código `46518576490` **SUCCESS**; Gradle `:maintenance:test` BUILD SUCCESSFUL; XML JUnit original `12 NEW + 14 B3B0 impactadas +14 B3B1A impactadas=40/40 PASS`, 0 failures/errors/skips. Los 12 nombres nuevos se compararon exactamente; originales históricos solo se ejecutaron porque su dependencia fuente cambió.
- Log original: `FARO_PROTOCOL_PREFLIGHT_PASS` y `B3B1B0_RAW_MARKER_ORIGINAL_XML_12_NEW_28_REGRESSION_PASS`. Artefacto `faro-b3b1b0-raw-marker-original-xml-40` ID `15425469785`, SHA ZIP `sha256:5bdd4c8aed8c689026db321a635c4ebfd4b16689b5cc559d8e7f40096bae2467`, ZIP 2204 bytes. Hash es ZIP, no hash individual de XML.
- Writer liberado **RELEASED época 2512** antes de CI. B7 de este cierre consume permiso a `BLOCKED` y exige writer RELEASED 2513, guard documental final.
- Pasos nuevos cubiertos: marker válido e invariancia de entradas; marker faltante `null` sin atribuir legacy; marker SHA alterado, secuencia2, envelope indebido, descriptor ausente o distinto, descriptor secuencia2, symlink marker o generación, hardlink marker y root no creada. No tocó ledger, C4J1, DB/WAL, Android, main/V4.4.

## Incidencia real y mitigación pendiente (NO ignorar rojo ajeno)

Run `46518576076`, workflow histórico `FARO V5 B3B0 existing record snapshot Linux DEV`, tuvo **conclusion FAILURE**: su primer paso `Require exact parent READY B3B0, only three paths` exigió antiguo B3B0, aunque el commit actual pertenece a B3B1B0 con permiso READY correcto. Se dispara porque su filtro `on.push.paths` incluye el fichero compartido. **No fallaron las pruebas B3B0**: la CI nueva de B3B1B0 las ejecutó explícitamente, 14/14 PASS original XML, dentro del 40/40; el workflow viejo ni llegó a Gradle. **La señal global de Actions NO está completamente verde en este SHA.**

**Acción correctiva prioritaria y NO-GO de avance de funcionalidades:** abrir unidad propia de routing `B3B0_ROUTE_FIX` mediante B1–B5 diferencial, guard y READY exact1 para el workflow histórico. Debe usar filtro por `FARO-UNIT:B3B0` a nivel job para que solo verifique commits genuinos B3B0 y no marque rojo cuando otro nuevo flujo ejecuta regresiones impactadas. NO modificar el código funcional certificado para silenciar una guardia; NO omitir verificaciones para commits que pertenecen a B3B0. B7 del fix deberá probar job SKIPPED cuando el propio commit de routing no es B3B0, verificar la CI B3B1B0 original y guard del SHA. El run rojo histórico queda rojo por trazabilidad, no se puede alterar retroactivamente.

## Alcance y próximo trabajo

RAW `generation-format` es bytes `FARO-GENERATION-FORMAT-V2\\n` + SHA256 del descriptor durable original; lectura SDS fail-closed, seq1, descriptor original seq1, ninguna API RAW general ni autoridad. Un marker ausente no prueba V1; testigo V2 no acredita owner, CAS, ausencia de ABA ni WAL/Android. B3B1B global sigue NO-GO; ticket J1, INTENT y journal all-operations serán B3B1B1/B3B1B2 con permisos individuales, una vez ruteo CI corregido.

V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche, G15 OFF. Main/V4.4 intocados. Sin APIs pagas ni ISO/IRAM.
