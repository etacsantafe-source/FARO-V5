# FARO S4 W09-E1A · Consulta de proyección en el host Finance DEV
Unidad S4_W09_E1A_FINANCE_RADAR_OWNER_DEV. Base 1639bed78f297c840dc240e0d2ae5e98c1c2ed75, guardia 47486845760 SUCCESS. Alcance humano aprobado: lectura DEV, sin permisos de escritura ni traslado entre apps.

## B1 — Evidencia y límite
W09-A–D permanecen certificados en sus alcances. W01-F2 API35 47477115946 y W08 47470859516 prueban ledger, proyección y selección de moneda; no prueban un montaje Radar integrado. En el HEAD, sólo la Activity Finance W01 no exportada recibe el ticket de proceso consumido una vez. Ya existe un préstamo Finance9 efectivo y un port SQL W08 de dos métodos de lectura; el panel histórico obtiene esos métodos desde el objeto de acciones que también puede confirmar Apply. La consulta Radar no recibe ese objeto y no puede usar overview() (reconcilia recibos).

## B2 — Reusar sin importar autoridad
P08 §11 y P02 L09/L10: evidencia e incertidumbre explícitas, contexto exacto, sin raíz nueva ni gestor persistente V4.4. Reusar W08BalanceProjection y el coordinador W09-A; no duplicar aritmética ni abrir cinco almacenes por segunda vez. La lectura se monta exclusivamente bajo préstamo W01 vigente, Finance9 de ese grafo, UID de la app y generación completa; no habilita el launcher, otra app ni lectura genérica. Ledger al corte W01 y cierre condicionado W08 tienen reglas/fuentes separadas y la misma selección que el usuario solicita. No es W09 global ni cubre el presupuesto W01 o W04.

## B3 — Alternativas primarias
Android Activity Lifecycle (https://developer.android.com/guide/components/activities/activity-lifecycle) y Android Application Sandbox (https://source.android.com/docs/security/app-sandbox): mantener la vista y los datos en el host existente, limpiar al perder foreground; no usar Intent extras, almacenamiento compartido, un puente IPC, ni un ViewModel persistente. Adaptar la observación canónica en el mismo UID. Tampoco llamar a mountW01FinanceActions desde Radar o escribir receipts como parte de una lectura. La consulta es contextual, inline, no una pantalla raíz; la entrega al shell queda fuera de este paquete.

## B4 — Rutas y prueba dirigida
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt
- v5/app/src/w01FinanceDev/kotlin/ar/com/faro/v5/app/FaroV5W01FinanceDevActivities.kt
- v5/app/src/w01FinanceDev/kotlin/ar/com/faro/v5/app/FaroV5W09FinanceRadarPanel.kt
- v5/app/src/w01AndroidTest/kotlin/ar/com/faro/v5/app/S4W01FinanceIntegratedAndroidTest.kt
- .github/workflows/faro-v5-w09-e1a-finance-radar-android.yml

Sólo tras gesto nativo y selección intencional exacta cuenta/moneda. Separar alerta real negativa al corte de estimación de cierre negativa; ausencia o cobertura incompleta nunca es señal de normalidad. El panel señala la fuente/revisión/corte; no inserta mensajes en Chat ni escribe datos. Validar admisión antes, después y al mostrar, descartar resultados de otra selección/solicitud, limpiar vista en pausa/invalidation, y acotar duración monotónica y zona civil. API35 fuente 200%: fixture con cuentas ARS y USD, corte real y estimación etiquetados, cambio de selección no reutiliza ARS, y salir revoca/limpia sin reactivar automáticamente. XML original y badging exactos. La prueba de UI puede agregar asserts al escenario W08 existente, no emitir nueva certificación de W08 ni repetir matriz.

## B5 — Auditoría y decisión acotada
GO DEV para esta consulta local separada únicamente después de guardia, READY y preflight de las cinco rutas exactas. B7 exige prueba real dirigida, no inferencia desde W08. No introducir alcance al launcher o a otros UIDs; no usar false defaults; una recreación no conserva una selección ni un resultado. W04 sigue selección necesidad/producto y doble autoridad, W09 global sigue abierto y W10/W11 dependen de él. Producción, stock, pagos, egress, Auto/Noche, H4, Moto G15 y ramas no autorizadas quedan OFF.
