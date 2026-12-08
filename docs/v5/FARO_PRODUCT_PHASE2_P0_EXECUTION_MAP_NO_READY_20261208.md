# FARO V5 · Producto Primero Fase 2 · Mapa P0 y continuidad, SIN READY
Fecha 2026-12-08 (Argentina). Unidad `S4_PRODUCT_FIRST_F2_P0_PREAUDIT_DOC_ONLY_20261208`. Baseline `14d0631c675c0fccf54e2bdb6787d80c102fbd47`, rama `work/s3-night-20261102`.
**SALIDA: P0-01/P0-02/P0-03/P0-04 diferencial PREAUDIT_DOCUMENTED_NO_READY.** No autorización B6, no código, no nuevas pruebas, no cambios de G15, ni automatización. Sólo relevamiento, propuesta y checkpoint.

## Avance verificado de producto, separado de readiness
- Fase 1 `FARO_PRODUCT_PHASE1_22_FLOWS_MATRIX_20261208.md`: 22/22 auditados, 17 PASS_DEV_LIMITADO + 5 PARCIAL, **0/22 LISTO_REAL**. UX30: 30/30 auditados, 20 PASS_DEV_LIMITADO + 9 PARCIAL + 1 NO_VERIFICADO, **0/30 LISTO_REAL**. Estos valores NO cambiaron en Fase 2 preauditoría.
- Cierres originales W01–W11 se mantienen en sus SHA y XML sin reejecución. Guard de Fase1 `48105160381` SUCCESS, checkpoint `14d0631c675c`, writer inicial RELEASED epoch 3625.
- P0-01 y P0-02 B1–B5: `FARO_PRODUCT_PHASE2_P0_CHAT_HOME_B1_B5_20261208.md`. P0-03 y P0-04 B1–B5: `FARO_PRODUCT_PHASE2_P0_FINANCE_B1_B5_20261208.md`.

## Árbol de dependencias del Hito A
```text
FASE 2 PRODUCTO PRIMERO
├── G0 Contrato de variante/product-host aislado y permisos      PREAUDIT; NO READY
│   ├── Identidad/UID y raíz separados de todas las FARO
│   ├── Policy de opener, grants foreground y recover de Workspace
│   └── No instalar/re-firmar W11 ni tocar el G15
├── P0-01 Chat directo, drawer y borradores                  PREAUDIT; NO B6
│   ├── Conserva W10A/B/C y S3 pruebas certificadas
│   └── Nuevos negativos P0C-T01..T05; sin IA obligatoria
├── P0-02 Inicio / Radar C                                 PREAUDIT; NO B6
│   ├── Depende del shell P0-01 y de read-grants independientes
│   └── Reusa W09; nuevos negativos P0H-T01..T04
├── P0-03 Finanzas sólo lectura                          PREAUDIT; NO B6
│   ├── Depende de G0, shell, Finance9, W08/W10H
│   └── Nuevos negativos P0F-R01..R04; asOf/cero/rojo/monedas
├── P0-04 Finanzas mutación                              PREAUDIT; NO B6
│   ├── Requiere P0-03+Workspace+Finance9+Review/Receipt
│   └── Reusa W01/W06/W07/W10; negativos P0F-W01..W06
├── G5 Test integrado NUEVO, sólo de los deltas           NO PLANIFICADO/NO READY
│   └── API35/200%/XML original y guard por SHA tras B6 autorizado
└── G6 Aceptación física final en paquete nuevo           NO READY / intervención humana
    └── W11-B sólo preauditoría; nuevo par app+test de un firmante
```

## Resultado funcional por paquete y puerta dura
| Orden | Unidad | Producto visible exigido | Evidencia DEV reutilizable | Pruebas diferenciales diseñadas | Estado | Puerta antes de B6 |
|---|---|---|---|---|---|---|
| 0 | G0 | Host Chat-first sin herramientas internas ni privilegios implícitos | W11-A packaging/foreground y W10Q integración | Identidad, root, firma, manifest, ACL y recuperación definidos, sin cambiar W11 instalada | NO_READY | Diseño de sourceSet/UID/owner aceptado, B1–B5 específicos, guard y permisos exactos |
| 1 | P0-01 | Abrir Chat habitual; conversaciones reales, pins, borrador, navegación | W10A/B/C, Workspace/S3 | P0C-T01..T05 (5 propuestas NO RUN) | PREAUDIT_ONLY | G0 + scope exacto de rutas y tests, garantía sin auto-Apply |
| 2 | P0-02 | Inicio con Radar C/hallazgos sin falsa tranquilidad | W09 cap4, revoke y Matter exacto, W11 foreground | P0H-T01..T04 (4 NO RUN) | PREAUDIT_ONLY | P0-01 + grants/epoch/foreground y feedback no-canónico |
| 3 | P0-03 | Finanzas: 12 meses, cuentas, M0 y cinco, cero/rojo, detalle | W01 lectura, W08 motor, W10H expansión | P0F-R01..R04 (4 NO RUN) | PREAUDIT_ONLY | G0/P0-01 + lectura Finance autorizada sin stock/otros owners |
| 4 | P0-04 | Finanzas: cuenta/gasto/transferencia/presupuesto con receipt trazable | W01, W06, W07, W10Q | P0F-W01..W06 (6 NO RUN) | PREAUDIT_ONLY | P0-03 + Review/Apply/owner/receipt/UNKNOWN fail-closed |

## B1–B5 común, diseño y documentación que no se saltea
1. B1 evidence: SHA/CI/XML de W01–W11 y código real para cada seam, no hacer campaña global de tests repetidos.
2. B2 compare: P02/P03 V4.4 sólo read-only; P06 es UX aprobada. Mantener kernel V5 con cinco owners, no crear 2.° SQLite/Reality.
3. B3 research: Android state-saving/lifecycle/semantics y arquitectura offline-first (developer.android.com), Actual Budget como referencia visual/contable sólo; sin añadir servidor/red ni copiar código externo. Ver URLs/evaluación en dos informes B1–B5.
4. B4 unify: resultado humano por recorrido completo, no por microcommit; integrar puertos existentes primero, después presentar datos en Compose, finalmente escritura autorizada.
5. B5 red: STOP en tokens/UID dudosos, ACL/epoch stale, recibo UNKNOWN, doble tap, falta de evidencia original, import de datos reales, permisos productivos o necesidad de cambiar main.

## Decisiones que siguen cerradas o pendientes
- P00 y P06 U01–U07 no se reabren: Chat primero, drawer único sin barra inferior, Herramientas desplegable, Radar C no raíz, gráfico de 12 meses con cero/rojo negativo y Cocina dentro SmartCompra.
- U08 filtros ampliados, U09 ownership/matemática, U10 navegación durante Apply/IA, U11 egress/privacidad quedan pendientes en sus alcances; no sustituir por aprobación por omisión.
- Diferencia exacta de host: `FaroV5V2CoreDevActivity.kt` W11 muestra panel de pruebas; `FaroV5W01FinanceDevActivities.kt` usa Activity nativa distinta y ticket 10s; `FaroV5ShellNavigation.kt` ya tiene Compose con puertos opcionales. No “arreglar” quitando checks de UID ni traspasando permisos.
- W11-B `FARO_S4_W11_B_PHYSICAL_INSTRUMENTATION_PREAUDIT_20261206.md` sigue PREAUDIT_RECORDED_NO_READY_B6. La prueba G15 Finance Review→Apply/recibo INCONCLUSO está cerrada a nuevos intentos sobre la instalación existente.

## Estado administrativo y siguiente checkpoint
- No se crean tareas automáticas ni programación, no se activa SQL16 productivo/V2 productiva/Auto/Noche, no instalar ni borrar paquetes FARO y no pagar APIs. Permiso `FARO_PROTOCOL_WORK_PERMIT.json` queda BLOCKED con rutas [].
- La salida DOC_ONLY publica estos 3 informes y actualiza el puntero. Verificar commit, lista de cuatro archivos docs/v5, guard SUCCESS exacto SHA y writer RELEASED antes de declarar cierre administrativo.
- Próxima misión (no iniciada): resolver **G0 contrato de variante-producto aislada** y escoger rutas exactas para P0-01; requiere autorización humana nueva de implementación, B1–B5 específicos y guard antes de emitir READY. No iniciar P0-02/03/04 funcional hasta que su dependencia esté asegurada.

## Señales
PREAUDIT_ONLY | B6_NOT_RUN | B7_FUNCTIONAL_NOT_RUN | G15_UNTOUCHED | PERMIT_BLOCKED | WRITER_RELEASE_REQUIRED
