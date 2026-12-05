# P2 S1D — reconciliar sólo residuo exacto del pointer append
Unidad S4_W05_A3_P2_S1D_POINTER_LINK_RECONCILE_DEV, base 274a62eefad0852584b2062bb444bda13d33aadf, guard 47156237971 SUCCESS; B7 docs/v5/FARO_S4_W05_A3_P2_S1D_DEV_CUTOVER_RECOVERY_B7_20261203.md.
## B1 — hueco
Si el proceso muere con .p2-pointer-UUID.tmp íntegro antes del link, la comprobación del árbol ve una entrada adicional. Tras el link y antes de unlink, el lector rechaza dos enlaces al mismo registro. S1D recupera otros bordes durables. No convertir un nombre o una coincidencia parcial de bytes en restitución automática.
## B2 — reutilización
Mismo sello esperado externo, owner/gate y journal preparado, nombre y codec de Sql16DevExactPointerAppend existente. V4.4 sólo UX, no recuperar por ID ni por stem.
## B3 — alternativas
Reusar POSIX hardlinks, FileChannel.force y SDS ya auditados. ADAPTAR validar árbol completo más registro(s) exacto(s); sólo entonces unlink relativo de único temporal conocido, fsync y revalidar. DESCARTAR borrar todo .tmp, aceptar dos links como runtime normal o regenerar el sello. No adoptar journal temporal parcial ni cambio no atestado.
## B4 — rutas exactas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevBootstrapImage.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevBootstrapCutover.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-p2-s1d-pointer-reconcile-directed.yml
Sólo raíz reservada, owner real y fase SWITCH_PREPARED o ROLLBACK_PREPARED sin escrituras. Si destino ausente, temporal de un enlace con contenido exacto e imagen anterior intacta. Si destino presente, comprobar dos enlaces, mismo inode y bytes exactos, y todas las otras adiciones contra sello original. SDS+identidad antes de retirar exclusivamente el temporal; fsync y validación normal posterior. Antes de reconciliar una orden explícita de rollback, comprobar que no corresponde a switch inconcluso. Sin permisos nuevos para host ni secuencia.
## B5 — GO acotado
Cuatro casos: tres detenciones reales (antes de link, tras link switch, tras link rollback), y bytes incorrectos en nombre válido preservados sin borrar. Cinco regresiones de transición/rollback. XML 9 exactos. Se conserva UNKNOWN ante alias adicional, múltiples temporales, bytes cambiados, fase o raíz ajena. No activar producción, material writes, Apply/G15. Pendiente S1E separado y prueba Android/APK sólo si la ruta la alcanza.
