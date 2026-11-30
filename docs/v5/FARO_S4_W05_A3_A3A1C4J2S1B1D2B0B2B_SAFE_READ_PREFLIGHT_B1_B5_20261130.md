# FARO V5 — W05-A3 / S1B1D2B0B2B · preauditoría de lectura sin creación y frontera tipada (B1–B5)

Fecha: 2026-11-30. Rama: `work/s3-night-20261102`. Base auditada: `68ae4763c4b45e3dccf6529550b5064c95c8e940`.
Unidad documental: `S4_W05_A3A1C4J2S1B1D2B0B2B_SAFE_READ_PREFLIGHT_PREAUDIT`.
**Resultado B5: NO-GO para B6 funcional, READY, migración C4J1, CAS, SQL16 ACTIVE o producción.**
Este documento no contiene código ejecutable ni constituye certificación de pruebas nuevas.

## B1 — evidencia real, dependencias y amenaza

- D2B0B2A ya cerró B7 PASS **de caracterización**: código `8d637e7043b328495334f8e97352cada4d795620`, CI `46428962350` SUCCESS, XML JUnit original **3/3** (artefacto `15382582852`, SHA256 XML `1fbb2917b4bdf6a9968f8be1baa27e8e80713fac88ff0958cdb3387348b8b64d`), guardia final `46429446425` SUCCESS. Puntero y permiso marcaban writer RELEASED época 2481 y permiso BLOCKED.
- El caso `s1b1d2b0b2aMissingReplayFenceDirectoryCreatedByRead` demuestra que una consulta `isInstalled` crea `bootstrap/replay-fences` si faltaba. `s1b1d2b0b2aSymlinkBootstrapAncestorTraversedByRead` demuestra que la consulta sigue `bootstrap` simbólico hasta `alias-target/replay-fences`. Que el test pase **constata el defecto**, no prueba protección.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileGenerationReplayFence.kt`, blob `130d05b9203f5cce9273368f38ee124aa8d9e5a2`: su constructor instancia `DurableRecordDirectory(root/bootstrap/replay-fences)`; el método `isInstalled` usa esa instancia.
- `DurableRecordFiles.kt`, blob `608097f740bcbabf927db13bc18983e74df81c37`: `DurableRecordDirectory.init` llama siempre a `Files.createDirectories` y sólo verifica el symlink del directorio final. `readLatest` usa `DirectoryStream` y posteriormente `Files.readAllBytes` tras comprobar el Path; un intercambio de ruta entre chequeo y lectura permanece posible.
- `FileSql16WalIntentLedger.kt`, blob `8133a14a31cd7ab8e6291425ae688fdd8dd81862`: `requireBacking` alcanza `FileGenerationReplayFence(root).isInstalled`; existen otros constructores con efectos estructurales y `acquire` puede crear `finance9-dev-root.lock`. Blindar sólo replay-fences **no** convierte toda la ruta PRE en READ_ONLY estructural.
- `FileSql16DevRootLeaseOwner.kt`, blob `060a5c55af8b9921c4ab98bb2ce3bdf3234ee2d4`: owner DEV dormido sin exportación de `FileLock` ni permisos CAS, pero aún usa `CREATE` para lock y no está integrado con C4J1.
- **Distinción exigida:** READ_ONLY lógico ≠ sin nuevas entradas filesystem ≠ autenticación de autoridad/lock. `fileKey`/nlink y relectura por Path son evidencias de identidad observada, no prueba de ausencia de carrera TOCTOU.

## B2 — comparación V4.4 y reutilización

V4.4 sirve como referencia de UX; no contiene el owner SQL16 ni seguridad de rutas aplicable. Reutilizar el envelope/codec del replay fence y los registros existentes sin cambiar la semántica de publicación `install` ni duplicar el ledger. Mantener el constructor de escritura actual por compatibilidad **hasta** que exista un lector diferente probado: una modificación masiva de `DurableRecordDirectory` arriesga rutas no auditadas. Conservar el status `VALIDATED` y puntero FULL (sequence+generationId). No reejecutar D2A XML5, D1 XML4, B1C XML5, B0A XML3, B0B1 XML3, B2A XML3 ni otras unidades B7 certificadas.

## B3 — alternativas, decisión acotada

1. **Preflight y luego constructor actual con `createDirectories`**: DESCARTAR como garantía; una sustitución de ancestro tras preflight todavía permite creación fuera del root.
2. **Flag `readOnly=true` que acabe usando constructor mutante**: DESCARTAR; el nombre de un flag no detiene efectos secundarios.
3. **Lector exclusivo de árbol existente, sin `CREATE` ni `createDirectories` en ninguna rama observacional**: CANDIDATO. Separar lectura del write port, verificar `root/bootstrap/replay-fences` y cada ancestro con `NOFOLLOW_LINKS`, identidad de directorio y rechazo de enlaces; fallar si cualquier ruta falta. Abrir fichero y directorio sin seguir symlinks, validar nombre/longitud/codec/sequence y no exportar capacidades de escritura. Es una condición necesaria, aún no suficiente contra reemplazos concurrentes por Path.
4. **`SecureDirectoryStream` anclado a descriptor donde el provider lo soporte**: INVESTIGAR en test Linux separado; Android no está certificado. Si no está disponible, rechazar garantías fuertes de anti-TOCTOU; no degradar silenciosamente a una promesa falsa.
5. **Snapshots PRE/POST de entradas + fileKey + nlink**: sólo DETECCIÓN y evidencia JVM; no prueba seguridad por sí sola ni elimina cambios de atime/metadata.
6. **Owner único Maintenance con PRE/POST tipados y alcance que caduca**: arquitectura objetivo **posterior**. Debe impedir caller callback arbitrario y nunca exponer raw `FileChannel`, `FileLock` o booleanos simulados; requiere migración separada de C4J1, no se implementa dentro del subpaso de lector.

## B4 — orden de implementación y pruebas de aceptación

**D2B0B2B (este checkpoint):** sólo B1–B5 documental, sin `src/main`, sin CI funcional y sin permiso READY nuevo. Siguiente delta acotado propuesto para preauditar por separado, sin asumir autorización:
- Crear un lector DEV **no mutante** para replay-fences y prueba real de cero `mkdir`: consulta con `bootstrap/replay-fences` ausente debe fallar antes de cualquier creación. No usar el constructor actual como camino READ_ONLY.
- Rechazar en fail-closed `bootstrap` simbólico, `replay-fences` simbólico, alias de root, fichero simbólico/duro irregular y `fileKey` del ancestro alterado entre observaciones. Asegurar que los árboles de fixtures están en `@TempDir`.
- Con árbol preexistente y registro válido, verificar lectura del replay fence original sin cambiar conjuntos de entradas, tamaños ni identidades; verificar negativa para kind/target equivocados o registros corruptos.
- Examinar ruta real del ledger para todos los constructores PRE; si queda un `CREATE`/mkdir, el **PRE global es NO-GO** aunque el lector puntual pase.
- Revisión de capacidades: un resultado de lectura sólo porta prueba tipada de observación con operación, puntero FULL, target, origen/ticket/INTENT y versión del owner, caduca al salir; no puede invocar CAS, publicación, journal, rollback ni autorizar host. Diseño separado del futuro puente C4J1.

**Orden futuro, condicionado a B5 propio + guardia + permiso independiente:** (a) lector seguro acotado y tests adversariales JVM, (b) integración de PRE/POST sin raw lease en owner Maintenance, (c) C4J1 sobre único owner, (d) no-replace CAS, crash recovery, cinco callsites ID-only y certificación Android/G15. Ninguno hereda READY del anterior.

## B5 — auditoría adversarial, disposición

**NO-GO FUNCIONAL** por los siguientes bloqueos independientes: constructor `createDirectories` probado; symlink ancestral probado; Path-to-descriptor/TOCTOU no cerrado; más constructores mutantes del ledger; owner Maintenance dormido distinto del C4J1 legacy; PRE callback y raw lease prestados; FileLock advisory frente a writers no cooperantes; puntero CAS no-replace, ABA/crash y cinco writers ID-only sin certificar. Un futuro test verde de no-mkdir del componente puntual no autoriza SQL16 ACTIVE ni productiva.

**Pruebas del turno:** no se ejecutaron nuevos tests B6/B7; toda la evidencia citada corresponde a B7 histórico verificado y código en HEAD. **Permiso:** BLOCKED, no emitir READY funcional por este documento. V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche y G15 siguen OFF. No tocar `main` ni V4.4.

## Cola siguiente

Preparar unidad independiente, de alcance mínimo, para el lector DEV no mutante y pruebas de árbol ausente/presente y aliases. Sólo B5 aprobado específicamente para ese delta podría habilitar una nueva transición de permiso, después de guardia documental. Si no puede garantizarse fail-closed por descriptores en el entorno objetivo, registrar NO-GO explícito en vez de habilitar la API de PRE.
