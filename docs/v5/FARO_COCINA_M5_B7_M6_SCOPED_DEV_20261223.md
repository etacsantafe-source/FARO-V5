# FARO Cocina — M5 B7 y M6 cierre del alcance ProductFirst DEV
22/12/2026 ART. Base c8eca6f9c4ae4ba2e757bcccca055ed04b1b8055; guardia 51223665188 SUCCESS; writer RELEASED 4573 verificado. Autorización humana M5 exact2 y encadenamiento. D0 documental: no cambio de aplicación ni nueva CI funcional.

## B7
S4_PRODUCT_FIRST_COCINA_M5_INTEGRATED_RECOVERY_DEV PASS SCOPED DEV. B6 ebd60a11b3ca612d90dc047aa946047c5f287ffc, árbol 8716563e36f6aa598b84fa0320d9b35238bbef7c, READY 6c73d83be1c0d1a11f0a1ba32da58bcec49e0548 guard 51222695546 SUCCESS; guard fuente 51223511161 SUCCESS, S3 Home 51223511138 SUCCESS. CI aislada [51223511347](https://github.com/etacsantafe-source/FARO-V5/actions/runs/51223511347) SUCCESS, cinco jobs verdes; cinco XML originales (5/5, 0 fallos/errores/skips), API35, airplane=1, WiFi=0, fuente exacta, APK app/test verificados antes y después en cada fase (expected/local/device/pull). Seis PNG independientes 1080x2340, hashes comprobados y revisión visual. ZIP descargados y verificados SHA-256 y CRC, manifiesto producer y bytes de APK del tar comprobados.
- App: 2c4034f075a50a83e43ef2c305910cb15a315a6d2dd15b2f1471894514b6d8b9; test: 1a20d0b44bd3b76b5f3d318c4762435304537d87b325a9eeedfa5a3e715f7435. ar.com.faro.alpha.productfirstdev, sintético aislado; no APK de producción.
| Caso | Artefacto | SHA-256 XML original | Resultado |
|---|---|---|---|
| m01 100 COMMIT y marker original | 17618082269 | df0d583e73a829d11eaa538dcbcf0acfd7bb635d082c94bc0ed9016c3f72f44f | PASS |
| m02 100 nueva ejecución y recibo | 17618082269 | de4d02476dec3b11c8703a47cbc245e1c6b8edc5ac8c5636b080139ade8bb12f | PASS |
| m03 100 expiración | 17618276860 | afb329933d58b2e706bf294e625c5e57e662fe245dcab76528940281194dffde | PASS |
| m04 100 destino/foco nativo | 17618048245 | ff20cd44277ac47dafb30171d6e02bf2fea676cb9d51cf0fec4cc7240f0c87ca | PASS |
| m04 200 destino/foco nativo | 17618576725 | 4a397cb3464d8874560a01906a1e57a9fbcb6b103d99ec991b9d25a21ab1ffa2 | PASS |

Artefactos ZIP originales:
- 17618576725: sha256:354f2413ca5a9453bf43560b507eb2895efd64279d25ca850623f9c27a0282c4
- 17618276860: sha256:95b65687b379003c280535279a04ed2dbf3f37314b04fc801c94aacd41a7d0a2
- 17618082269: sha256:ab3f3b4e97eb0cf724987c730134575325af8ca1c85ef8561d825550719cfd34
- 17618048245: sha256:fb0d7371a1a4f8c8534a1d62fa0cfe3abef979a1af3ccf7fdba3072ca987ea2d
- 17617436894: sha256:86ec6e176138aeea450b19d531b74d801820f1530275d22a1f32c8e96545101c
- 17615764861: sha256:bebc7f20179edd75311257a48879b7db575b8b5bdbf732f72d7260de7f6ff4ad
m01/02: marcador genuino capturado durante confirmación, SHA-256 fc623693dc025586157f31b86bb519b5ae4e8d82ce6db7a006c4ce7632e30fd7; idénticos original/restaurado/leído al reinicio, mismo receipt tx-a1929e6d-b46b-44c3-9091-7a9f36a98e36. Dos filas CONSUME (arroz 1000, porotos 2000, revisiones 4 y 5); oráculo SQLite en copia, mismas filas y recibo tras consulta/reentrada en m02; no segundo Apply. Procesos 3908:15115 -> 4562:22353; pid antes y después de force-stop vacío (instrumentación ya terminó el primero), por tanto evidencia de reinicio real con reconstrucción de ack, **no** muerte provocada dentro de ventana COMMIT-ack ni prueba de que force-stop mató un proceso vivo. Ventanas crash reales del motor conservan pruebas JVM anteriores. m03 reloj monotónico 180183 ms; al expirar no queda aprobación ni mutación. m04 salida Chat y pérdida de foco nativo revocan la aprobación, sin mutar stock; 100/200.

## M6 — matriz de cierre acotado
| Unidad | Resultado y conexión | CI conservada (no sumar como pruebas únicas) |
|---|---|---|
| M1/M2 | decisiones históricas aprobadas, referencias originales incompletas; no se afirma paridad íntegra | M3 acceptance map |
| M3 | baseline visual humano aceptado, pulido aplazado global | 50692897834 13/13 + 28 PNG |
| M4A | lectura independiente autenticada: recetas, planificación, inventario, faltantes, revocación; UNKNOWN explícito | 50853503367/50861875843 128/128 |
| M4B1 | crear/editar/borrar receta, planificar/cancelar jornada con Review/Approve/Confirm y recibo | 50889142818/50945865574 154/154 |
| M4B2A | preparación de dos lotes atómica y Undo por recibo, recuperación | 50952717939/50964739639 142/142 |
| M4B2B | alimentos preparados/sobrantes medidos, uso, Undo, controles y revocación | 51036722046 191/191 |
| M4C1 | abastecimiento derivado de disponibilidad/planificación, sin compras automáticas | 51051227096/51091512239 148/148 |
| M4C2 | handoff SmartCompra de sugerencia autorizada con nueva lectura/gesto propios, navegación/tema | 51207570377/51212970086/51217617556 130/130 |
| M5 | cinco pruebas diferenciales anteriores, no repetición de motor ni M4 | 51223511347 5/5 |
| M6 | CLOSED_SCOPED_DEV al verificarse guardia y CAS de este checkpoint, exclusivamente recorridos implementados | guard documental de este commit |

W05 24/24 original CI 47261633155 conserva alcance v2CoreDev; no equivale a nueva aceptación ProductFirst. Evidencias de cada fila en entradas B7 anteriores del puntero; fallos originales retenidos. Exclusiones explícitas: porciones disponibles no deducibles de unidades medidas, capacidad/ocupación/tiempo/caducidad no respaldados permanecen desconocidos; controles sin contrato de capacidad o ingreso manual deshabilitados, ingreso corresponde a SmartCompra. No se presentan como funciones completas. Pulido visual y retirada de controles DEV diferidos al acabado global conforme decisión humana; no modificar ahora. Cuatro incidencias históricas W02-E/W03-G Radar, A4 N015 oráculo contador y W05-A2D1B preflight ajeno siguen OPEN (últimos 51207570169/51207570123/51207570529/51207570082), ver conciliación M4B1; M5 sólo agrega test/workflow, no delta producto; reconciliar separadamente antes de aceptación global, no PASS falsos. G15 NOT_RUN_PHYSICAL, producción OFF, no cierre global S4. 

Contrato hacia Inicio (congelado): Household canónico, divulgar sólo recuento de faltantes comprobados/cobertura/fecha y existencia de sugerencia (nunca compra ni stock previsto como real), enlace Cocina o SmartCompra cuando destino válido; alcance generación, owner, fuente y frescura explícitos, lectura propia autorizada por superficie, caducidad y pérdida de destino/foco revocan; sin grants heredados, errores/ausencia=UNKNOWN, semáforo sólo prioridad canónica. Integración futura y aceptación por permiso propio; ninguna nueva autoridad aquí.

Siguiente: SMARTCOMPRA M1/M2 READ_ONLY; recuperar decisiones/referencias, reutilizar W05 A2/A3 y W06/W07 para compras, recepción, inventario, Review/Apply/recibos/Undo, sin motor duplicado. Hoy handoff contextual es sólo lectura, no pantalla integral ProductFirst. Proponer y aprobar interfaz/producto antes de rutas nuevas. Mantener Finanzas/Inicio/Cocina congelados; no G15, real data, pagos, V2/SQL16 productivos, Auto/Noche, Work/Codex ni APIs pagas. Permiso BLOCKED, cero rutas; writer esperado RELEASED 4575; verificar guardia final tras publicación.
