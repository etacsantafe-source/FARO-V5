# FARO V5 Finanzas M3A D25 visual — B6 publicado, WAIT_CI

Unidad S4_PRODUCT_FIRST_FINANCE_M3A_D25_VISUAL_DEV. Entrada READY 8253b701eff51ca1a8ba5bf050800510b834d8e0, guardia 49451197823 SUCCESS incluyendo 14 autopruebas, rango B1–B7 y preflight exacto. Preauditoría dd1c240e016768f4e63a26bc7ed54e990316f3b9 guardia 49450954590 SUCCESS. Autorización humana exact4 recibida. Inicio congelado.

## B6
Código a824f98262ce7e9dad7012df96a6b69b5539d714 parent READY exacto, FARO-UNIT en mensaje, cuatro rutas verificadas por diff remoto y ambos preflights CI:
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceReadView.kt
- v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceD25Presentation.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4FinanceM3AD25VisualAndroidTest.kt
- .github/workflows/faro-v5-finance-m3a-d25-visual-android.yml
Composición nativa D25 en FinanceReadView y helper de presentación. Cabecera Ir a con anclas sin transferencia de foco; saldos iguales, 30 días sin curva inventada, atención global desconocida; secciones Movimientos/Cuentas/Plan, análisis anual por cuenta. Fuente ampliada apila tarjetas. Controles Review existentes se montan una vez en secciones, no se altera su implementación ni sus condiciones de oferta. Todos los métodos desde onAttachedToWindow en adelante son idénticos al blob certificado previo; sólo cambia init. No hay cambios en Activity, SurfaceHost, owner, fixture, SQL16, grants, Apply, permisos de app ni Inicio. Datos globales/diarios/alertas sin fuente siguen No disponible. La muestra crítica es únicamente del renderer aislado no montado, no dato live. Navegación contextual Chat, estados de primera cuenta y recorridos detallados pendientes de unidades posteriores. M3A no es cierre visual íntegro M3.
Writer B6 RELEASED 4120 antes de CI. No compilación local certificada ni capturas Android nuevas todavía.

## CI y criterios de auditoría
- Guardia código 49455198294 en ejecución al publicar este registro.
- Android API35 49455198360, jobs 152238353513 (font 1.0) y 152238353910 (font 2.0), preflight exacto SUCCESS ambos; build/ejecución pendientes. 9 casos D25 cada escala, P003A 2 y P003B 2 adicionales a 200%: objetivo 22 ejecuciones, no PASS declarado. 20 PNG host (10 por escala), XML originales, hashes, APK/fixture y modo offline. El caso de contraste crítico es aislado; los demás sobre host real. Variantes Review y obligaciones cuyos fixtures no se empaquetan: NOT_RUN, sin extender fixture.
- Otros workflows disparados por path: 49455198214 P0-A, 49455198306 P0-B, 49455198179 UX02-R1 skipped (unidad distinta); 49455198232 S3 Home notice directed en ejecución al consultar, sin cambios a Home. Registrar disposición final real.
- Auditar originales, contraste, reflujo, scroll, estados/leyendas, real orden D25; no declarar equivalencia exacta con maqueta original. Si falla, STOP y B7 RED_FIX de misma unidad según gate; si pasa, B7 scoped DEV después de revisión visual. Sin G15 físico, producción, W11, Auto/Noche ni main.

## Continuidad
Permiso consumido BLOCKED paths []; B6 IMPLEMENTED_WAIT_CI, B7 PENDING_FINAL_AUDIT. Se conserva última revisión B7 PASS de D01 M4.1A hasta nueva disposición M3A; no abrir otra unidad. Writer release esperado 4121, verificar contra HEAD. Próxima acción: comprobar guardia y CI del SHA exacto, recuperar evidencias originales y auditar; no repetir código ni autorizar quinta ruta. M1/M2 cerrados; Inicio congelado; M4/M5/M6 pendientes. Contrato futuro Inicio sin nuevos grants.
