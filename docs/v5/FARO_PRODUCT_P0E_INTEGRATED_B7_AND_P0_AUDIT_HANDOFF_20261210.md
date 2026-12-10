# Producto Primero P0 · P0-E certificado y entrega para auditoría independiente

## B7
**P0-E PASS acotado, 1/1 recorrido integrado Android API35 original.** En este corte: **P0 LISTO PARA AUDITORÍA INDEPENDIENTE en DEV**, no cerrado globalmente ni habilitado para uso real. Código funcional de la app intacto desde A B7: E agrega sólo su prueba y workflow. B6 `e32e9ceef8025b9dd959e69357e8e4650db913a3`, RED_FIX del selector del borrador `eb9eff76673d3ad9b994f30c76024c8dfbe60d16`. CI [48671276673](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48671276673) y guardia [48671276551](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48671276551) SUCCESS al SHA exacto.

- [ZIP original 16465939798](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48671276673/artifacts/16465939798), SHA-256 verificado `75078e01a5e4da66b56e1672a725c97af199751bdd9badc0f867a786d65083d1`; JUnit `2f2fcea6d257c38e357da42fc9a0a636be40a51e86e97dec6f6276742d91adce`, 1/1 sin errores, fallos ni omitidos. APK exacto compilado e instalado `33fad9987385bff76c444613032fe531a71cb50d9af8417f2b0a6607356f6945`; Android API35, ProductFirst DEV, fuente 200%, modo avión, Wi-Fi OFF y manifiesto sin INTERNET.
- La prueba guardó un borrador real y comprobó el ID canónico del Chat. Pasó por Inicio → Radar → Asunto exacto con un segundo gesto → Finanzas → detalle de obligación ARS de la cuenta correcta. Android transfirió foco efectivo a Ajustes: la lectura quedó revocada al volver. Luego se confirmó explícitamente un ingreso ficticio ARS 12,34 en el Chat original. Un Chat diferente no pudo abrir el recibo.
- Force-stop sin borrar datos, PID 2515 → 4825. Reabrió el Chat original por su identidad y borrador; solicitó el recibo y se mostró el mismo original. SQLite antes/tras otro Chat/tras reiniciar: un asiento, un COMMITTED, una revisión material (1 → 2), mismo recibo/huella, cero efectos extra. Los archivos observados de Finanzas lectura, obligaciones y Asuntos conservaron su hash; no se emitieron pagos ni escrituras en esas raíces.
- [CI roja 48669275857](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48669275857), [ZIP 16466173889](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48669275857/artifacts/16466173889) SHA-256 `9cd48fa9deeb6d2c710188d83883dc3216269940e18bb2cb652f404a004d98f3`: selector de placeholder incorrecto en un editor con borrador restaurado. Se conservó el original y se corrigió únicamente una línea del test, no código del producto ni controles.

## Árbol y evidencia reutilizada
No se repitieron certificaciones históricas. Los PASS de la tabla se limitan a cada contrato DEV; casos fuera del alcance no se contabilizan.
| Unidad | Estado | CI original | Evidencia específica |
| --- | --- | --- | --- |
| G0 · Host ProductFirst | PASS DEV acotado | [48117897806](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48117897806) | Aislamiento del paquete y entrada Chat; 14 API35 |
| P0-01A · Primer uso | PASS DEV acotado | [48206196989](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48206196989) | Chat, 6 API35 |
| P0-01B1 · Arranque y borradores | PASS DEV acotado | [48217272849](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48217272849) | 8 JVM + 3 API35; reinicio |
| P0-01B2 · Drawer | PASS DEV acotado | [48280432687](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48280432687) | Recientes, fijados y desarchivar; 6 JVM + 1 API35 |
| P0-02A · Radar sin fuentes | PASS DEV acotado | [48290749374](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48290749374) | Cobertura explícita, sin habilitar ninguna fuente |
| P0-02B · Objetivos en Inicio | PASS DEV acotado | [48367024306](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48367024306) | Fuente Objetivos y revocación; sin Chat |
| P0-03A · Finanzas lectura | PASS DEV acotado | [48379654103](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48379654103) | Cuenta/moneda, gráfico anual y tabla |
| P0-03B · Ventanas | PASS DEV acotado | [48389315465](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48389315465) | M0/M+7/M+12/M+36; no infiere obligaciones |
| P0-04A · Review seleccionada | PASS DEV acotado | [48399973659](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48399973659) | Cambio de Chat invalida aprobación anterior |
| P0-04B · Review presupuesto | PASS DEV acotado | [48410050115](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48410050115) | Previsualización/confirmación; no Apply en esa unidad |
| P0-04C1 · Copia de escritura | PASS DEV acotado | [48420520678](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48420520678) | Enrolamiento y autenticidad DEV separados |
| P0-04C2 · Presupuesto | PASS DEV acotado | [48444697661](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48444697661) | Apply sintético y recibo |
| P0-04D1A · Alta fundamento | PASS DEV acotado | [48526224992](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48526224992) | Cuenta sintética con apertura cero, núcleo |
| P0-04D1B · Alta Android | PASS DEV acotado | [48532023532](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48532023532) | Cuenta sintética en interfaz |
| P0-04D2 · Egreso | PASS DEV acotado | [48546063743](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48546063743) | Egreso exacto y recuperación |
| P0-04D3 · Transferencia | PASS DEV acotado | [48554961446](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48554961446) | Transferencia sintética atómica |
| P0-04D4 · Gasto desde Chat | PASS DEV acotado | [48571842480](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48571842480) | Inicio del Review desde Chat |
| G5A · Recorrido offline | PASS DEV acotado | [48452790893](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48452790893) | Chat → Inicio → Finanzas y recibo tras reinicio |
| G5B · Foco real | PASS DEV acotado | [48594592504](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48594592504) | Split API35 y revocación efectiva; no física |
| A · Obligación | PASS DEV acotado | [48665554826](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48665554826) | Detalle cuenta/período demostrados; 2 JVM + 2 API35 |
| B · Ingreso | PASS DEV acotado | [48635474985](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48635474985) | Único ingreso/recibo; 8 JVM + 2 API35 |
| C · Radar → Asunto | PASS DEV acotado | [48659068207](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48659068207) | Cuatro distintos y permiso propio; 4 API35 |
| D · Apply incierto | PASS DEV acotado | [48620440376](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48620440376) | PREPARED sin reenvío y COMMITTED antes de ACK; 2 API35 |
| E · Aceptación integrada | PASS DEV acotado | [48671276673](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48671276673) | Consulta, navegación, confirmación y recibo tras reinicio, sin reenvío |
| G6 · Aceptación física | NOT_RUN / reservada | — | Moto G15 y TalkBack hablado no comprobados |

## Matriz de aceptación A–E
| Requisito | Resultado | Límite explícito |
| --- | --- | --- |
| A · Abrir la obligación real de la cuenta y período correctos | PASS DEV | Vínculo autenticado en copia de prueba, no regla de financiación real. No inferir por moneda. |
| B · Ingreso, confirmación, recibo único y recuperación | PASS DEV | Monto, cuenta, instalación y Chat sintéticos exactos. |
| C · Inicio/Radar, máximo cuatro, deduplicación, Asunto exacto | PASS DEV | Sólo fuentes/ids probados; no lectura conjunta universal ni autoridad heredada a Chat. |
| D · UNKNOWN antes y después de COMMIT | PASS DEV acotado | XML D originales de gasto sintético: PREPARED bloqueado y COMMITTED conciliado. No generalizar a todas las operaciones. |
| E · Recorrido unido, revocación, reinicio y no duplicación | PASS DEV | Foco probado con Ajustes; se conserva también evidencia G5B. No campaña física. |
| Auditoría independiente de producto y uso real | PENDIENTE | Decisión de Diego; no P0 globalmente cerrado. |

## Código, checkpoints y originales del cierre A–E
| Unidad | SHA exacto probado | Guardia del código | Originales verificados |
| --- | --- | --- | --- |
| A | `0fff797b960ad47b0ce6d0728d4a29c1abfe0a7f` | 48665554876 | 16465587768 · 2 JVM + 2 Android |
| B | `71761f426a2252ad17aff88e895b84ca60125781` | 48635474784 | 16449939549 · 8 JVM + 2 Android |
| C | `3d9dfc18c1eadb99a104d97c5b6cef0036827a5e` | 48659068123 | 16462388560 · 4 Android |
| D | `0d8945e78c12890b938413c17b28e57d3cb00bff` | 48620440420 | 16444745278 · 2 Android |
| E | `eb9eff76673d3ad9b994f30c76024c8dfbe60d16` | 48671276551 | 16465939798 · 1 Android |

Código funcional A–C: `394500f57da0297af24b31669c2bdbdc35811e44`, `0fff797b960ad47b0ce6d0728d4a29c1abfe0a7f` (serialización), `f4876b245bb521b1ef798d2af3710b02f77c277c`, `4e933d82aca6cdc330f8172218eed9b79386e8b2`. B y C tuvieron correcciones adicionales de prueba, no contadas como producción funcional. D y E son evidencia/test/CI, no funcionalidad adicional. B7/checkpoints documentales D `1dc8f91b2d4f505fc1debd5593173a24ff957679`, B `e1cda8732aea4903c1b14d8040a81dc491b72ac5`, C `0d122790b16062d4853d8bf9d3c0a086dcf23878`, A `082ebb4d74083b11e95e498416ec0e535f3a2f01`. E es el commit que publica esta matriz; comprobar HEAD, guardia y writer global remotos. Permiso consumido `BLOCKED`, cero rutas; writer esperado RELEASED época 4006.

**Siguiente paso:** auditoría independiente de la matriz DEV y preparación separada del eventual uso físico. No iniciar G15, W11-B, P1, producción, pagos, stock real, Auto/Noche ni servicios pagos.
