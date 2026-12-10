# FARO V5 — Protocolo Adaptativo V1 · referencia V5 y entregas por riesgo

Fecha: 2026-12-10. Alcance: **metodología documental para nuevos cambios de experiencia e integración V5**, no cierre funcional, no READY, sin modificación de guardia o contratos de seguridad.

## Decisión humana y vigencia
El usuario aprobó actualizar la metodología: V5 es la referencia funcional vigente y la comparación sistemática con V4.4 deja de ser obligatoria. Esta norma aplica **prospectivamente** y prevalece sobre cualquier instrucción histórica genérica de B2 que exija consultar V4.4 para todas las unidades. Conserva los B1–B7 y las certificaciones históricas, sin reescribirlas. El último HEAD remoto, puntero de continuidad, permisos y writer CAS prevalecen sobre handoffs obsoletos.

V4.4 queda como **legado histórico de consulta excepcional**, exclusivamente si existe una brecha real de migración, compatibilidad o un criterio de UX expresamente aprobado que remita a V4.4. Debe anotarse la razón concreta; nunca portar automáticamente datos, persistencia, código o permisos desde V4.4. No tocar la rama `main` ni el repositorio legado.

## B1–B7 modernizados: compactos, completos y verificables

- **B1 · Estado V5**: identificar objetivo de usuario, código V5 actual, decisiones y pruebas originales ya certificadas; evidencia exacta y brecha restante. No repetir auditorías válidas.
- **B2 · Delta respecto de V5**: describir qué cambiará frente al último HEAD y al contrato/UX V5 aprobado; reutilizar componentes V5 antes de crear nuevos. V4.4 solo excepcional y motivado.
- **B3 · Alternativas proporcionales**: para una decisión arquitectónica o de seguridad, comparar opciones y fuentes pertinentes; para cambios rutinarios, registrar por qué la alternativa existente V5 es suficiente, sin investigación artificial. **El bloque y su evidencia no se omiten**.
- **B4 · Paquete exacto**: resultado verificable por recorrido de usuario, archivos literales, entradas/salidas, dueño del dato, alcance de autorización, dependencias y aceptación. Máximo 20 rutas, sin globs ni permisos globales.
- **B5 · Prueba adversarial proporcional**: determinar riesgo, casos positivos y negativos, invariantes, impacto y STOP. No minimizar pruebas para justificar clasificación favorable.
- **B6 · Implementación**: solo después de guardia documental SUCCESS, permiso READY exacto en commit separado, preflight PASS y writer remoto CAS contra HEAD. Uno o pocos commits funcionales acotados, `FARO-UNIT`, sin mezclar código y permiso. Liberar writer antes de CI.
- **B7 · Auditoría de salida**: CI dirigida al SHA exacto, artefactos/logs/XML originales cuando corresponda, regresiones afectadas, veredicto PASS/RED_FIX/STOP y checkpoint durable. No pasar a otra unidad funcional si la anterior tiene RED_FIX sin cerrar.

Para cada unidad, **B1–B5 pueden ocupar una sola ficha integral** con cinco encabezados, referencias a evidencias previas y solo las diferencias reales. El gate actual exige evidencia VERIFIED por cada bloque: **no se elimina ninguno ni se modifica el verificador en esta versión**. El cierre B7 y la preparación de la siguiente unidad pueden compartir una publicación documental cuando sus controles lo permitan.

## Clasificación de riesgo y pruebas

| Clase | Actividad | Evidencia proporcional mínima |
| --- | --- | --- |
| D0, documentación | Guías, decisiones y textos sin código funcional | Diff documental, revisión de coherencia, guardia y writer liberado. No fingir pruebas funcionales nuevas. |
| R1, UX pura | Composición, orden visual, etiquetas y accesibilidad sin cambiar datos, permisos, navegación sensible ni efectos | Prueba del recorrido afectado, estados vacío/error y contraste o escala 200% cuando aplique; capturas/semántica o Android CI según superficie. Sin reejecutar suites financieras intactas. |
| R2, integración | Navegación entre módulos, llamadas entre superficies, lectura contextual, Radar, revocación/foco | Pruebas positivas/negativas de identidad, permisos, destino correcto, enfoque, retorno y datos no divulgados; Android/API35 si el comportamiento depende del sistema. |
| R3, sensible | Finanzas, escrituras, Apply/Undo, recibos, persistencia, SQL16, roots, writer/autoridad, seguridad o política de egreso | B1–B7 completos, atomicidad, doble intento, fallos/rollback, UNKNOWN, recuperación, autenticidad, regresión exacta y evidencia original. Sin rebajas. |

Si una tarea mezcla clases, usar **la más alta**; ante duda clasificar R2/R3. Clasificación de riesgo **no reemplaza** READY, guardia ni consentimiento humano exigible para nuevas rutas. La expresión «continuamos» solo reanuda trabajo ya autorizado; no concede derechos nuevos.

## Productividad y separación de responsabilidades

Priorizar **recorridos completos de producto**, no microscopías administrativas. Agrupar cambios que compartan objetivo, autoridad y prueba, sin forzar dependencias ni superar 20 rutas. Medir avance por recorridos útiles y defectos/residuos, no por cantidad de commits. Reusar B7 y pruebas originales no afectadas en vez de volver a certificarlas. Cuando la CI ejecuta, el writer debe estar RELEASED; es posible adelantar preparación READ_ONLY de otro paquete.

Dot puede implementar y certificar DEV dentro de las rutas aprobadas; la **auditoría independiente de P0**, los ajustes de UX consensuados y la **aceptación física G15** siguen reservados a la revisión posterior del usuario y asistente. No anticipar cierre global, producción, pagos, servicios pagos, Auto/Noche ni nuevas conexiones.

## Cambio de control y adopción

Esta versión es **DOCUMENTAL y compatible con la guardia existente**: no toca `scripts/quality/faro-protocol-gate.py`, sus tests, el workflow de siete bloques, writer CAS ni permisos. La comparación V4.4 se retira de B2 ordinario pero permanece disponible si un caso exacto lo requiere. Un futuro cambio al gate sería otra unidad formal, con pruebas propias y aprobación específica. El piloto R1 de UX se evalúa después en un paquete autorizado; no queda aprobado por este documento.

**Salida de esta unidad documental:** AGENTS.md enlaza este protocolo, el documento existe en el HEAD del branch de trabajo, guardia seven-block-evidence SUCCESS al nuevo SHA, writer remoto RELEASED. No se publican nuevos PASS funcionales.
