# FARO V5 — W08 post-cierre · Auditoría independiente de endurecimiento
Fecha local: 2026-12-05. Modalidad: READ_ONLY sobre código y validación original; publicación exclusivamente DOC_ONLY. No nuevo permiso funcional, no cambio SQL/Android, no Auto/Noche y no V2 productiva.

## B1 — Checkpoint, fuentes y pruebas originales
- W08 cierre: código `b5dacf90ae7e8f7022c94ca0a5fcd056a0253b28`, CI global `47470859516` SUCCESS, guardia `47470859500` SUCCESS, checkpoint documental `78946340c291f49beecbb04ba825ff4615b0101e`, guardia de ese checkpoint `47471625854` SUCCESS; permiso `BLOCKED`, rutas vacías y writer RELEASED epoch 3175 antes de esta auditoría.
- Artefacto original `15912220660` descargado de GitHub y descomprimido para verificar bytes: ZIP SHA256 `d922bcb8c377a2fd50065ef9f2703c53bf7b2adf8aedb97f86c4e04e4e642218`. XML JVM pure `81878315e91f14499399b67e62448c6d4677229c39de25e31e3b26f44a6ff34b` (10/10), Finance9 SQLite `9846b1881f425a73df5fd82607dd0e3221c22af22fe9ef4a77cce3dd4c6a9ef9` (5/5), Android emulator `d1c94ae3860ae0faab26a1dd19d41c6150a8fc492468d6983116b5efdec28803` (1/1), sin fallos/errores/skips. APK DEV digest reportado `9620c2b9e55f46dd8c5a37cdeef0d34a3a0d38b8f69722ad611ef25df6365370`; NO se adjuntó el APK: sólo `badging.txt` y SHA del APK. El badging del artefacto no incluye permiso INTERNET.
- Regresión diferencial posterior W06/W07 H3: código `217c13d79a03bf449fa4e320fd631380e54bcc07`, CI `47466597629` SUCCESS; artefacto original `15908863680` descargado y validado: ZIP `0480fa0a95209f47f8a1c87cb067f32e4ea26112255080bdaceb5df9518bed76`, tres XML 6+1+3=10/10. No implica reejecución de la matriz histórica completa W06.
- Fuentes de implementación inspeccionadas en HEAD: `W08BalanceProjection.kt` (read-model puro), `RealityW08ProjectionSources.kt` (Finance9 observación), `S4W01F2FinanceSessionActions.kt` (préstamo/foreground) y `FaroV5W08FinancePanel.kt` (UX DEV). Roadmap `FARO_S4_P08_W00_W11_B1_B5_20261115.md` §10; contrato W08 A/B/C/E.

## B2 — Garantías conservadas
- El motor utiliza aritmética BigInteger con `longValueExact`, abre 12 YearMonth y separa cierre real al corte de cierre condicionado, no suma divisas, no inventa ceros donde falta apertura/autoridad, no escribe Apply/Reality ni genera receipts.
- El adaptador usa Finance9 bajo una observación acotada, controla 100 cuentas/5.000 asientos, fuente de apertura confirmada y materialización de obligaciones; marca cobertura PARTIAL ante evidencia inconsistente. UI móvil conserva tabla equivalente, 48dp, fuente 200% probada y vaciado al revocar/pausar.
- W08 no comparte permiso con W09; W01/W03/W07 siguen siendo owner/fuentes con límites independientes. H3 verificó revocación tardía, aislamiento de autoridades, rollback y Undo dirigido sobre los SHA originales.

## B3 — Hallazgos y severidad
- **H08-01 INFO / NO REGRESIÓN W08 DEMOSTRADA:** CI adicional heredada `47470859503` para W01 Finance Android en mismo SHA de W08 terminó FAILURE al resolver Kotlin Gradle por HTTP 429 `repo.maven.apache.org`; el step de instrumentación no llegó a ejecutar su JUnit y no publicó XML. El fallo de dependencia es real pero NO prueba que W08 o W01 funcional se rompan. Se solicitó reejecución únicamente del job fallido (attempt 2); registrar su resultado separado, no contarlo como B7 W08 ni inventar PASS.
- **H08-02 LÍMITE DE ACEPTACIÓN:** el XML Android original pasó 1/1 en emulador API35; TalkBack hablado y equipo físico Moto G15 permanecen NOT_RUN. El APK binario no fue archivado en el B7 W08: el digest y badging no sustituyen entrega binaria.
- **H08-03 ADMINISTRATIVO:** la rama de desarrollo sigue `protected=false` y sin required-status efectivo. El documento `FARO_W08_H4_REQUIRED_CHECKS_READ_ONLY_20261204.md` propone canary y eventual rama de integración por PR; no activar check sobre el flujo push-only sin probar publicación CAS real, ni modificar writer/main.
- **H08-04 COBERTURA FUTURA:** en W09/W10 y aceptación W11, validar instrumentación transversal bajo revocación, rotación, foreground y distintas configuraciones de zona horaria/día civil cuando afecten fechas. No atribuir ejecución Android física o egress a los 16 XML de DEV.
- No se confirmó hallazgo funcional crítico nuevo de W08 en el código y casos dirigidos examinados. No es una revisión formal exhaustiva de toda S4.

## B4 — Acciones correctivas y continuidad
- Ejecutado: validación independiente de ZIP/XML/hash de W08 y H3; rerun acotado de job W01 con raíz HTTP 429. No reejecutar W08 16/16 ni W06 20/20 por rutina.
- Si la repetición W01 resulta GREEN: documentar que era transitorio; no modificar código ni recertificar W08. Si vuelve a fallar por HTTP 429, preparar un paquete autónomo y específico de robustez/cache/red de CI con B1–B5, guardia, READY, scope literal y prueba real; NO esconder resultado ni desactivar el test.
- Si W01 llega a ejecutar JUnit y falla por causa funcional sobre el SHA W08: **STOP de integración Android relevante**, auditar el delta real y corregir con permiso específico/CI antes de informar compatibilidad transversal. W08 B7 aislado original sigue siendo histórico, pero no usarlo para declarar el conjunto completo validado.
- Próxima unidad W09 Radar C bajo `READ_ONLY` al entrar: Inicio tarjeta, Chat consulta, Asuntos contextual, cobertura nullable, grants separados, sin owner mutador ni raíz Radar. Pasar a B6 solo tras B1–B5 B5 GO, guardia SUCCESS y READY exacto. W10 y W11 siguen como sucesores condicionados.
- Diferenciar bloqueos de producto de problemas transitorios de CI; llevar un registro corto de estado real sin commits administrativos por micro-paso.

## B5 — Dictamen
**GO** para conservar W08 `CLOSED_GLOBAL_B7_PASS_DEV` en su alcance certificado y mantener S4 W00–W08 con cierres de diferente naturaleza (W00 arquitectura, W03/W04 DEV acotado). **NO-GO** para extensión productiva, Android físico, afirmación de compatibilidad con CI W01 rojo sin rerun verde, branch protection sin experiencia del actor CAS, o reutilización de permisos W08 en W09.

## B6/B7 — Cierre documental
No hay modificaciones de fuente Kotlin, contratos, workflows ni permisos; no JUnit nuevos ni APK creado. Únicamente documento de auditoría + marca resumen en pointer; el sello de esta entrega requiere commit SHA exacto, guardia protocolo de ese SHA SUCCESS y writer remoto RELEASED. Separar el estado de la repetición externa W01, que no se convierte en condición retroactiva del B7 original de W08.
