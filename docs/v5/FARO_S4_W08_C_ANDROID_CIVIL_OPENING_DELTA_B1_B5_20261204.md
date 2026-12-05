# W08-C/E · Montaje Finance DEV y aceptación global · B1–B5 diferencial
Base fd525f01bc6e31f753b916ed23ad120a945cd0e2: A motor, B owner Finance9 READ_ONLY, H3 diferencial 10 originales. E integrará evidencia y no repite conducta histórica no afectada.

## B1
P08 §10, P06 UX13–21/29–30, P07 M01–14/P7T09–14, P05 PF07–11. Registro Finance9 real W01 B7, método mountW01FinanceActions ya comprueba app/loan/foreground/generación y existen lifecycle y señal privada W01. B obtiene hechos verificados, sólo su alcance (compromiso sin cuenta no se atribuye, sin fusión de roots W07/W01). El delta de W01 encontrado antes de B6: el formulario graba fecha efectiva civil a medianoche; la apertura fue confirmada horas después. El motor A invalidaría un movimiento legítimo de ese mismo día, incluso con registro posterior a la apertura. A/B cubren eje, gaps, M0, ventanas largas, identidad de pagos, moneda y revocación en SQL; no confundir esto con UX Android.
## B2
Recuperar gráfico y detalle móvil de V4.4 como experiencia, no tocar V4.4. Agregar una sección en el mismo Finance DEV, no raíz nueva. Reusar formateo minor y el owner único; no llamar al overview que puede conciliar Workspace para proyectar. Al volver de Chat la consulta debe ser explícita nuevamente, sin conservar cifras de la sesión anterior.
## B3
Adaptar Android Canvas/View y tabla textual equivalente, sin librería ni permiso nuevo. https://developer.android.com/guide/topics/ui/accessibility/views/apps-views : controles con 48dp etiquetados y texto accesible. Fuente AndroidX ActivityScenario/runner ya usado por W01. Rechazar gráfico sólo por color, inferir saldo de hueco, reusar DTO de préstamo revocado, simulación o API online. APK debug isolated; confirmar con tooling/manifest y emulador API35.
## B4
Incluir sólo movimientos effectiveAt a la medianoche local del día de apertura si recordedAt >= apertura confirmada. Fecha anterior o registro anterior siguen desconocidos; no truncar la apertura ni cambiar el ledger. Al abrir Proyección mensual leer opciones cuenta/moneda bajo préstamo actual, ejecutar el port B fuera de UI y revalidar préstamo/token y foreground antes de pintar; limpiar sincronizadamente en onPause/signal y desechar callback anterior. Canvas con cero neutro, tramo negativo rojo, futuro punteado; no trazar huecos. 12 filas accesibles etiquetadas por período, actual al corte vs cierre M0 estimado, 6 meses deslizando sin escritura, detalle expandible por período, etiquetas de certeza y de mes sin día confirmado. A/B conservan USD/ARS y horizonte fuera de vista. No ampliar lectura ni abrir segundo store.
Rutas exactas:
- v5/owner/finance/src/main/kotlin/ar/com/faro/v5/owner/finance/api/W08BalanceProjection.kt
- v5/owner/finance/src/test/kotlin/ar/com/faro/v5/owner/finance/api/W08BalanceProjectionTest.kt
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/S4W01F2FinanceSessionActions.kt
- v5/app/src/w01FinanceDev/kotlin/ar/com/faro/v5/app/FaroV5W01FinanceDevActivities.kt
- v5/app/src/w01FinanceDev/kotlin/ar/com/faro/v5/app/FaroV5W08FinancePanel.kt
- v5/app/src/w01AndroidTest/kotlin/ar/com/faro/v5/app/S4W01FinanceIntegratedAndroidTest.kt
- .github/workflows/faro-v5-w08-finance-android.yml
## B5
GO Android DEV: recorrido API35 con fuente 200% y ventana estrecha, cuenta confirmada real de fixture, 12 filas, hueco histórico, ARS/USD separados, cierre y rango desplazable, mínimo táctil, y limpiar al salir/reabrir. Verificar manifiesto offline. Reejecutar A y B por el impacto civil: 10 JVM puras, 5 SQLite, más la aceptación Android de un gasto del día de apertura que deja saldo negativo. H3 no depende del código calculador, reusar originales; no se repite W06 histórico. Si pasa B7 y guardia final, cerrar sólo W08 DEV certificado. No hardware Moto G15 ni afirmar TalkBack hablado; no producción, dinero, Auto/Noche, egress, main/V4.4. Tránsito de hechos W07 de otra generación, cotizaciones no realizadas, compromisos sin atribución y ausencia de consentimiento de Matters nunca completan un saldo. 
