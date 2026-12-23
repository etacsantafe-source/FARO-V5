# M4C2 · RED_FIX navegación y tema exact3 — NO READY
22/12/2026 ART, HEAD 62e2997c3d5359ea9ce822e25a3fb514b4cbeeae, guardia 51207761451 SUCCESS y writer remoto RELEASED 4549. B6 6b7003a1a4d256c8622cbab9964486a9b234bc3f, code guard 51207570077 SUCCESS. Original CI 51207570377 FAILURE: build y JVM PASS, negative (sin fuente) PASS, supply 100/200 PASS; tres jobs rojos: read-only y handoff 100/200. No reintentar mismo SHA ni clasificar como infraestructura. Mantener evidencias.

## B1
Originales descargados y SHA-256 verificados: build 17610423142 dd126d300f0a0d170e41f7bd90f607c5cf090b132060c38689aef12e02449d12 (10 generación + 101 surface JVM PASS); negative 17612635766 4fd7b8338b4f197a802864b6d96246766a9903d4d5e3467ec36c28865b86f0b5 (5 PASS); supply 1.0 17610887855 8b70edb85bf5c3e20fbc6c265361316cb27eb295315ac4e5300ecc760b2a4cdf (2 PASS), 2.0 17612815083 cb978c5464937ed6e009e336c94c5c1b9ffcde9909d40dc89fa841eda8592687 (2 PASS). Read-only 17612590339 cee1a807fdfd9af7479a35e4424708e407f4ac18309e1a27ede91839f939a21c (3 PASS, h00 FAIL). Handoff 1.0 17611442699 93b43804a1bbae35ace8c25a5256ef24d3cf6e149a55d0dfa4c74933e59a5b40 y 2.0 17610988783 3817e0dee192be6ad446b4529c04ebd81c4e9fee799af322f7a795a128cf2ebc (h01/h02/h03 FAIL cada variante). Contar XML de la misma ejecución una vez, no duplicados de directorios. Total 123 PASS /7 FAIL, no B7 PASS. Logs exactos jobs 158174338365/158174338379/158174338275 y XML: siete timeouts en handoff línea 204, después de clicar CTA línea 203; no llega etiqueta smartcompra-cocina-supply. No es timeout de lectura SQL ni prueba de falta de fuente.
Históricos: N015 51207570529 oráculo exige recuento anterior (12,0,0,0 XML shell); W05-A2D1B 51207570082 exact8 ajeno, sin pruebas; W02 51207570169 y W03 51207570123 fallos en sus recorridos propios a 200% (awaitComposeText; no prueba de causa común). No certificar esos casos como PASS ni reabrir aquí; conservar para auditoría diferencial posterior. No se atribuyen a infraestructura sin evidencia.

## B2
FaroV5ShellNavigation.kt línea ~715: el NavEntry para cualquier destino ProductFirst excepto CHAT/INICIO/COCINA ejecuta FaroV5Theme, que resetea LocalFaroV5ProductVisual. FaroV5SurfaceHost.kt condiciona el nuevo SMART_COMPRA a ese local, aunque Activity y selectedSupply estén correctos: condición falsa dentro del wrapper y termina en unavailable. Explica el fracaso idéntico en los siete casos antes de consultar. Se corrige exclusivamente rama ProductFirst del host con condición s4NavigationMode && activity.packageName == ar.com.faro.alpha.productfirstdev + port + contexto exacto, y FaroV5PresentationTheme(productVisual=true) acotado al panel. No tocar ShellNavigation ni el tema histórico global. Mantener revocación y gesto destino, no extender grants.

## B3
No elevar timeout, no rerun mismo binario, no quitar aserciones. Alternativa modificar wrapper global (ruta fuera de alcance, afecta todos módulos): descartada. Montaje explícito del panel limitado a host y tema aprobado; test mantiene todos los oráculos y captura del árbol y pantalla antes de teardown para diagnóstico. Reusar procedimiento CI aislado y verificadores de identidad/SDK/foreground de la unidad; revalidar sólo delta. Referencias originales B3 exact7 conservadas.

## B4
Exact3, subconjunto autorizado de exact7 por respuesta humana previa:
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt`
- `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4KitchenM4C2SmartCompraAndroidTest.kt`
- `.github/workflows/faro-v5-product-first-cocina-m4c2-smartcompra-android.yml`
D0 sin código; READY separado después de guardia. Workflow selecciona h00 read-only y h01-h03 en 100/200; conserva artefactos y oráculos positivos. Retener 12 Android aprobados del SHA original (5 sin fuente +3 read-only +4 supply) salvo impacto demostrado; JVM surface dirigido por impacto del host y generación como control de proyección reutilizado. No reeditar pruebas anteriores ni bajar cobertura.

## B5
Adversarial: navegación directa sin contexto no monta, perfil READ/MENU y gesto propio intactos, foco/rotación/teardown revocan, no reemplaza otros destinos. Fuente inexistente, marker UNKNOWN y pin/receipt alterado siguen fail-closed. h02 debe probar misma raíz MENU actual tras cancelación y observar no cambios adicionales/recibos; h00 lectura aislada sin habilitar MENU; h01 100/200 oscuro/claro, salida y no datos; h03 alteración original. Verificar exactos siete casos faltantes, XML originales sin omitidos, pantallazos positivos y APK pair; preservar rojos originales. Sin pagos/stock/producción, Inicio/Finanzas y diseño congelados. No Work/Codex.

## B7 — RED_FIX
Fuente 6b7003a1a4d256c8622cbab9964486a9b234bc3f: RED_FIX mismo alcance (123/130 verificados; 7 fallos). No PASS. Prerrequisito para segundo B6: guardia de este D0, READY exact3, preflight, writer único, implementación y CI. M5/M6 abiertos.
