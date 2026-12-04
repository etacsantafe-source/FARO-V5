# W06-2B2B · policy Finance SQL16 DEV

## B7
PASS 5/5 dirigidas, sin fallos/errores/skips. SHA 72a28962330429f51a6e4ddb28789ce6db85b7f8, CI 47338090844 SUCCESS, guardia 47338090863 SUCCESS. Original 15841899854; ZIP SHA256 df48ee0e306c043d5e8e25d51137cea53f82a6450eb230a21a7c427b252044ff; XML SHA256 89f22575e9b66f4d90697f0472495f49141a7464a26d29f7f337018b30ec395f.

Emisor/revocador interno: alta por ausencia exacta, revocación sólo de época activa y reemisión explícita sobre la época revocada exacta. No reemite expiradas ni acepta scope/moneda ajenos. Reapertura de SQLite comprueba contador monotónico. El bridge Finance W06 que ya usa la transacción rechaza la época revocada. Negar al administrador en el gate final revierte policy y contador. SQL9, FK desactivadas y transacción ajena se rechazan. Esto no aprovisiona producción, no toca dinero, stock, Outbox ni permisos de casa, no abre host ni ejecuta la matriz global.

## W06-2B2C · delta raíz física y montaje, READ_ONLY
No montar el emisor ni Apply sólo con un predicado público. El único lease existente de la raíz es FileDevRootLease, en maintenance, con FileLock real y registry. Reality no depende de maintenance (la flecha es inversa); no crear un segundo lock, duplicar el registry ni usar reflexión. Alternativa verificable: ubicar el lease físico en la dependencia JVM compartida sin cambiar su nombre binario o condiciones; proof opaco con referencia al préstamo activo, thread/gate originales, root/lock, pin de generación y archivo. Una sesión expirada, en otro proceso/hilo o con un archivo sustituido pierde la prueba. Se mantiene verificación de FullPointer, phase y cinco identidades de withPinnedHouseholdCustody y cierre/cuarentena antes de publicar nuevas rutas. El host futuro debe entregar una fachada de Review/Apply, no RealityStore ni SQLite, y separar la autoridad administrativa Finance de la revisión de negocio y del lease Household.

Prepare términos canónicos W06-1 desde facts de ambos dueños; Workflow no revalida el mismo certificado. Montaje y dos autorizaciones reales, crash interproceso, reconciliación sin nuevos grants, WAL/restore y Undo siguen pendientes. W07 BLOCKED.
