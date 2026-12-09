# FARO V5 · P0-02A · RED_FIX del arnés Android

## B7 · RED_FIX, sin PASS ni cambios de capacidad
- B6 `4366f625163a63df732cec8440112a74ac73dfd1`, CI dirigida 48288845968. Antes de certificar, se extrajo literalmente el bloque Python `PY2` del workflow publicado y se ejecutó `compile(..., "workflow-verification", "exec")`. Falló: `SyntaxError: closing parenthesis ')' does not match opening parenthesis '['`, línea 4, resto del verificador JVM copiado de B2. La comprobación final nunca podría verificar los XML, independientemente del resultado del emulador. La primera ejecución no se contabiliza como certificada.
- Revisión diferencial del caso UI mostró una carrera del arnés: «Abrir menú» aparece antes de que Workflow lea Workspace y habilite la CTA. Si se toma el snapshot de la semántica en ese instante, un Workspace virgen queda esperando un chat que no se creó. Esperar uno de los dos estados observables (CTA habilitada o chat existente con cobertura) antes del gesto; no tocar el flujo ni agregar esperas fijas.
- RED_FIX sólo en las dos rutas previamente aprobadas de workflow y test instrumental: eliminar la línea arrastrada, compilar el validador extraído, robustecer la espera, revalidar exact paths y ejecutar las dos pruebas contra el SHA corregido. Aplicación Kotlin, gráficos, fuentes, autoridades, datos y rutas W11/G15 quedan idénticos. No repetir B2 ni declarar PASS hasta obtener evidencia original verificable.

## Continuidad
Mismo paquete P0-02A. P0-02B permanece READ_ONLY, sin permiso de datos ni fuentes.
