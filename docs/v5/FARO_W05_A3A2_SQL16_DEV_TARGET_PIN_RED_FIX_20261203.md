# W05 A3A2 · Target pin RED_FIX, mismo paquete
## B7 — RED_FIX sin certificar
Base B6 `ecf0ceb0fa355939150a4064c83962335cd8a7b9`, guardia 47178264370 SUCCESS. En revisión directa del código se confirmó una llamada no compilable: el antiguo trailing lambda de `requireExactInterruptedLink` quedó después de parámetros nuevos que no son funciones, por lo que falta el argumento `checkpoint`. CI 47178264721 corresponde a este SHA; no se presume resultado ni PASS.
Corrección acotada: nombrar `checkpoint` en esa llamada y ajustar el disparo de la CI dirigida para la corrección exacta de dos rutas ya incluidas, comprobando cada ruta contra el READY exact5 anterior. Repetir las mismas nueve pruebas, no cambiar lógica ni ampliar autoridad. El resto del B1–B5 y las prohibiciones se mantienen.
