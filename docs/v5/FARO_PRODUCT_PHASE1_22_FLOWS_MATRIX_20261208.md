# FARO_PRODUCT_PHASE1_22_FLOWS_MATRIX
FARO V5 · Auditoría diferencial solo documental · 2026-12-08
Rama work/s3-night-20261102; baseline HEAD fd16ef42dd79263c8fa072fea208e4627608e540.

**Cobertura 22/22 examinados. LISTO_REAL 0; PASS_DEV_LIMITADO 17; PARCIAL 5. No equivale a 22/22 pruebas ejecutadas.**
Fuente de requisitos: [P05](FARO_S4_P05_FUNCTIONAL_PRODUCT_SPEC_20261113.md) (22 identificadores, no catálogo de 180 operaciones). Autoridad UX: [P06](FARO_S4_P06_FINAL_UX_SPEC_20261113.md) y P00; arquitectura/owners P01/P07/P08. Evidencia posterior W01–W11 prevalece sobre el inventario de 2026-11-12.

| ID | Resultado humano esperado | UI / owner / almacén observado | Evidencia histórica original | Estado diferencial | Delta mínimo / prueba nueva pertinente |
|---|---|---|---|---|---|
| F01 | Arrancar Chat; drawer e historial/draft correctos | Workspace SQLite, Compose; launcher W11 abre panel técnico previo | W10A/W10B + Activity actual | PARCIAL | Chat landing ordinario; frío con vacío reciente vs archivado |
| F02 | Crear cuenta con nombre/moneda/apertura, recibo | Finance9/Reality/Review DEV | W01 CI44391048218 | PASS_DEV_LIMITADO | Unir alta→lectura desde host normal, con identidad y saldo verificados |
| F03 | Ingreso/gasto con cuenta, categoría, aprobación y recibo | Finance9/Apply/Workspace DEV | W01 CI44391048218; W10 CI47574579443 | PASS_DEV_LIMITADO | Navegación Chat→Review→receipt, evitar doble asiento |
| F04 | Transferencia origen/destino indivisible | Finance9 transacción + rollback | W01 CI44391048218 | PASS_DEV_LIMITADO | Validación UI integrada de ambos efectos y error del segundo |
| F05 | Deudas/cuotas, fechas, pago explícito y M+36 | Finance9/plan mensual/corrección | W01 CI44391048218; W08 CI47470859516 | PASS_DEV_LIMITADO | Mostrar ciclo íntegro, sin vencimiento contado como pago |
| F06 | Presupuesto mensual por moneda/categoría | Finance9 + budget en W10 | W01 CI44391048218; W10 CI47574579443 | PASS_DEV_LIMITADO | Editor visible y estado fuente faltante sin cero falso |
| F07 | Horizonte móvil M0–M+5, gráfico M-6..M+5 y certezas | W08 proyección + W10H expansión | W08 CI47470859516; W10H CI47538287146 | PASS_DEV_LIMITADO | Paridad cero/rojo, M+4 y acceso desde cuenta real |
| O01 | Dar de alta objetivo con valor verificado | Objectives/Reality y Review Android | W02 CI44450545982; W10 CI47574579443 | PASS_DEV_LIMITADO | Alta y readback en único host cotidiano |
| O02 | Registrar/corregir progreso con historial | Objectives progreso y recibos | W02 CI44450545982 | PASS_DEV_LIMITADO | Edición/Undo visibles, no progreso supuesto |
| O03 | Pasos/dependencias y referencias opcionales | Objectives/ACL cruzadas | W02 CI44450545982 | PASS_DEV_LIMITADO | UI pasos y ausencia de Finance sin inferir saldo |
| A01 | Asunto nuevo, prioridad y fecha opcional | Matters/Reality Review | W03 CI44656219736; W10 CI47574579443 | PASS_DEV_LIMITADO | Alta y detalle Chat→Asuntos |
| A02 | Esperar/Resolver/Cerrar/Reabrir con rastro | Matters versionado/Undo | W03 CI44656219736 | PASS_DEV_LIMITADO | Ciclo completo luego de recreación y ACL |
| A03 | Reminder y Avisos locales; delivery OS distinto | Matters/Reminders/Auxiliary; OS no habilitado | W03 CI44656219736 | PARCIAL | No prometer notificación OS; decisión específica para delivery |
| S01 | Lista de necesidades editable por nombre/unidad | Household10 comercial | W04 CI45371653822 | PASS_DEV_LIMITADO | SmartCompra navegable sin IDs técnicos |
| S02 | Precios con comercio, ciudad, fecha y vigencia | Evidence/Household DEV, cálculo comercial | W04 CI45371653822; W07 CI47454060364 | PASS_DEV_LIMITADO | Plan y precio vencido no presentado como oferta actual |
| S03 | Compra + pago interno coherentes en una Review | Household+Finance, COMMITTED compartido | W06 CI47430932186; W07 CI47454060364 | PASS_DEV_LIMITADO | Checkout integrado sin pago externo, rollback y receipt |
| S04 | Recepción parcial, físico/reservado/disponible | Household SQL16 stock/recibos | W05 CI47261633155 | PASS_DEV_LIMITADO | Compra ≠ pago ≠ recepción; presentar cantidades auténticas |
| S05 | Cocina en SmartCompra; plan ≠ consumo real | Household SQL16 receta/menú/preparación | W05 CI47261633155; W10 CI47574579443 | PASS_DEV_LIMITADO | Preview inocuo, Review/receipt/Undo accesibles |
| R01 | Radar Chat/Inicio/Asuntos, hasta cuatro y cobertura | W09 read-model ACL sin nueva Reality | W09 CI47524285698; W11 CI47606666930 | PASS_DEV_LIMITADO | Integración con fuentes autorizadas en host cotidiano |
| R02 | Historial, explicación, feedback sin alterar Reality | W09 traza exacta; feedback/historial amplio sin certificado integral | W09 CI47524285698 | PARCIAL | Probar período, feedback y revoke independiente |
| C01 | Lenguaje humano→propuesta→Review→Apply/receipt seguro | Workspace, W10 Apply sintético, IA LIVE no probada | W10 CI47574579443; W11 CI47606666930 | PARCIAL | Intención ambigua sin ID; manual offline; UNKNOWN no reintento |
| C02 | Buscar federado, abrir resultado, Actividad/recibos | Workspace/Auxiliary/owners ACL DEV | S3 X06 CI43223365784; W10A CI47525430976 | PARCIAL | Prueba Buscar→ACL→receipt, revocación de snippet |

## Evidencia específica y alcance
- [W01 Finanzas](FARO_S4_W01_FINANCE_B7_GLOBAL_PASS_20261118.md): código 6b4bf55ad002e50287fcad5616fcc5c6d6b72f0f, CI 44391048218; F02–F06 Android DEV y JVM históricos.
- [W02 Objetivos](FARO_S4_W02_OBJECTIVES_B7_GLOBAL_PASS_20261119.md): código b32a6aa5b7eb7b953af3d0749b86ed0cdb043099, CI 44450545982; alta, avances, pasos y receipts DEV.
- [W03 Asuntos](FARO_S4_W03_G_GLOBAL_B7_PASS_LOCAL_DEV_20261119.md): código 0706f4ba89ce48921adfe885157b135f8dd4296c, CI 44656219736; OS delivery NO incluido.
- [W04 SmartCompra](FARO_S4_W04_F3G_GLOBAL_LOCAL_DEV_B7_PASS_20261124.md): código acacabd90418ba2af319b8fd2c32fb45bc1c7851, CI 45371653822; alcance comercial aislado.
- [W05 Stock/Cocina](FARO_S4_W05_A3D_GLOBAL_AND_W05_CLOSED_DEV_B7_20261204.md): código 07f274ceffee26f04c4cd76b4f1b2dbb34eb2de7, CI 47261633155, 24/24 resultados en sus scopes originales.
- [W06 atomicidad multiowner](FARO_S4_W06_GLOBAL_B7_FINAL_DEV_20261204.md): código d17dc438f59fc8592928eba9bc2b5e2afb868e7e, CI 47430932186, 20/20.
- [W07 compra/pago](FARO_S4_W07_GLOBAL_B7_FINAL_DEV_20261204.md): código cff7a5e924bec91e9001d4e4e962d07b4ee45448, CI 47454060364; sin pagos bancarios reales.
- [W08 proyección](FARO_S4_W08_GLOBAL_B7_FINAL_DEV_20261204.md): código b5dacf90ae7e8f7022c94ca0a5fcd056a0253b28, CI 47470859516, 16/16.
- [W09 Radar](FARO_S4_W09_GLOBAL_RADAR_B7_FINAL_DEV_20261205.md): código 7f2c5026a2288cf0c7376debfcc5829a76eed31c, CI 47524285698, 1/1.
- [W10 integración UX](FARO_S4_W10_GLOBAL_INTEGRATED_UX_B7_FINAL_DEV_20261205.md): código 906f1ac182e248f97a9c03bd6b2d57cd5f72d254, CI 47574579443, Android 1/1 con 4 receipts sintéticos auténticos, sin duplicar.
- [W11-A APK DEV](FARO_S4_W11_A_READY_FOR_G15_B7_AND_DELIVERY_20261206.md): código b94a8cf942f3d7a2f5108c122d82c7f65e841340, CI 47606666930, 4/4; Android API35 emulado.

## Código vivo inspeccionado al baseline
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt, blob 4e22f166e308d1d21c55dfedd1c6547862e92183: Chat, destinos, drawer y Buscar, pero no por sí solo host producto terminado.
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt, blob fe4c6f7ece0ff92593a233f2a290b60e19597d9e: propuestas/Review y estado incierto con identidad de conversación.
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt, blob 39bb754d3b83068f56feb1449f1f6c8844879c77: Radar contextual bajo permisos.
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt, blob 50fb76df7e3b9ae26adbfaf82e580065b7a66c25: panel nativo DEV de preparación antes de Chat. Esta diferencia con Chat landing es de variante instrumental, no defecto confirmado de un host productivo inexistente.
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5FinanceReadSurface.kt, blob f166cde78466c6935a25423877b484d72dfd277d, conserva una lectura limitada histórica; no invalida motor/visores W08 posteriores.

## B5 adversarial y prueba física
NO dar LISTO_REAL por XML de un UID DEV. La sesión G15 previa documentó APK66 Android15, SELFTEST Termux 17/17, Radar sin permiso 0/6, Finanzas lectura 2/6 y revocación 0/6 observada, pero Finance Apply/receipt INCONCLUSO. No reintentar Apply ni borrar datos. Ningún defecto funcional de W01–W10 se inventa por falta de UX final.

## B7 DOC_ONLY
22 IDs únicos, 17 PASS_DEV_LIMITADO y 5 PARCIAL; 0 LISTO_REAL, 0 defecto confirmado por esta auditoría. Sin tests nuevos, sin APK, sin programación, sin instalación, sin redefinir permisos, V2 productiva/Auto/Noche OFF. El commit documental y su guardia requieren cotejo por HEAD.
