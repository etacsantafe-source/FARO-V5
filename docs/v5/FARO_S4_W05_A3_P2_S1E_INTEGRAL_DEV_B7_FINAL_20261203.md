# FARO V5 — W05-A3 P2 SQL16 DEV aislado cerrado: S1A–S1E
## B7 — PASS GLOBAL DE P2 EN LINUX/JDK21 DEV (no productivo)
SHA de aceptación `249441d213e9b9872c62d4cfd66a9fd4245cf88e`, READY exact2 `a8b8f2608d6607f5ff1b1278b70cc485b162352c`, guard READY 47158408365 SUCCESS; guard código 47158758328 SUCCESS. CI 47158757959, job 144439993820 SUCCESS. ZIP original GitHub 15753750073, sha256:aad997c1aacfac599e8653558e5cfc3d7c1994466ebdc067897f9ac71510d860; checksum de descarga contrastado, cuatro XML parseados, 21/21, cero fallos, errores y omitted/skips:
- Sql16DevOwnerOperationPhaseBindingT2Test: 18, SHA256 054df075072d103c626b9e63076144e6233ffc85e20663042bba3c37713d6d67
- FaroV5Household16WalIntentLedgerTest: 1, SHA256 96a5c529c01a844e20044aaa4e1ee7ca202bc0608925bd8fef8752567b74e240
- FaroV5Household16TicketJournalPrepareTest: 1, SHA256 8b9c404a106d5243cac066f47acdc15bf97fffedd340fc13240fc453bf6dea10
- FaroV5Household16WalPhysicalVerifiedReceiptTest: 1, SHA256 011dde5ff2a82b4521be20d106bdef21716bf74b7ee95dbb61e61f9a22a0389b

Caso integral nuevo: imagen autenticada privada, cinco SQLite por generación, selección SQL16 con CAS N+1, seis secciones Cocina, cinco recibos preservados y fila sólo en WAL, rollback seguro N+2 y reapertura idempotente con dueño nuevo, sin cambiar ninguno de los originales. 17 regresiones directas: bootstrap, PRE/POST, crash real JVM, ABA, lease perdido/ajeno, intentos duplicados, corrupción/alias, retorno y prohibición de rollback tras material writes. Tres positivos separados de respaldo V13 real, INTENT durable y recibo físico. Estos últimos son controles de origen separados, no se confundieron con una campaña Android o un archivo de usuario.

| Fase | Evidencia de aceptación |
| --- | --- |
| S1A | Política pura FULL pointer, B7 56/56 histórico, código a8ff520fbebe3d716401e83600ebad20030c4915, CI 46331469346. Sin repetir. |
| S1B | Protección y anexión no-replace ya certificadas, más bootstrap exacto de dos generaciones con control original; código 9f2d3ffdb54ed2e75424e1c2d8826d0d3a0be5ab, CI 47153581862 6/6 XML. |
| S1C | PRE/POST observacional ligados a owner, hilo, operación, INTENT/fence, digest y full pointer; código b9fd43fc94a8f0acd4c047be60a9e6a0fcc49f7a, CI 47154883410 8/8 XML. |
| S1D | Cutover y rollback sólo elegible; código 274a62eefad0852584b2062bb444bda13d33aadf, CI 47156238752 9/9 XML. Reconciliación exacta de enlace temporal verificada en procesos detenidos realmente; código d9b688b857bd482161cc8f88603ab651e61cd659, CI 47157402119 9/9 XML. |
| S1E | Esta aceptación integral Linux/JDK21 de SHA exacto, CI 47158757959, 21/21 XML originales. |

**Cierre de P2 en el alcance SQL16 DEV aislado.** El caso usa las rutas de mantenimiento Linux/SDS inscritas en S1B–S1D. No existe entrada productiva/Android habilitada para este camino: API35, APK y Moto G15 NO_RUN; no se certifican Android ni resistencia a pérdida eléctrica arbitraria o a un escritor fuera del protocolo. Material no demostrado se rechaza sin adoptar ni borrar los originales. No se activaron SQL16 productivo/ACTIVE de usuario, V2 productiva, Apply, pagos, stock real ni Auto/Noche; main y V4.4 intactos. Permiso READY consumido, paths vacíos. Reconciliar writer RELEASED y verificar guard de este checkpoint después de publicar.

## Próxima unidad A3A2 — preparada en lectura, no iniciada
Punto de partida: `docs/v5/FARO_S4_W05_A3_A3A2_B1_B5_20261128.md` y `docs/v5/FARO_S4_W05_A3_KITCHEN_INTEGRAL_ROADMAP_20261128.md`. Revalidar por separado la dependencia integral A3A1C y los contratos existentes recipe.save, recipe.delete, meal.plan y meal.cancel; catálogo no otorga ejecución. Mantener owner Household único y boundaries Review/Apply, confirmación, recetas referenciadas, idempotencia, recibos y Undo; no heredar stock.consume, pagos ni actividad productiva. No hubo B6, READY, escritura funcional ni activación de A3A2 en este cierre.
