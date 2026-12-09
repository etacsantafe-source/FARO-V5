# P0-02B: diagnóstico diferencial del foreground

## B1
Base 13a91c8f68f65f04bdb7ccc6d7e16ced9d726ffb, guardia 48341393059 SUCCESS. Se reutiliza el B7 RED_FIX vigente, original 16301704297. El recorrido espera 15 s y falla antes del toque. XML no identifica subcondición: ComposeTimeoutException no activa el catch Exception del arnés. La prueba negativa sí pasó.

## B2
W09 conserva top-resumed para exclusividad y no presta sus grants. ProductFirst impone adicionalmente foco Android y su publicación por callback. No trasladar permisos ni reinterpretar RESUMED como top-resumed.

## B3
[Android multi-window](https://developer.android.com/develop/ui/views/layout/support-multi-window-mode#lifecycle): API29+ admite múltiples Activities RESUMED y un estado visible sin foco. No sustituir callback real por el lifecycle de la instrumentación. Comparar estado del proceso con foco/top del sistema sobre el runner AVD exclusivamente.

## B4
Dos rutas ya aprobadas P0-02B: S4P002BObjectiveRadarAndroidTest.kt y su workflow exacto. Instrumentar test con diagnóstico de booleans emitido explícitamente antes del timeout y evento de foco real con snapshot del sistema mientras sigue viva la Activity. Recoger sólo campos de foco y paquete de un runner efímero. Si el foco se cumple, permitir continuar recorrido original automáticamente. No modificar código de producto, kernel ni la política de autorización. Sin acceso a datos reales ni dispositivo físico.

## B5
Mantener la denegación y la consulta por toque sólo después de todas las condiciones originales. Si falta una bandera, resultado FAIL con diagnóstico, no skip y sin lectura. Verificar guardia, CI de SHA exacto, XML y diagnóstico originales; no declarar B7 sólo por aislar el fallo.

## B7
RED_FIX anterior sigue vigente y no certifica nada: b8554335c4d82ffb2d88a7e989435674f2baaaee en CI 48338868347, uno de dos; ver checkpoint de recuperación original.
