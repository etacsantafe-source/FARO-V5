# FARO V5 · P1 Hardening H3 · publicación atómica de carpeta staging (B1–B5)
Fecha: 2026-12-03. Unidad: `S4_W05_A3_P1_H3_ATOMIC_OFFLINE_STAGE_SEAL_DEV`. Alcance Linux/JDK21 DEV, sin P2 ni migración/Apply.

## B1 — Evidencia diferencial
Base `15ae787f6cec361a1a3b16dfbd7ba265dae13dd7`. El código `FileSql16DevRootLeaseOwner.stageOfflineCopy` crea la carpeta privada `faro-g3a-offline-*`, verifica MAIN/WAL/SHM y su manifest contra el original y devuelve `OfflineStage`. `stageSnapshotWithWalPolicy` limpia errores cooperativos sólo si no hay cuarentena; una caída con `Runtime.halt(79)` deja la carpeta. G4 prueba que un segundo owner no la reutiliza, y las nuevas pruebas H1–H3 del SHA actual se ejecutan en CI 47096367378. Todavía no atribuirles B7 PASS hasta XML original. Falta distinción visible en disco entre carpeta incompleta y una completada para diagnósticos de operadores; no hay consumidor de snapshots por ruta ni autoridad persistente.

## B2 — Comparación / reutilización
V4.4 AtomicApply/receipt/Undo requieren materialización cerrada, pero NO deben importarse como permiso de recuperación a P1. V5 ya autentica descriptor, owner y epoch, mantiene originales intocados, y sólo expone un `OfflineStage` tras validación. Reusar tests/fixtures y el mismo staging; corregir sólo la publicación final. No repetir 637 resultados ni reabrir unidades B7 antiguas.

## B3 — Alternativas
A: `Files.move` con `StandardCopyOption.ATOMIC_MOVE` y prefijo diferencial PENDING/VERIFIED: ADAPTAR. Sin cross-device porque mismo padre; fail closed si no hay movimiento atómico. B: marcador textual `.done`: DESCARTAR, podría quedar parcial y obliga nuevo lector y fsync más complejos. C: aceptar prefijo antiguo y buscar por nombre: DESCARTAR. D: borrar copias al iniciar: DESCARTAR sin autorización. E: reconstruir snapshots desde rutas abandonadas: DESCARTAR.

## B4 — Diseño y aceptación exacta
Antes de copiar, crear sólo `faro-g3a-pending-*`. Tras validaciones de hash/SQLite, WAL y Kitchen, cierre de la copia de verificación y revalidación del epoch, convertir a `faro-g3a-verified-<mismo sufijo aleatorio>` mediante `ATOMIC_MOVE`. Comprobar `fileKey` y directorio padre estables, preexistencia NOFOLLOW del destino y no exportar ruta PENDING. Actualizar el callback de limpieza/identidad de carpeta tras move antes de retornar `OfflineStage`. Si falla antes del move, cualquier resto sólo lleva prefijo PENDING; si falla después del move, los bytes ya fueron validados y los registros siguen privados. No prometer durabilidad frente a corte de corriente ni autenticidad frente a actor no cooperante.
B6 máximo tres rutas exactas: `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`, `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`, `.github/workflows/faro-v5-p1-h3-atomic-seal-directed.yml`. Pruebas nuevas prefijo `hardenP1H3Seal*`: positivo devuelve solo VERIFIED; crash forzado deja PENDING, nuevo intento devuelve VERIFIED separado sin eliminar/aceptar el resto. CI JVM dirigida, 2 casos y XML original SHA256. Sólo después de B7 del código anterior, guardia, permiso READY separado, B6, CI y B7.

## B5 — Auditoría adversarial (GO condicional)
No admitir destino fuera del parent canonical, NOFOLLOW + llave de directorio antes/después, fail closed si ATOMIC_MOVE no soportado, no hacer REPLACE_EXISTING ni fallback copy-delete. Excluir `.verification` del resultado sellado. No permitir selección ni carga de PENDING. El prefijo VERIFIED es señal de fase del productor, **NO** firma ni testigo suficiente de contenido para importación: quien lea persistente en el futuro deberá tener su propia preauditoría/verificación criptográfica y permiso. Ninguna limpieza automática de abandonadas. Mantener originales, CAS remoto, P2 READ_ONLY, SQL16 ACTIVE, V2 productiva, pagos, stock y Auto/Noche OFF; main/V4.4 sin cambios. **B5 GO sólo para tres rutas TEST/DEV y después de B7 del paquete H1–H3**.

## B6/B7
PENDIENTES, sin afirmación PASS. No emitir READY ni escribir código antes de que pasen preauditoría y guardia de este documento.
