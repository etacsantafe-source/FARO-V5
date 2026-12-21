# FARO — Cocina M4A cierre acotado DEV y piloto CI — 2026-12-21

Base documental 2e1ef747fcf7e81a41f2b42bb3ea8cfb5491c96d (guardia 50861890023 SUCCESS, writer RELEASED 4481). Autorizaciones exact12 M4A y piloto CI exact1 conservadas en permiso. Esta entrega sólo modifica documentación de cierre, permiso y puntero.

## B7
PASS — CLOSED_SCOPED_DEV. Fuente ejecutable fb55f9eb49cc073a044d05159485d9a41d3a2565; harness de recuperación cf4fb916981aef39af5fba9aba9f51397d186eac (guardia 50861875700 SUCCESS). Diferencia entre fuente y harness limitada al workflow autorizado y documentación; ejecución vinculada a APK originales, no recompilados. No se cambia producto ni oráculos.

| Evidencia original | Run | Artefacto ID | SHA-256 ZIP | Resultado |
|---|---|---|---|---|
| Build/JVM | 50853503367 | 17460338379 | f43d0f2ded8e9384bd03d8f336bc5142e5bc39b22d3b05f380621e3bc689f1d8 | 106/106: maintenance 1, generation 4, surface 101 |
| Regresiones Android | 50853503367 | 17461048134 | 22a9432aa3cb9aedaa936414b5e39dfd237505f3d85024ab66f99936c75fcb5b | 14/14: D14 7, M3 3+3, K00 1; 29 PNG |
| Productor APK positivo | 50853503367 | 17461621119 | 22d8f0e5edc881ee2b8ac474b9de7af4742e076cdecd332a629389cd926692fa | Fuente y manifest originales |
| Lectura conectada | 50861875843 | 17463269957 | 0a1cfc06e51976ae49cd9097a02f8778d425e322061e3c3918265454f138c7a4 | job 156985580283 SUCCESS; 8/8, 12 PNG producto, 2 PNG preflight |

XML originales inspeccionados, sin fallos ni omisiones en los casos contabilizados. K01 lectura auténtica plan/previsión/stock; K02 revocación de acceso; K03 recibo alterado rechazado; K04 temas y filtros reales. Cada caso ejecutado en API35 100% y 200% (8/8). 12 PNG de producto distintos y válidos: portada, planificación, stock, claro/oscuro en ambas escalas. Preflight HOME sano, airplane=1, wifi=0. ZIP de recuperación verificado CRC y SHA. Apps/manifest APK origen fijados por SHA; app positiva instalada antes/después en ambos perfiles f76267c178068013e080d8e09e22bce00204b4b6b3cae0beba268c53f80d2b0b; test instalado antes/después en ambos ab3c689cef74931bc7f37fb54990c593ca38f74892dc8d4eb6624ae9967ccbd0. App negativa instalada dc45d089cd945213e165faf123d73cda8e232342176487ac1ab08506b06b3eaf; SHA de test local negativo coincide con test positivo, pero el hash directo del test instalado en runner negativo no quedó registrado. No se inventa esa medición retrospectiva; alcance B7 DEV, no certificación de cadena física de ese runner. Los XML negativos/regresión originales y la integridad de app negativa se preservan.

Total: 128/128 casos distintos (106 JVM + 22 Android), 41 PNG producto + 2 preflight. Las dos ramas omitidas en run de recuperación lo fueron por diseño; las pruebas aprobadas se conservaron por fuente/manifest/artefacto, no se cuentan duplicados. Sin G15 real, datos personales reales, Apply comercial, producción ni escritura de negocio. Finanzas, Inicio y diseño Cocina M3 congelados. M4B, M4C, M5 y M6 no certificados. Pulido visual final global diferido por decisión humana.

## Continuidad CI
El piloto exact1 queda cerrado en su alcance. Para próximos paquetes usar como referencia los tres jobs independientes (build/JVM, regresiones, lectura conectada), APK/manifest anclados a SHA, preflight HOME antes de instrumentar, y recuperación aislada sólo si artefactos originales íntegros y delta entre fuente/harness verificable. No promover el pin histórico específico de esta recuperación como regla universal; cualquier adaptación o migración transversal requiere alcance exacto, preauditoría y autorización vigentes. Preservar fallos reales, no repetir casos certificados por infraestructura. Workflows históricos intactos.

Siguiente: M4B acciones Review de Cocina, preauditoría READ_ONLY de recorridos/dependencias y propuesta exacta con patrón CI validado; M4C cruces según disponibilidad después. Sin READY ni autoridad adicional en este cierre. Permiso BLOCKED (0 rutas), writer RELEASED esperado 4483; confirmar guardia documental del checkpoint.
