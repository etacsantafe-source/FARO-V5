# FARO V5 Finanzas M3A — D25 materialización visual DEV · propuesta exact4 · NO READY

Fecha local 14/12/2026. Unidad S4_PRODUCT_FIRST_FINANCE_M3A_D25_VISUAL_DEV. Base ba70e83210fde2fdfdb27b1e3a28103a688ab8a0; guardia M2 49450386569 SUCCESS verificada; permiso BLOCKED sin rutas; writer entrada RELEASED 4117. Clasificación propuesta R1 visual estricta; cualquier cambio de autoridad, datos, operaciones o ciclo de vida es R2/R3 fuera de alcance. M1/M2 cerrados para referencia reconstruida aprobada, no original recuperado. Este documento no autoriza código. Inicio permanece congelado.

## B1 — Evidencia
ZIP aprobado docs/v5/ux/finance/D25_M1_APPROVED_20261214/FARO_FINANZAS_M1_CANDIDATO.zip blob 9a81bd0b0fc15f2712a5506609a66213267d2a7f, SHA256 03b1ee921cd4e8aa9c91783ec1a0d68986513a244607233a46070e1a16f627d3 comprobado local. Revisados D24, D25, LEEME y captura oscura; D25 exige cabecera compacta, gráfico despejado, revisión sin duplicación, reflujo 200%. D24 conserva tres secciones, Chat contextual, 30 días, procedencia, distinción crédito/patrimonio. Las herramientas de escenario HTML son sólo del boceto, no de la app.
- FinanceReadView blob d9442802fa921a4fe64d104ea3400ae3df47e006: ScrollView nativo, consulta explícita ARS/USD, resultado W08 por cuenta, 12 meses, seis detalles por ventana, obligación atribuible y cinco controles Review. Intento vigente 30s, revocación y redacción, sin datos antes de gesto.
- Activity blob a8fb2febd2b04920dd80105d73bf63bd6b271859: factory sólo cuando fixture ofrecido; revoca al perder foco, salir o pausar. SurfaceHost blob 9a9bd84c950c758a52560793ee632a62182ec596 monta AndroidView en Finanzas. Ambos quedan intactos.
- SyntheticRead blob 3c15c39b4c5aa9c3364d843f5067322463d9563e: roots separados read, obligation, budget, account, expense, income, transfer. No reutilizar recibos ni mezclar perfiles.
- UX02-R1 B7 5171085928033e35e37098ed4581da5cbc18898c, CI 48921738545 F01–F08 y P003A 2/2. P003B fc431547277bd88cc1357be46bba1d9125aa5cf1 ventanas extendidas. No repetir certificaciones independientes no afectadas.

## B2 — Delta contra D24/D25
| Recorrido | Existente | M3A visual | Pendiente posterior |
|---|---|---|---|
| Portada | lectura cuenta explícita | cabecera Finanzas, Ir a, tarjeta saldo total y dinero libre con misma jerarquía | agregado canónico y ventana 30 días M4 |
| Evolución | gráfico mensual W08 | contenedor 30 días sin curva inventada; análisis anual real accesible y etiqueta distinta | serie diaria, selección y capas reales M4 |
| Atención | estados de consulta y controles Review | área visible sin duplicación, no declarar ausencia de críticos si desconocido | resumen crítico transversal canónico M4 |
| Cuentas | consultas ARS/USD, alta exacta si ofrecida | sección nativa con controles existentes; distribución no disponible | distribución, reservas, crédito y detalle real M4 |
| Movimientos | controles exactos gasto/ingreso/transferencia si ofrecidos | sección nativa y estado de historial desconocido; conservar Review | historial, filtros, categorías, detalle real M4 |
| Plan | presupuesto, ventanas y obligación si ofrecida | sección nativa, acceso al detalle existente | calendario global, deuda/reserva/pagos M4 |
| Chat y primera cuenta | navegación global, alta exacta DEV | presentar alternativas existentes sin afirmar vacío real | contexto primer mensaje y estado de primera cuenta M4 |
Los estados críticos, carga y revocación existentes deben quedar visibles; no esconder Review en paneles plegables. No usar saldo de cuenta como saldo total ni cierre mensual como dinero libre. No simular curva diaria a partir de meses. Si no hay fuente, texto accesible «No disponible»; no cero, no etiqueta «Registrado» sobre dato inexistente. No declarar sección sin cuentas por falta de lectura.
## B3 — Reutilización proporcional
Reutilizar UI nativa montada, paleta D25, W08 anual y controles existentes; separar presentación simple en clase auxiliar del mismo source set. No introducir otro motor ni dependencia. El test de referencia visual puede montar sólo presentación con datos de prueba explícitos, fuera del host de autoridad, sin hook de inyección en Activity ni fixture alternativo de producción. Capturas del host real son obligatorias, diferenciadas de las del renderer aislado. No es necesario reabrir V4.4 ni investigar frameworks.
## B4 — Alcance literal propuesto
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceD25Presentation.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4FinanceM3AD25VisualAndroidTest.kt
- .github/workflows/faro-v5-finance-m3a-d25-visual-android.yml
Primera unidad coherente: portada y estructura de las tres secciones dentro de FinanceReadView, acceso interno por anclas/controles visibles, preservando el único host. No modificar Activity, SurfaceHost, Inicio, owners, assets, SQL16, permisos, Apply ni controles Review. Navegación «Ir a» sólo a secciones realmente montadas; Chat contextual, paneles completos y otras conexiones ausentes se registran pendientes; no botones engañosos. La única navegación Chat global ya existente permanece intacta. No crear acceso global alternativo. Si la implementación exige quinta ruta o cambia un contrato, STOP y autorización nueva. Mantener identidad de tags, foco, caducidad, consulta y revalidación. El workflow nuevo sólo se activa con FARO-UNIT de esta unidad y verifica exact4 en parent READY; sin modificar el workflow UX02 anterior.
## B5 — Casos y STOP
V01 host real API35 claro/oscuro fuente100/200: orden cabecera, saldos, gráfico, atención, secciones, acceso Ir a y targets 48dp, reflujo sin recorte ni importe oculto.
V02 no autolectura, sin total inventado; desconocido y ausencia de datos diferenciados, 30 días no representados por curva mensual.
V03 gesto ARS/USD, mismos valores y 12 puntos W08, no mezclar moneda; análisis anual separado; ventanas existentes y detalle obligación si ofrecido sin ampliar permiso.
V04 regreso y revocación: redacción, sin reconsulta espontánea; expiración y error conservados; foco/actividad no modificados.
V05 controles Review mantienen instancias, acciones y avisos; no Apply en pruebas visuales; verificar variantes ofrecidas únicamente con fixtures certificados, si ausentes declarar NOT_RUN.
V06 presentación aislada claramente sintética con estado crítico, saldos apilados a 200%, texto persistente y alternativa de navegación; no certificar fuente real por renderer.
V07 evidencia PNG originales de host a 100/200 en ambos temas y viewport 1080x2340@480, fuente y tema comprobados, scroll de las secciones, comparar contra referencia, contrastes medidos y límites; XML originales, APK hash, fuente SHA, paquete offline sin INTERNET.
V08 regresiones afectadas F01/F02/F04/F05/F06/F07/F08 y P003A/P003B según impacto; F03 se sustituye por oráculo explícito de jerarquía D25 y preservación anual dentro de análisis, no borrar evidencia histórica ni reducir cobertura de ventana. Revisar workflows impactados. No certificar pruebas omitidas.
STOP ante cambio de contrato, datos inventados, control perdido, guardia roja o scope no autorizado. No certificar M3 completo: M3A estructura/portada; detalles de recorridos y brechas visuales se revisan contra capturas antes de cerrar M3; M4 requiere autorización propia. Sin G15, W11, main, V4.4, producción, Auto/Noche, API paga.
## Estado
D0, preauditoría propuesta; B6/B7 NOT_RUN. Permiso permanece BLOCKED y paths []; ninguna programación autorizada. Guardia de este checkpoint pendiente. Writer release esperado 4118; verificar remoto. Próximo: autorización humana literal exact4, guardia verde, READY documental separado; después código y CI. Contrato de salida a Inicio sigue pendiente M4/M6, no concede grants.
