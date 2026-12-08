# FARO V5 · PRODUCT FIRST · Fase 1 — Mandato durable y handoff
Fecha: 2026-12-08 (Argentina).
Unidad documental: `S4_PRODUCT_FIRST_PHASE1_HANDOFF_20261208`.
Estado: **READY_FOR_READ_ONLY_AUDIT**. La fase 1 **no empezó** en este turno. Documento de continuidad, **no** permiso de código ni cierre global W11/S4.

## 0. Decisión humana y objetivo

El usuario expresa, por prioridad: **(1) cuánto falta realmente para terminar FARO, (2) desviación de UX respecto del diseño aprobado, (3) si la app cumple la visión original**. Se aprueba **cambiar la secuencia de evaluación**, sin tirar la arquitectura ni afirmar que la app ya está lista: primero auditoría diferencial de producto, después recuperación de UX, luego recorridos completos y aceptación/integración.

**Eje rector:** "La IA piensa, FARO ejecuta"; chat-first real, interacción en lenguaje humano, local-first, owner y permisos por dominio, ApplyPlan/Review/receipt/Undo/recovery; no interfaz final dominada por controles DEV ni dependencia de pagos/APIs externas. Prioridad de la futura ejecución tras auditar: **Chat + Inicio + Finanzas**, y luego Objetivos, Asuntos y SmartCompra/Cocina, subordinada a hallazgos y dependencias reales.

**Dos hitos diferenciados:**
- **A. V5 UTILIZABLE:** Chat, navegación, dominios esenciales, consulta/registro/corrección local reales, transacciones/recibos seguros y UX coherente en G15. No equivale a productiva ni se da por lograda.
- **B. V5 COMPLETA:** visión integral (IA/posibles conectores autorizados, análisis, promociones, Radar transversal, automatizaciones solamente si en el futuro se autorizan, funciones avanzadas) con criterios de evidencia. No inferir que todas las ideas están aprobadas ni que V2 productiva está habilitada.

## 1. Autoridad de fuentes: NO reabrir decisiones aprobadas

Leer primero en el nuevo chat: `AGENTS.md`, `docs/v5/FARO_CONTINUITY_POINTER.json`, `docs/v5/FARO_PROTOCOL_WORK_PERMIT.json`, `docs/v5/FARO_V2_PROTOCOL_RESTITUTION_AND_RETRO_AUDIT_20261104.md`, y después:
- P00 matriz de autoridad: `docs/v5/FARO_S4_P00_DECISION_AUTHORITY_MATRIX_20261112.md`.
- P01 inventario de implementación V5: `docs/v5/FARO_S4_P01_V5_IMPLEMENTATION_INVENTORY_20261112.md`.
- P02/P03 comparación V4.4/V5: `docs/v5/FARO_S4_P02_V44_HISTORICAL_AUDIT_MATRIX_20261113.md`, `docs/v5/FARO_S4_P03_V44_TO_V5_REUSE_DELTA_MATRIX_20261113.md`.
- P04 benchmarking preexistente: `docs/v5/FARO_S4_P04_BENCHMARK_DELTA_20261113.md`.
- **P05 fuente de 22 recorridos:** `docs/v5/FARO_S4_P05_FUNCTIONAL_PRODUCT_SPEC_20261113.md`. Sus recorridos son requisitos/candidatos documentados, **no 22 PASS**.
- **P06 fuente de UX:** `docs/v5/FARO_S4_P06_FINAL_UX_SPEC_20261113.md`. U01–U06 aprobadas por usuario; U07 proviene de P00; U08–U11 **no aprobar automáticamente**. Casos UX01–UX30 **definidos, no automáticamente probados**.
- P07 integración/ownership: `docs/v5/FARO_S4_P07_B7_FINAL_20261113.md` y su B1–B5. Opción A compra/pago (una Review humana, dos owners, atomicidad real) aprobada en alcance documentado.
- P08 mapa de paquetes: `docs/v5/FARO_S4_P08_W00_W11_B1_B5_20261115.md`, de origen documental; las evidencias posteriores W01–W11 **prevalecen** en su propio SHA y alcance.
- W10 cierre UX-integración DEV (no producto final): `docs/v5/FARO_S4_W10_GLOBAL_INTEGRATED_UX_B7_FINAL_DEV_20261205.md`.
- W11-A entrega `docs/v5/FARO_S4_W11_A_READY_FOR_G15_B7_AND_DELIVERY_20261206.md`; W11-B preauditoría física separada `docs/v5/FARO_S4_W11_B_PHYSICAL_INSTRUMENTATION_PREAUDIT_20261206.md`.

**Precedencia:** decisión humana explícita > especificación aprobada vigente > código/CI original efectivamente comprobado para SHA/alcance > informes históricos > hipótesis. Ante contradicción, anotar brecha y evidencia; no actualizar aceptación por inferencia ni cambiar specs sin intervención humana.

## 2. Fase 1: auditoría diferencial de producto (READ_ONLY, en chat nuevo)

**Misión:** responder con evidencia a las 3 preocupaciones del usuario, sin programar, sin instalar nada y sin volver a ejecutar suites PASS por inercia.

Tareas encadenadas:
1. Revalidar HEAD real, guardia de checkpoint, puntero, permiso y writer. Recuperar P05/P06/P07/P08 y el código/CI vigente; identificar paquetes DEV de prueba versus rutas utilizables realmente.
2. Construir **matriz de 22 recorridos P05** (F01–F07, O01–O03, A01–A03, S01–S05, R01–R02, C01–C02). Para cada uno: resultado humano esperado, UI/host/owner/almacenamiento existente, evidencia puntual (ruta/commit/CI/XML), ausencia de prueba, alcance DEV vs real, estado y siguiente delta mínimo. **Contar 22, no confundir con 180 descriptores.**
3. Construir **matriz de 30 pruebas UX P06** (UX01–UX30): aprobación humana correspondiente, pantalla/control exigido, implementación actual, pruebas visuales o automáticas certificadas de ese SHA, brecha y criterio de aceptación, distinguiendo datos de ejemplo y UX real.
4. Contrastar pantallas esenciales y navegación **Chat (entrada), Inicio/Radar, Finanzas, drawer/Herramientas, Objetivos, Asuntos y SmartCompra/Cocina** con P06. No pedirle al usuario otra ronda de pruebas físicas hasta tener pruebas automatizadas apropiadas. No convertir la pantalla técnica `FARO W11 DEV` en la supuesta UX definitiva; tampoco asumir que existe la UX final solo porque W10 emulador pasó.
5. Separar `LISTO_REAL` (evidencia aplicable), `PASS_DEV_LIMITADO`, `PARCIAL`, `AUSENTE`, `DEFECTO_CONFIRMED`, `NO_VERIFICADO`; reportar por separado **función**, **UX** y **prueba**. No atribuir fallo a la implementación por un síntoma ambiguo y no confundir documento de diseño con código.
6. Reusar el histórico de B7 sin repetir. Inspeccionar el delta actual P05/P06 vs código, datos, permisos, recibos y UX; identificar evidencia ausente con pruebas **mínimas**. Diferenciar bug real, limitación del sandbox sintético, ausencias funcionales y decisiones de producto aún pendientes.
7. Entregar **backlog priorizado por resultados de usuario**, primero Chat + Inicio + Finanzas. Agrupar las correcciones por flujos completos, con dependencias, riesgo, esfuerzos por rango y prioridades, evitando microtareas administrativas. Dot/Work puede implementar **después**, respetando B1–B7, guardia, permisos exactos, writer CAS y CI.
8. Definir un **marcador de readiness** verificable para hitos A/B: denominador en flujos y UX, cuántos `LISTO_REAL` demostrados, cuáles bloqueados, prueba mínima faltante. Estimar cuánto falta **con intervalos y supuestos explícitos**, no porcentaje de commits como producto ni fechas de entrega sin evidencia.

**Evidencia física G15 conocida para priorizar, no convertir en certificación global:** Moto G15 Android 15/API35, W11 APK66 sintética instalada; kit Termux SELFTEST 17/17, diagnóstico parcial, Radar navegación/Compose y 0/6 sin permiso, cobertura 2/6 visual con fuente Finanzas, revocación 0/6 tras retorno comprobada visualmente; Finanzas Review aprobada pero Apply/receipt **INCONCLUSO**. Por seguridad **no repetir Apply**, no borrar datos. Verificar que esos resultados están limitados a la sesión física y el binario correspondiente.

**W11-B paralelo NO alterado:** PREAUDIT_RECORDED_NO_READY_B6, permiso BLOCKED. Su propuesta de futura ejecución física requiere un **par nuevo app+test APK** en paquete/UID separado y mismo firmante; no instrumentar ni reemplazar `ar.com.faro.alpha.w11g15dev` con otra firma. Si el usuario no está disponible, no pedir pasos, emparejamiento ADB ni autorizaciones de instalación.

## 3. Formato obligatorio de entrega de la Fase 1

Publicar **por auditoría READ_ONLY + B7 DOC_ONLY si correspondiere**:
- `FARO_PRODUCT_PHASE1_22_FLOWS_MATRIX` (22/22 examinados; estado y evidencias, no 22/22 PASS).
- `FARO_PRODUCT_PHASE1_UX30_MATRIX` (30/30 examinados).
- `FARO_PRODUCT_PHASE1_PRIORITY_BACKLOG` (flujo del usuario, gap, evidencia, dependencia, riesgo, alcance inicial, tamaño estimado; Chat+Inicio+Finanzas como primer candidato).
- `FARO_PRODUCT_PHASE1_EXECUTIVE_GAP_AND_READINESS`: qué falta para Hito A/Hito B, alcance real/DEV, incertidumbres y criterios binarios de aceptación.
- Un resumen humano visual en chat: árbol de producto con `HECHO / PARCIAL / PENDIENTE / BLOQUEADO`, evitando aparente progreso artificial.

**Cierre:** cada conclusión debe citar ruta/commit/CI/XML/observación física o marcar NO_VERIFICADO. Si no pueden evaluarse los 52 ítems, dejar cobertura exacta y lo pendiente. Solo después definir paquetes de Fase 2, sin ejecutar B6 funcional ni activar auto, pagos, stock real, V2 productiva o nube. Puntero de continuidad con referencia a documentos publicados y writer RELEASED.

## 4. Guardias y límites innegociables

- **Este handoff es DOC_ONLY** y se publica con writer global CAS. No cambia `v5/**`, `scripts/v5/**`, workflows ni permisos.
- Fase 1 en el **próximo chat** es de investigación/auditoría READ_ONLY. La autorización del usuario para la Fase 1 no habilita código ni escritura funcional ni otros procesos autónomos indefinidos.
- Respetar `AGENTS.md`, B1–B7 y guardia. No usar APIs pagas; no ISO/IRAM; no afectar `main`, V4.4, otros paquetes FARO, datos reales ni ninguna cuenta. "La IA piensa; FARO ejecuta".
- Evitar reabrir W01–W10 cerradas en su alcance DEV; lo que falte para producto será **delta** sobre su cierre, no reclasificar CI histórica como fallida.
- Si un externo (Dot/Work) modifica HEAD o writer, pausar y revalidar antes de escribir. No competir con un escritor activo.
- **Este turno:** no se corrieron pruebas Android ni se generó APK; solo checkpoint documental y su guardia GitHub, que debe verificarse por SHA. No presentar Fase 1 como iniciada.

## 5. Frase de reanudación para chat nuevo

`FARO V5 — INICIAR FASE 1 PRODUCTO. Recuperá el checkpoint, AGENTS, permiso y writer; leé docs/v5/FARO_V5_PRODUCT_FIRST_PHASE1_HANDOFF_20261208.md y P05/P06/P07/P08. Hacé la auditoría diferencial READ_ONLY de los 22 recorridos y 30 pruebas UX, con evidencia exacta y backlog priorizado Chat+Inicio+Finanzas. No programar, no repetir B7, no intervenir el G15, no alterar W11-B. Publicá el resultado documental/checkpoint y liberá writer. Continuá autónomamente hasta cerrar la Fase 1 o documentar un bloqueo real.`

## 6. Estado de partida antes de este documento

HEAD `ad60e41bc6730c5dd8386a77a48bb6853c8dfddd`; writer RELEASED epoch 3621, permiso funcional BLOCKED. W11-B preauditoría publicada; su guardia anterior 47728471865 SUCCESS. El checkpoint final de este handoff **debe actualizarse y confirmarse vía GET** después de publicar el documento y puntero. Los resultados reales de la Fase 1 siguen **NOT_STARTED**.
