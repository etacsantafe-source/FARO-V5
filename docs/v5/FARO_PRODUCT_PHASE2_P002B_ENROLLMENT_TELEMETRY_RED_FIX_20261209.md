# P0-02B: diagnóstico de aprovisionamiento real

## B7
RED_FIX, no PASS. SHA `6900682a510700c684196ab4b48dcd7a56b771f9`, guardia 48345558108 SUCCESS. CI API35 48345558897 job 148451550397, 1/2. ZIP original 16307555311 SHA-256 `f243e2a33061e4add8c66d44534a17199d4367c498c7b7ca07ca0bf75d87cbec`, XML `1be41fc42bf5f1e7db39d874ce24af803da3d28a901c7bbd6dbfaa1f21e2bcbf`. Esta vez foco real con top-resumed confirmado por Activity, WindowManager e InputDispatcher, tras entrada táctil a Inicio. El gesto llega y sigue vivo, pero falla ANTES de la consulta en la etapa de aprovisionamiento: IllegalStateException. No se atribuye el fallo aún al sello, lock, bundle, pin o SQLite. La denegación de otros contextos sigue pasando.

Siguiente diferencial: diagnóstico de fase/stack de código propio sin mensajes de excepción, claves, rutas ni datos. Conservar exactamente las comprobaciones. El test para de inmediato si Radar muestra rechazo/unavailable y guarda sólo booleanos de raíz/recibo; capturar metadatos de archivo (número/bytes) en CI. Tres rutas exactas ya autorizadas, sin cambios de APK fuera de ProductFirst DEV ni nuevos permisos. No aflojar la cadena de autenticación.
