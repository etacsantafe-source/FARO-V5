# FARO_PRODUCT_PHASE1_EXECUTIVE_GAP_AND_READINESS
FARO V5 · Producto Primero Fase 1 · 2026-12-08 · auditoría diferencial DOC_ONLY.
Rama work/s3-night-20261102, baseline HEAD fd16ef42dd79263c8fa072fea208e4627608e540.

## Dictamen ejecutivo
**La arquitectura de FARO V5 tiene funciones importantes certificadas en DEV, pero no está certificada una app de uso cotidiano con la UX aprobada y todos los recorridos en G15.** No hay justificación para rehacer W01–W10; la deuda principal es producto/host/UX/integración y aceptación física segura. No confundir lo instalado para experimentar con el producto final.

### 1. Cuánto falta
- HITO A V5 UTILIZABLE: Chat-first, drawer, Inicio/Radar, manual offline real en Finanzas/Objetivos/Asuntos/SmartCompra/Cocina y Review/receipt/Undo/recovery probados desde una app candidata única en G15. **0/22 recorridos LISTO_REAL y 0/30 UX LISTO_REAL**, no cero funcionalidad: 17 flujos y 20 UX tienen evidencia DEV aplicable, 5 flujos/9 UX parciales, 1 UX sin verificar.
- HITO B V5 COMPLETA: IA opcional autorizada, fuentes/conectores, promociones/análisis avanzado y posibles automatizaciones después de autorización y criterios independientes. Sin denominador congelado, no asignar porcentajes ni fecha.
- Esfuerzo orientativo de HITO A: 31–60 jornadas de ingeniería, 6–12 semanas de dedicación completa para un perfil experimentado, **alta incertidumbre**, más disponibilidad física humana y nuevos permisos. No calendario ni trabajo en segundo plano. Desglose y dependencias en [backlog](FARO_PRODUCT_PHASE1_PRIORITY_BACKLOG_20261208.md).

### 2. Cómo está la UX
- P00/P06 aprobados: FARO abre en Chat; drawer único, Buscar cabecera, Herramientas acordeón; Inicio muestra Radar con máximo cuatro señales honestas; Finanzas muestra gráfico M-6..M+5, cero visible y negativo rojo sólo bajo cero, cuentas debajo y M0 detallado/M+1..M+5 resumidos; Cocina está dentro SmartCompra.
- [W10A](FARO_S4_W10A_SHELL_HEADER_TOOLS_B7_20261205.md) CI47525430976 y [W10B](FARO_S4_W10B_RESTORED_CHAT_DRAWER_B7_20261205.md) CI47529976037 prueban partes de navegación. [W08](FARO_S4_W08_GLOBAL_B7_FINAL_DEV_20261204.md) CI47470859516 y [W10H](FARO_S4_W10H_EXPANDED_FINANCE_GRAPH_B7_20261205.md) CI47538287146 prueban proyección/expansión DEV. [W09](FARO_S4_W09_GLOBAL_RADAR_B7_FINAL_DEV_20261205.md) CI47524285698 prueba Radar con grants.
- Código fuente real del launcher W11: v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt @blob 50fb76df7e3b9ae26adbfaf82e580065b7a66c25 inicia con LinearLayout y botones DEV de preparación, y recién después abre Chat Compose. **No cumple como landing final aprobada**, pero no es un defecto de la variante W11 pensada para pruebas.
- Brechas no verificadas en producto: dibujo pixel real de cruces por cero/leyenda, TalkBack hablado, frío chat vacío viejo, >7 recientes, M+4 exacto, conversación IA en vuelo, UNKNOWN bajo navegación. No afirmar que todos esos comportamientos fallan: faltan evidencias correspondientes. [UX30](FARO_PRODUCT_PHASE1_UX30_MATRIX_20261208.md).

### 3. Qué parte de la visión original está respaldada
- Código y evidencia DEV: Finance9 W01, Objectives W02, Matters/Avisos locales W03, comercial W04, Stock/Cocina SQL16 W05, AtomicApply dos owners W06, checkout interno W07, proyección W08, Radar W09, cuatro receipts auténticos de owners distintos sin repetición W10 y revocación en split/reinicio W11-A. Los SHA/CI/XML se conservan como certificados de ese alcance, no recertificados aquí.
- Falta: experiencia integral Chat-first en un host único usando permisos pertinentes, uso de datos locales verdaderos bajo autorización, flujo manual natural completo y aceptación física G15 con recibos y accesibilidad. Live IA/egress/OS delivery/automatización/productivo OFF.

## Tablero de evidencia de Fase 1
| Rubro | Examinados | Evidencia DEV aplicable | Pendiente o incierto | LISTO_REAL demostrado |
|---|---:|---|---|---:|
| Recorridos P05 | 22/22 | 17 PASS_DEV_LIMITADO | 5 PARCIAL | **0/22** |
| Escenarios P06 | 30/30 | 20 PASS_DEV_LIMITADO | 9 PARCIAL + 1 NO_VERIFICADO | **0/30** |
| W10 integración DEV | Matriz histórica | CI47574579443 1/1, cuatro receipts | No acepta instalación cotidiana/G15 | NO |
| W11-A emulador API35 | Matriz histórica | CI47606666930 4/4 | No habilita W11-B ni Hito A global | NO |
| G15 campaña previa | Parcial | APK66/Android15; Termux SELFTEST 17/17 | Radar 0/6 sin grant; Finance 2/6 visual; Apply/receipt INCONCLUSO; TalkBack no | NO |
| Hito B avanzado | Sin denominador aprobado | Sin LIVE externo probado | Definir y autorizar cada capacidad | NO MEDIBLE |

## Árbol cualitativo
```text
FARO V5
├─ Kernel / SQLite / CAS / receipts / Undo      CERTIFICADO DEV
├─ Chat/Workspace / drawer                    PARCIAL producto; shell DEV
├─ Inicio + Radar C                           CERTIFICADO DEV / PARCIAL producto
├─ Finanzas cuentas/pagos/presupuesto         CERTIFICADO DEV / PARCIAL producto
├─ Finanzas 12 meses y gráfico                CERTIFICADO DEV / UX G15 pendiente
├─ Objetivos/Asuntos                          CERTIFICADO DEV / PARCIAL producto
├─ SmartCompra/Cocina                         CERTIFICADO DEV / PARCIAL producto
├─ UX visual + TalkBack hablado               PENDIENTE aceptación
├─ Host cotidiano Chat-first único            PENDIENTE
├─ G15 aceptación completa                    NO-GO con prueba incierta
├─ W11-B runner físico                        PREAUDIT, NO_READY_B6
└─ V2 productiva / Auto / Noche / Hito B       OFF / NO APROBADO
```

## Riesgos que no se levantan
CRÍTICO: Finance Apply/receipt visto INCONCLUSO en G15, nunca volver a Aplicar para ‘probar’. ALTO: usuario/no autorizado≠saldo cero; owner ACL/grants se revalidan. ALTO: fixtures sintéticos de DEV no son evidencia de productivo; prohibido instalar/re-firmar/sobrescribir W11. ALTO: W11-B necesita par app+test del mismo firmante y paquete distinto, con permiso e intervención humana. MEDIO: paridad UX P06 no comprobada con screenshots/TalkBack hablado. ADMINISTRATIVO: el postclose W09/W10 conserva H2/H4 requerimientos de GitHub sin sello final, fuera del delta producto.

## Auditoría en siete bloques (documental)
- B1: recuperar AGENTS, HEAD, writer, permiso BLOCKED, handoff, P00–P08 y fuentes W01–W11 con SHA/CI.
- B2: legado V4.4 se consulta sólo vía P02/P03 y referencia P00/P06; no copiar runtime ni confundir contratos V5 con host funcional.
- B3: comparaciones P04/P07/P08 y patrones existentes reutilizados; no abrir tecnología nueva ni fingir B3 de una unidad funcional futura.
- B4: unificación de 22 recorridos, 30 UX, backlog resultado-humano, hito A/B y cobertura.
- B5: evitar 22/22 o 30/30 PASS falso, no inventar bug de una variante instrumental ni autorizar movimiento real, no borrar orígenes ni G15.
- B6: exclusivamente nueva documentación y puntero, **cero cambios de app/código/CI funcional**.
- B7: condición posterior de HEAD real, diff exactamente cinco docs/v5, guardia exitosa por SHA y writer RELEASED. Los resultados no se declaran certificados hasta verificarlo.

## Siguiente unidad, NO INICIADA
Fase 2 preparación diferencial de P0-01..04: Chat, Inicio, Finanzas. Antes de programar: B1–B5 específicos, guard, permisos READY por rutas exactas y writer exclusivo. W11-B sigue NO_READY_B6. Sin trabajo nocturno, programaciones automáticas, aplicaciones reales ni nuevos tests G15.

Referencias: [handoff](FARO_V5_PRODUCT_FIRST_PHASE1_HANDOFF_20261208.md), [P05](FARO_S4_P05_FUNCTIONAL_PRODUCT_SPEC_20261113.md), [P06](FARO_S4_P06_FINAL_UX_SPEC_20261113.md), [W10](FARO_S4_W10_GLOBAL_INTEGRATED_UX_B7_FINAL_DEV_20261205.md), [W11-A](FARO_S4_W11_A_READY_FOR_G15_B7_AND_DELIVERY_20261206.md), [W11-B](FARO_S4_W11_B_PHYSICAL_INSTRUMENTATION_PREAUDIT_20261206.md).

Estado DOC_ONLY: sin cambio funcional; ningún test ejecutado en esta fase; permiso funcional BLOCKED; V2 productiva, Auto y Noche OFF.
