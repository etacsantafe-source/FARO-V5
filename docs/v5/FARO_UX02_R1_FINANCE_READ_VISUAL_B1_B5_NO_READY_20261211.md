# FARO V5 · UX02-R1 · Finanzas de lectura, diseño visual integrado · B1–B5
Fecha: 2026-12-11 (Argentina). Rama: `work/s3-night-20261102`.
Unidad **candidata**: `S4_PRODUCT_FIRST_UX02_R1_FINANCE_READ_VISUAL_DEV`.
**Estado: PREAUDIT_DOCUMENTED · NO_READY · NO_B6 · NO_B7 · NO_NEW_TESTS.**
Base de análisis: `a101e99fd4e732b892a03c5d22ea22ebaa174cf3`; el permiso funcional continúa **BLOCKED** y sin rutas. Esta ficha no autoriza implementación por sí sola.

## B1 · Evidencias de FARO V5 y problema de producto

- El recorrido ProductFirst ya tiene Chat-first, drawer y UX01-R1, UX01-R2 certificados en DEV. UX01-R2 B7 PASS 8/8 API35: código `18a04ff1f0af49aaa3e684f73eb37c83274d5ce4`, CI [48787793798](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48787793798) y guardia final [48790198679](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48790198679) SUCCESS; permiso consumido, writer RELEASED época 4045. No repetir estos ocho tests visuales por inercia.
- El contrato de UX aprobado `docs/v5/FARO_S4_P06_FINAL_UX_SPEC_20261113.md` @blob `c347360157a14bea7e6a3c5571ef1903be3ecb3c` exige Finanzas con **gráfico anual 12 meses (M−6..M+5), resumen de cuentas y detalle de M0/M+1..M+5**, cero visible, negativo rojo solo bajo cero, claro/oscuro, 200%, ARS/USD separados y sin ceros inventados. U03/U04/U06 aprobadas; U08–U11 no se presumen autorizadas.
- `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt` @blob `9235cf5d3e2d96cf8e7afc6ea442b21cfb8ca64a`, 390 líneas: `ScrollView`, `LinearLayout`, `TextView` y `Button` nativos, encabezado «Finanzas de solo lectura», aclaración DEV, botones de cuentas, ventana y estado, luego datos mensuales/obligaciones y **gráfico dibujado hacia el final** de `render()`. El `FinanceChart.onDraw` usa `canvas.drawColor(Color.WHITE)` y `Color.DKGRAY`, independiente de la paleta oscura de ProductFirst: contraste visual con el Chat aprobado inferido del código, **no de una captura física de Finanzas**.
- `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFirstDevActivity.kt` @blob `a8fb2febd2b04920dd80105d73bf63bd6b271859` instala `syntheticFinanceViewFactory` sólo cuando la copia DEV se ofrece, con `visibleDestination`, gesto en primer plano y `hostLive` de sesión. No tocar ese host.
- `FaroV5ProductFinanceReadView` aloja también controles separados de Review sintético (budget/account/expense/income/transfer) y contiene cancelación de intentos al salir; **la capa visual no puede esconder, reordenar ni remontear esos controles**, ni cambiar las funciones `consult/revoke/live/verifiedObligation`.
- Evidencia de funcionamiento existente: P0-03A [CI 48379654103](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48379654103), 2/2 Android API35 para doce meses, cambio ARS/USD, testigo dañado, cero escrituras a Reality; P0-03B [CI 48389315465](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48389315465), ventanas M0/M+7/M+12/M+36; W08 [CI 47470859516](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47470859516), 16/16 sobre datos/serie. No se vuelven a contar como pruebas nuevas de UX.
- Estado real de aceptación: ProductFirst DEV aislado; G15/TalkBack hablado, producción e integración completa del producto **NOT_RUN** para esta unidad.

## B2 · Delta contra V5 vigente, no portar V4.4

**Objetivo humano único**: al consultar una cuenta demo, ver una sección Financiera coherente con el nuevo Chat, de mayor jerarquía visual, sin cambiar ninguno de los datos o permisos.

La futura entrega UX02-R1 cubre la **presentación de lectura**, no el rediseño de los cinco formularios de operaciones: encabezado breve; cuentas como selector legible; primero gráfico compacto con cero visible y leyenda real/estimado; luego resumen/corte de la cuenta; después meses M0 detallado y M+1..M+5 resumidos; los accesos extendidos M+7/M+12/M+36 y las obligaciones quedan **presentes** con su gesto vigente. Mantener una tabla textual equivalente al gráfico y su estado parcial/sin dato. El título de gráfico no debe aparecer con importes ficticios antes de consulta.

No modificar `W08BalanceProjection`, cálculos, control de cuenta/moneda, fuentes, motores, SQLite, cashflow, semántica de Review/Apply/UNKNOWN, Workspace, Radar, navegación, lifecycle, egress, ni actividad ProductFirst. Cualquier propuesta de datos automáticos al entrar a Finanzas supondría permiso nuevo: **fuera de este paquete**.

## B3 · Opciones y elección proporcional

- **Elegida como candidata:** componer una jerarquía de lectura más moderna **dentro de la View existente**, sin agregar librerías ni nuevos puertos. Reusar resultados/tags y estilo accesible 48dp; aplicar colores claros/oscuros a fondo/etiquetas/líneas y conservar el cero matemático exacto y cortes cromáticos de `W.chart`. La reorganización debe respetar los contenedores persistentes y no mover los controles Review/Apply.
- **Descartada en esta unidad:** reescribir Finanzas en Compose (tocaría SurfaceHost y factories), mover cuentas/owners al Chat, sustituir Graph por datos falsos, cambiar W08 o convertir FINANZAS en un root nuevo. Necesitaría otro paquete/permiso y nueva prueba de authority.
- Si no es posible jerarquizar gráfico, resumen y meses sin afectar la vista de Review o cambiar la consulta revocable, **STOP** y publicar hallazgo; priorizar conservar seguridad antes que forzar la estética.

## B4 · Candidato exacto, sin READY ni autorización humana nueva

Unidad propuesta `S4_PRODUCT_FIRST_UX02_R1_FINANCE_READ_VISUAL_DEV`. Riesgo **R2** por tocar presentación nativa que coexiste con lecturas de cuenta y controles de Review sensibles, aunque el delta intencional sea visual. Paquete máximo **tres rutas literales**, ninguna autorizada todavía para B6:

1. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt` — presentación de LECTURA, orden/cabeceras/estilos/claro-oscuro/gráfico; **NO** cuerpo de operaciones, lectura, revocación ni autoridad.
2. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX02FinanceReadVisualAndroidTest.kt` — casos nuevos dirigidos al delta real en la APK ProductFirst DEV.
3. `.github/workflows/faro-v5-ux02-finance-read-visual-android.yml` — Android API35 offline, fuente 200%, XML originales, PNG de Finanzas claro/oscuro, APK/sha y preflight del permiso exacto.

Entradas: sólo snapshot W08 **después de gesto autorizado** en copia DEV, opt-in ProductFirst y `hostLive/visibleDestination` originales; salidas: orden, superficie, color, semántica, capturas y equivalencia texto/gráfico. Owners Finance, Workspace y Apply no cambian. Compatibilidad: conservar tags `p003a-finance/status/current/chart/month`, `p003b-window/detail` y nombres de acciones de prueba existentes si no hay consentimiento adicional. Mantener los controles nativos de presupuesto/cuenta/gasto/ingreso/transferencia en el sitio existente, visibles cuando correspondan.

**Estado de permisos:** `docs/v5/FARO_PROTOCOL_WORK_PERMIT.json` permanece `BLOCKED` con `paths: []`. Esta ficha no otorga permiso de modificación. Próxima secuencia exigible: autorización humana expresa para la unidad y estas tres rutas → guardia documental SUCCESS → READY documental separado → preflight → writer CAS → B6, CI exacta → B7, checkpoint RELEASED. Si se necesita cuarta ruta: STOP.

## B5 · Matriz dirigida y adversarial, casos todavía NOT_RUN

- **F01**: Chat→Finanzas, antes de consulta no hay valores/ceros ficticios; selector visible, se preserva la regla de gesto.
- **F02**: consulta ARS/ USD DEV real y autorizada: gráfico de 12 meses, 0 visible, rojo exactamente bajo cero, trazo de futuro diferenciado, sin sumar divisas o interpolar huecos.
- **F03**: orden visual del recorrido aprobado gráfico→cuenta/corte→M0 detallado→M+1..M+5; texto equivalente y etiquetas de certeza. M+7/M+12/M+36 y obligaciones conservan acceso ya probado.
- **F04**: tema oscuro/tema claro de ProductFirst; sin rectángulo blanco en gráfico oscuro, contraste real del cero y valores, cuatro PNG originales para Finanzas antes/después de consulta.
- **F05**: 360dp, fuente 200%, IME y scroll; acciones con mínimo 48dp, textos sin recorte, navegación funcional.
- **F06**: los cinco controles de Review montados mantienen presencia/estado, no se ocultan errores, incertidumbre ni acción humana; **sin Apply automático ni movimientos reales**.
- **F07**: cambio rápido ARS/USD, foco revocado, rotación o retorno desde Chat limpian datos; primera consulta vieja no reaparece. Reusar P003A con nuevo caso diferencial de presentación.
- **F08**: host no ProductFirst, paquete DEV sin INTERNET, un solo launcher y cero escrituras de Reality; no alterar ni inferir fuente/no disponible.

Criterios: Android API35, emulador aislado y offline, SHA exacto, original JUnit XML por caso, capturas reales, hashes, permisos sin INTERNET y regresión afectada `S4P003AFinanceReadAndroidTest`, más tests Review de rutas impactadas cuando sean técnicamente necesarios. Nunca usar screenshot simulada como evidencia. La validación visual física, TalkBack hablado, operaciones reales y aceptación global no pueden declararse PASS con este paquete.

**STOP inmediato** si aparece otra ruta, se modifica cualquier owner o permiso, se ocultan Review/UNKNOWN, se necesita IA/egress, la pantalla pierde gesto/ACL o la prueba no puede verificar el delta dentro del permiso.

## Continuidad

B1–B5 documentales preparados para revisión bajo SHA `a101e99fd4e732b892a03c5d22ea22ebaa174cf3`. **No se publican READY ni cambios v5/**; no se implementan pruebas nuevas aún. Permiso funcional BLOCKED y W11/G15 intactos. La verificación de guardia del nuevo checkpoint documental y writer CAS RELEASED se registra por fuera de este documento tras publicar.
