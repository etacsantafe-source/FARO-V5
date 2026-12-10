# P0-04D2 · RED_FIX de exportación de fixtures DEV

## B7
**RED_FIX, no PASS** para `ec2ae8d0f95763693c840f71cbdad4cf025ff1d1`. [CI 48543270377, primer intento](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48543270377/job/149140637337) falló antes de ejecutar pruebas JVM o Android. El log original compila mantenimiento y exporta la copia de gasto; `:maintenance:exportProductAccountEnrollment` se detiene porque no recibió `FARO_PRODUCT_ACCOUNT_DEV_ASSETS`. El job solicita cuatro exportadores, pero el script exporta variables sólo para tres. No hay artefactos/XML de este intento, coherente con la etapa de fallo.

Corrección acotada: reponer exclusivamente la variable de entorno requerida por el exportador de la copia de cuenta que se incluye como control de aislamiento. Es una ruta de salida de build en el runner, no una raíz instalada ni un permiso; no cambia código Kotlin, datos, esquema, scope ni custodia. Reejecutar la CI dirigida y certificar sólo con los XML originales, SHA exacto y guardia SUCCESS. Si la validación falla, preservar los resultados originales. El READY de corrección se limita a la ruta del workflow ya autorizada.
