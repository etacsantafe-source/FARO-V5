# Producto Primero · P0-04D2 · gasto ficticio con recibo

## B7
**PASS acotado DEV:** un gasto fijo ARS 12,34, asociado al Chat seleccionado, con Review y Apply, COMMITTED y recibo auténtico. Entorno ProductFirst DEV aislado, sin operaciones reales.
Fuente exacta 7326aef4b68bcdc92bc2fed349e4e0ca27c1a8b6 · [CI 48546063743](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48546063743) SUCCESS · [guardia 48546063908](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48546063908) SUCCESS. B6 inicial ec2ae8d0f95763693c840f71cbdad4cf025ff1d1 y corrección de entorno 9be18a7de6c7731d391b324f3d90eb8fa1938651; sus evidencias RED_FIX se conservan. El permiso de código se consume en este checkpoint.

ZIP [original 16408125223](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48546063743/artifacts/16408125223) SHA-256 494e96229ad274ea8950dd8194240031ceb6ead99bcb733fbbbfac82a75c46de; fuente y digest verificados independientemente. APK ProductFirst DEV SHA-256 e66ee5d7a83f38d703e51a9cdd2a0cc150a6451442c150bf431d75712de34ca4, sin permiso INTERNET. Se verificó la identidad de instalación y el mismo Chat y recibo en PIDs 3565 → 3887.
- JVM: cuatro escenarios nuevos y tres regresiones de cuenta y presupuesto; 7/7, cero fallos, errores u omisiones. XML SHA-256 865fda9f7db7cdfb0bcb446bf7000176609400a3146d200e5e1c7fab56cf0916.
- Android API35: dos instrumentaciones originales, 2/2. XML fase 1 12669e190786a06a10ecbcae0de0a323cf720720a4dec4150fb3bf342a9b2498 y fase 2 361de198b0acd7a08b3085636baeaf70e1a5affb12fdc04ef113652ffece70a4. La primera registra un único asiento y recibo; la segunda recupera el mismo sin volver a aplicar, tras detener el proceso. Activación desde Finanzas vinculada al Chat activo, no un inicio de gasto por texto libre.
- Se comprobó SQLite real: una fila EXPENSE, moneda ARS con importe 1234 minor, revisión +1, un COMMITTED/recibo, sin transferencias, presupuesto, Outbox ni modificación de roots ajenos. Los casos JVM prueban descarte, contexto/principal obsoleto, archivo reemplazado, revocación antes del COMMIT, pérdida del ACK y recuperación sólo con la prueba original.

No se probó ni tocó Moto G15, W11, main, V4.4, producción ni dinero real. No se certifican ingreso, transferencia, G5 global ni P0 global. Próxima revisión: ingreso y transferencia READ_ONLY, con permisos exactos propios antes de código.
