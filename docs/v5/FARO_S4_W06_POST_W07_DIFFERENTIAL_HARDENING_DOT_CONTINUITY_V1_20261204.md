# FARO V5 — W06 endurecimiento diferencial tras W07 + continuidad Dot V1
Fecha local: 2026-12-04. Modo: AUDITORÍA DOCUMENTAL Y MÉTODO OPERATIVO. Ninguna nueva autorización funcional, automatización programada ni cambio de protocolo.

## B1 — Evidencia exacta
- W06 B7 GLOBAL DEV: código `d17dc438f59fc8592928eba9bc2b5e2afb868e7e`, CI `47430932186` SUCCESS (dos JUnit finales + auditor histórico T01–T20 20/20, no 20 tests nuevos), guardia `47430932344` SUCCESS; manifiesto original anclado en `FARO_S4_W06_T01_T20_MATRIX_EVIDENCE_WORKING_20261204.json`.
- Auditoría W06 independiente ya existente: `FARO_S4_W06_POSTCLOSE_HARDENING_INDEPENDENT_AUDIT_20261204.md` (commit `e1d56116cf18d1832784bfb6978b88aeb02eeb3d`): H1 requiere usar manifiesto pre-cierre fijado por SHA para replay. NO reabrir/repetir B7.
- W07 GLOBAL DEV: código aceptación `cff7a5e924bec91e9001d4e4e962d07b4ee45448`, CI `47454060364` SUCCESS, guardia `47454060288` SUCCESS, 25 pruebas dirigidas en tres XML originales y 10 originales reutilizados de rutas sin cambios. Cierre checkpoint `9d99271d07c2794d2af339ed8c823dea1a1a2067`.
- Comparación W06 checkpoint `7c717d5170ed6535cc85cb8525c63cd627ce364b` a W07 cierre: 41 commits, 62 archivos reportados por GitHub; W07 modificó rutas de W06 incluyendo `Sql16DevW06PinnedHost.kt`, `RealityW06Sql16AtomicAdmission.kt`, `RealityW06Sql16PinnedCore.kt`, `RealityW06Sql16ReviewedApply.kt`, `RealityW06Sql16FinancePolicyOwner.kt` y los hosts de Undo. Esto exige una auditoría **diferencial de interacción**, no reconvertir las evidencias históricas de W06 en pruebas nuevas del último SHA.
- Run antiguo W06-3C `47453791516` en commit intermedio W07 `ff275c7a...` terminó FAILURE en el paso `Verify exact scope and READY parent`; el paso de test quedó SKIPPED. El workflow antiguo se dispara por cambios en un test compartido, aunque su guard de unidad histórica sólo acepta el permiso W06-3C. El FAIL indica choque de scope de workflow, no un JUnit W06 fallido. No ocultar otros fallos sin examinar sus jobs.
- La rama `work/s3-night-20261102` tenía `protected=false` y checks requeridos desactivados durante la auditoría. La guardia SUCCESS por sí sola no impide integración de futuros pushes rojos.
- El puntero al cierre W07: `W07_CLOSED_GLOBAL_B7_PASS_DEV`, W08 READ_ONLY, permiso BLOCKED/rutas vacías y writer RELEASED al inicio de esta auditoría. No confundir RELEASED con Dot ejecutando o no.

## B2 — Conservación de garantías
Mantener writer global CAS, puntero real, separación de permisos Household/Finance, idempotencia, recibo único, fail-closed ante UNKNOWN, rollback/recovery y Undo autenticado. Conservar los 20 renglones W06 y 25+10 W07 como series de evidencia **distintas**. No cambiar V2 productiva, SQL16 productivo, pagos externos, stock real, Android físico, Auto/Noche, egress ni main/V4.4.

## B3 — Hallazgos y priorización
- **H1 REPRODUCIBILIDAD, BAJA — MITIGADA DOCUMENTALMENTE:** replay directo del verificador W06 requiere pin del manifiesto pre-cierre; la auditoría independiente ya dejó SHA y procedimiento. Helper nuevo sólo mediante B1–B5, permiso exacto y CI propios.
- **H2 OBSERVABILIDAD DE CI, MEDIA — ABIERTA:** workflows W06 históricos se disparan al tocar tests compartidos y fallan en scope antes de ejecutar pruebas. Proponer una corrección de disparadores/condiciones que mantenga fail-closed por unidad y evite falsos rojos. No desactivar guardias ni alterar workflows sin nuevo B1–B5/READY/B6/B7.
- **H3 REGRESIÓN DIFERENCIAL, MEDIA — COBERTURA PARCIAL DOCUMENTADA:** W07 modificó componentes W06. La aceptación W07 en su SHA exacto incluye 25 tests dirigidos, entre ellos negativos de modo legacy/retrocompatibilidad, pero NO equivale a reejecutar las 20 filas históricas W06 sobre HEAD W07. Al abrir W08, construir una matriz de impacto ruta→invariante→prueba, enfocada en las mutaciones W07 sobre W06; correr sólo nuevas/afectadas autorizadas, sin repetir evidencias ya certificadas sin motivo.
- **H4 ENFORCEMENT SERVIDOR, ALTA OPERATIVA — ABIERTA:** rama sin protección required-status. Requiere configuración GitHub adecuada y validación con un caso rojo controlado antes de afirmar bloqueo real. No cambiar branch protection desde un agente sin acceso/permiso de administración.
- **H5 CONTINUIDAD, MEDIA — MEJORA DOCUMENTAL:** AGENTS.md conserva múltiples handoffs históricos; el puntero y HEAD prevalecen. Incorporar la rutina V1 a la parte superior sin eliminar los controles ni reescribir historia.

## B4 — Método Dot autonomía recuperable V1
1. Reanudar desde HEAD remoto, `AGENTS.md`, `FARO_CONTINUITY_POINTER.json`, `FARO_PROTOCOL_WORK_PERMIT.json`, writer CAS, CI y documentos B7 actuales; reconciliar antes de actuar, nunca elegir misión por un texto histórico que contradiga el puntero.
2. Recorrer la cola autorizada **por paquetes integrales coherentes** (máx. 20 rutas literales, salvo restricción más fuerte), con B1–B5 diferenciales, guardia SUCCESS, READY separado, preflight exacto, CAS, B6, liberar writer, CI XML original, B7 y checkpoint. Encadenar el siguiente paquete autorizado en el mismo ciclo cuando el entorno lo permita, sin pedir aprobación para cada subpaso permitido.
3. Durante CI en curso o writer ajeno HELD: preparar investigación y B1–B5 READ_ONLY sin mutaciones ni toma de writer. No convertir esperas de red en falsos cierres.
4. Una unidad BLOCKED/NO-GO no habilita código por voluntad de continuar. Preparar alternativas independientes en READ_ONLY o cerrar con bloqueo real. W08 actual sólo READ_ONLY hasta nuevo GO/READY. Nunca adquirir writer para simular actividad.
5. Publicar estado verificable *en los checkpoints normales*, no en commits repetitivos: fase/unidad, SHA exacto, guardia, CI/artefacto/XML, permiso, writer, razón de STOP y próximo trabajo. `CI in_progress` prueba CI en curso; `writer HELD` prueba exclusión; ninguna señal por sí sola demuestra que Dot esté realizando trabajo intelectual en ese instante.
6. Ante límites del producto o corte de turno, dejar checkpoint durable, RELEASE writer si se posee y reanudar por los mecanismos reales disponibles. No prometer ejecución perpetua en segundo plano ni activar cronogramas o robots no autorizados.
7. Una computadora/navegador de Dot es instrumento opcional de consulta y operación; no sustituye GitHub CAS, guardias, pruebas ni HEAD real. Preferir integración GitHub y CI con resultados verificables.
8. Mantener una sola fuente de coordinación: puntero+HEAD; este documento es método, NO otra cola de permisos. W08 roadmap READ_ONLY primero; no inventar automatizaciones ni nuevo owner funcional.

## B5 — Dictamen de auditoría
**GO** para mantener W06 y W07 CLOSED GLOBAL B7 **en DEV y su alcance certificado**, y para introducir este método documental de continuidad.
**NO-GO** para alegar que la suite W06 completa pasó sobre HEAD W07, eliminar fallos CI sin analizarlos, escribir código W08 sin READY, activar producción, modificar workflows/guardia sin auditoría, o declarar protección required-status habilitada.

## Pruebas y condición de cierre de este cambio
Cambios sólo docs/AGENTS; nuevo código funcional, nueva suite JVM/Android, XML nuevos y permisos READY **NOT_RUN**. Verificación del cambio: confirmar SHA del commit documental, guardia `seven-block-evidence` SUCCESS sobre ese SHA y writer CAS remoto RELEASED. La ausencia de pruebas nuevas no modifica certificaciones W06/W07. Si guardia/checkpoint/writer no son verificables, declarar turno bloqueado sin inventar PASS.
