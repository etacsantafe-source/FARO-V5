# FARO_PRODUCT_PHASE1_UX30_MATRIX
FARO V5 · Fase 1 Producto Primero · 2026-12-08 · READ_ONLY / DOC_ONLY.
HEAD baseline fd16ef42dd79263c8fa072fea208e4627608e540; rama work/s3-night-20261102.

**30/30 escenarios P06 examinados. LISTO_REAL 0; PASS_DEV_LIMITADO 20; PARCIAL 9; NO_VERIFICADO 1.** Estos estados indican fuerza y alcance de evidencia relevante, NO una campaña nueva de 30 tests ni 20 pruebas UX originales con correspondencia exacta caso↔XML.

## Autoridad UX sin aprobar pendientes
[P06](FARO_S4_P06_FINAL_UX_SPEC_20261113.md) define UX01–UX30. U01 apariencia sobria APROBADA; U02 Herramientas acordeón APROBADA; U03 gráfico 12 meses APROBADA; U04 cuentas+M0 detallado/M+1..M+5 compacto APROBADA; U05 Radar en Inicio/Chat/Asuntos APROBADA; U06 cero visible y rojo sólo bajo cero APROBADA; U07 Chat-first/drawer aprobada P00. U08 filtros PROPUESTA, U09 matemática PENDIENTE, U10 navegación Apply/IA PENDIENTE, U11 privacidad/egress PENDIENTE. No nuevas autorizaciones.

| Caso | Autoridad | Comportamiento exigido | Evidencia existente y límite | Estado | Test nuevo SOLO del delta |
|---|---|---|---|---|---|
| UX01 | U07 | Vacío reciente elegible vs archivado vacío | W10B recupera chat pero no par de vacíos | PARCIAL | Cold start determinista con los dos |
| UX02 | U02 U07 | Drawer compacto, sin barra inferior ni búsqueda duplicada | W10A 47525430976 1/1 | PASS_DEV_LIMITADO | Inspección visual host candidato |
| UX03 | U02 | Herramientas cerrado: tres destinos ocultos | W10A disclosure cerrado | PASS_DEV_LIMITADO | Tema claro/oscuro y contraste |
| UX04 | U02 | Herramientas abierto: tres accesos y estado accesible | W10A disclosure y semánticas; TalkBack no hablado | PASS_DEV_LIMITADO | Audición de TalkBack final |
| UX05 | U02 U07 | Buscar único en cabecera y ACL de resultados | W10A ruta y un acceso | PASS_DEV_LIMITADO | Abrir con fuente owner real |
| UX06 | U07 | Fijados fuera de cupo y 7 recientes con expandir | W10B dos chats, no >7 | PARCIAL | Ocho chats + fijados + Ver todos |
| UX07 | U07 | Un solo destino/foco sección o chat | Shell navegación/selección, no prueba específica | PARCIAL | Cambiar chat↔módulo sin dobles estados |
| UX08 | U07 | Workspace no disponible sin chat cacheado falso | Código fail-closed; caso negativo exacto no certificado | PARCIAL | Inyectar unavailable y revisar selección |
| UX09 | U05 | Inicio Radar sin fuente no informa calma falsa | W09 47524285698 cobertura PARCIAL | PASS_DEV_LIMITADO | Montaje en host cotidiano |
| UX10 | U05 | Cinco señales en Inicio → máximo cuatro | W09 seis fuentes y cap4 deduplicado | PASS_DEV_LIMITADO | Cotejo visual con datos admitidos |
| UX11 | U05 U11 pendiente | Chat Radar sin grant no filtra monto | W09 grants por owner | PASS_DEV_LIMITADO | Fuente real y lectura Chat final |
| UX12 | U05 U11 pendiente | Asunto revocado: sin snippet ni mutación | W09 Matter exacto, revoke; W11 foco | PASS_DEV_LIMITADO | G15 nuevo con foco y grants |
| UX13 | U03 | Gráfico exactamente M-6..M0..M+5 | W08 47470859516 16/16 (motor+Android) | PASS_DEV_LIMITADO | Vista final en host usuario |
| UX14 | U04 | M0 real asOf distinto de estimado | W08 distingue corte y cierre | PASS_DEV_LIMITADO | Etiquetas visibles en candidata |
| UX15 | U04 U06 | ARS y USD no sumados nominalmente | W08 separación de moneda | PASS_DEV_LIMITADO | Leyenda y tabla equivalentes |
| UX16 | U04 | Mes sin dato: hueco, no 0 fingido | W08 desconocido≠0 | PASS_DEV_LIMITADO | Hueco accesible en gráfica final |
| UX17 | U03 U08 propuesta | Expandir y volver sin mutación | W10H 47538287146 1/1 | PASS_DEV_LIMITADO | Rango/selección si U08 se aprueba |
| UX18 | U04 | Abrir M+4 muestra cuota, origen, certeza | W08 vista mensual; exacto M+4 no acreditado | PARCIAL | Tap M+4, fecha y fuente real |
| UX19 | U03 U04 | M+7/12/36 persisten fuera de ventana | W01 compromisos y W08 retención | PASS_DEV_LIMITADO | Detalle ampliado en host final |
| UX20 | U04 | Resumen cuentas bajo gráfico en móvil angosto | W08 Android 360dp/200% | PASS_DEV_LIMITADO | Screenshot G15 cuando se autorice |
| UX21 | U01 U03 U06 | 200%/TalkBack/48dp y tabla textual | W08/W10H/W11 200% y semánticas, TalkBack hablado no | PARCIAL | Audit real lector de pantalla |
| UX22 | U07 | IME no tapa composer/review | W11 47606666930, IME/split | PASS_DEV_LIMITADO | Teclado real host Chat-first |
| UX23 | U10 pendiente | Respuesta IA en curso y cambio de módulo | IA remota no habilitada, estado en vuelo no probado | NO_VERIFICADO | Simular turno latente sin pérdida de draft |
| UX24 | U10 pendiente | UNKNOWN al navegar: reconcile antes de Apply | W10/W11 receipts e idempotencia; no este caso físico | PARCIAL | Sandbox nuevo con UNKNOWN y sin reaplicar |
| UX25 | U07 | Rotación/split/>=840dp drawer/footer | W11 split, W10Q giro, X12 adaptable | PASS_DEV_LIMITADO | Footer y selección en dispositivo final |
| UX26 | D16 U07 | Cocina subsección, preview no consume | W05 47261633155; W10 recepción | PASS_DEV_LIMITADO | Vista final en SmartCompra |
| UX27 | U11 pendiente | Búsqueda revocada invalida snippet | S3 X08 CI43155126432 3/3; W09 ACL | PASS_DEV_LIMITADO | Owner real/grant en host candidato |
| UX28 | D11 U07 | Sin red/Groq funciona carga local | W01–W05 local; W11 sin Internet | PASS_DEV_LIMITADO | App unificada offline |
| UX29 | U06 | Cero visible y rojo sólo tramo negativo en cruce | W08 lógica, sin golden pixel/G15 | PARCIAL | Golden de dos cruces y accesibilidad |
| UX30 | U06 | Negativo previsto rojo + punteado + texto | W08 signo/certainty, falta TalkBack/pixel integrado | PARCIAL | Serie proyectada negativa con locución |

## Contraste puntual de pantallas y código
- Chat/landing: v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt @blob 50fb76df7e3b9ae26adbfaf82e580065b7a66c25 aún muestra botones de configuración de copias DEV antes del shell. NO es la landing final P00-D02, pero el binario está rotulado DEV instrumental.
- Drawer: v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt @blob 4e22f166e308d1d21c55dfedd1c6547862e92183; [W10A](FARO_S4_W10A_SHELL_HEADER_TOOLS_B7_20261205.md) CI47525430976 validó icono Buscar único + Herramientas contra antigua P06, por eso no reabrir como AUSENTE.
- Chat review y navegación: v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActiveChatScreen.kt @blob fe4c6f7ece0ff92593a233f2a290b60e19597d9e. IA LIVE no verificada, uso manual obligatorio.
- Inicio/Radar: v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt @blob 39bb754d3b83068f56feb1449f1f6c8844879c77, [W09](FARO_S4_W09_GLOBAL_RADAR_B7_FINAL_DEV_20261205.md) CI47524285698 prueba parcial/cap4/revocar. Sin raíz Radar.
- Finanzas: [W08](FARO_S4_W08_GLOBAL_B7_FINAL_DEV_20261204.md) CI47470859516 prueba lógica 12 meses + UI 200%/360dp, [W10H](FARO_S4_W10H_EXPANDED_FINANCE_GRAPH_B7_20261205.md) CI47538287146 prueba expansión y 48dp. No equivalen a capturas exactas de cruce rojo ni TalkBack hablado.
- Cocina: [W05](FARO_S4_W05_A3D_GLOBAL_AND_W05_CLOSED_DEV_B7_20261204.md) Android/SQL16, sin stock real; ubicada bajo SmartCompra. Objetivos/Asuntos con W02/W03 y W10. Buscar/Avisos/Actividad separación por owner en DEV.
- W11-A CI47606666930 4/4: proceso/IME/split/foreground/revocation sintéticos; [W11-B](FARO_S4_W11_B_PHYSICAL_INSTRUMENTATION_PREAUDIT_20261206.md) sigue NO_READY_B6. G15 tiene cobertura parcial; no re-Apply ni instalar instrumentación sobre APK66 actual.

## Estado y aceptación
PASS_DEV_LIMITADO significa **evidencia de partes relevantes** del escenario con binarios sintéticos/API35/historia JVM, nunca aprobación integral de la pantalla final. PARCIAL significa cláusulas importantes aún no probadas. NO_VERIFICADO no equivale a defecto. LISTO_REAL requiere recorridos humanos, diseño y accesibilidad demostrados en candidata segura. 0 defectos confirmados de UX productiva en este turno: la pantalla técnica W11 no se diseñó como producto final.

## B7 DOC_ONLY
30 IDs únicos, sin tests, XML, APK o captura nuevos. No código, permisos, G15, nube, Auto/Noche ni V2 productiva. Verificar guardia del checkpoint por SHA y writer remoto RELEASED.
