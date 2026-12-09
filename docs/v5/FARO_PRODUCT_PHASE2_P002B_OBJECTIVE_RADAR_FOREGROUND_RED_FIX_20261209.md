# P0-02B · RED_FIX del foreground en emulador

## B7

**RED_FIX / NOT PASS**. SHA `05e28687fa4d0d8824699452293d87c25b2dd3e4`, guardia 48335440370 SUCCESS. Android API35 48335440722 job 148415088265 1/2. Original 16302232450: ZIP `37ab198931a82f4e9713e33d0e98d9a5c2a1cb6db3b0651a262ea6b9efc7afb7`, XML `01e57930e18f15e35066a5b1daa2a6cbe90caa6970992d4580b19e36ced0ad0a`. La prueba negativa pasó; la consulta positiva llegó a Inicio pero no se admitió. El log original registra “Objective gesture denied: not foreground” para ambos gestos, sin apertura SQL16. No se justifica relajar el fence ni declarar PASS.

Corrección en las dos rutas exactas ya autorizadas de test/workflow: despertar y descartar keyguard sólo en el emulador descartable; esperar foco real de Android antes del toque positivo. Si no converge, capturar estado de foco y keyguard, sin simular concesiones. Conservar denegación por callback y recuperación únicamente con transición real del Activity. No se modifica producto ni se repiten suites históricas. B7 pendiente.
