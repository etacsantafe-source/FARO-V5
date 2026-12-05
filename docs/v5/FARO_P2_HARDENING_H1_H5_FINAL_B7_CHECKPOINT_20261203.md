# FARO V5 — P2 SQL16 DEV · HARDENING H1–H5 cerrado en alcance TEST_ONLY
Fecha: 2026-12-03. Unidad `S4_W05_A3_P2_HARDENING_H1_H4_TEST_ONLY`.

## B7 — auditoría final dirigida: PASS 4/4 XML originales
P2 base S1A–S1E ya estaba B7 PASS DEV bajo `249441d213e9b9872c62d4cfd66a9fd4245cf88e`, CI `47158757959`, XML 21/21. Se volvió a descargar el artefacto original ID 15753750073 y se parsearon sus cuatro XML independientemente: 18+1+1+1=21, cero fallos/errores/skips, ZIP sha256 `aad997c1aacfac599e8653558e5cfc3d7c1994466ebdc067897f9ac71510d860`, igual al declarado históricamente. No se reejecutó la suite.

Preauditoría diferencial H1–H5 `docs/v5/FARO_P2_HARDENING_H1_H5_B1_B5_20261203.md` @119bd7e7, guardia 47160544108 SUCCESS. Permiso READY exact2 @06e6ea83, guardia READY 47160809346 SUCCESS. Commit B6 sólo dos rutas test/CI `9a49105d2648e47af4af7729b02efe058cdafd55`; guardia del código 47161100714 SUCCESS. CI dirigida 47161100767, job 144448477792 SUCCESS:
- `hardenP2H1PrivateSealSymlinkIsNeverAdmission` — el sello sustituido por enlace simbólico es rechazado; originales inmutados.
- `hardenP2H2ForeignExpectedSealDigestCannotAdoptImage` — digest externo ajeno al materializador no autentica una imagen; el digest correcto sí, originales inmutados.
- `hardenP2H3TwoValidlyNamedPointerTempsCannotBeAdoptedOrDeleted` — dos temporales coherentes de nombre fuerzan STOP sin adopción ni borrado, originales inmutados.
- `hardenP2H4UnverifiedJournalTempRejectsResumeWithoutCleanup` — residuo de journal no autenticado bloquea retoma, conserva residuo y originales inmutados.

ZIP original de CI H1–H4 artefacto 15754475695, SHA256 `969731400eaaaaf6a91da471091b9685adeab93e6d6b4e282f74393567d186f7`, coincidencia con digest GitHub. XML `Sql16DevOwnerOperationPhaseBindingT2Test.xml`, SHA256 `105ed5f4c439d34ae7c8c004885aef22a356c52bcb95f4d871deeaecd6a59f3d`. **Cuatro casos enumerados: tests=4, failures=0, errors=0, skipped=0.** Verificación independiente descargando ZIP y parseando XML con ElementTree y SHA256, no por resumen generado por workflow solamente. Los cuatro comparan SHA-256 de TODOS los archivos regulares originales, incluidos WAL/SHM y los materiales existentes.

## H5 — gobernanza y cierre
Fronteras: P2 SQL16 DEV offline Linux/JDK21, sin entrada productiva ni host Android; G15 físico NO_RUN. No se habilitaron SQL16 ACTIVE de usuario, V2 productiva, Apply, pagos, stock real, Auto/Noche. No se tocaron main/V4.4 ni se reabrieron los 21 casos P2 o pruebas P1. Permiso de H1–H4 se consume y vuelve a BLOCKED; paths vacíos, last_code_review apunta al B7 y SHA de código exacto. El puntero conserva `A3A2 READ_ONLY` como próximo paso, sin permiso B6 para A3A2. El writer CAS remoto se adquirió para el cierre en epoch 2894; liberar y verificar RELEASED en el mismo epoch después del commit, sin mantenerlo durante la guardia. La guardia de este commit de cierre aún requiere verificación posterior a la publicación: no se presume éxito anticipadamente.

**Dictamen limitado: P2 HARDENED B7 PASS en DEV aislado.** Residuos adversariales se retienen a propósito (fail-closed, no recuperación automática); no se certifican disponibilidad frente a residuos no confiables, pérdida eléctrica arbitraria, host Android ni escritores externos fuera del protocolo. Cualquier activación real exige sus propios B1–B7, permisos humanos y pruebas separadas.
