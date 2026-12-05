# W09-D · RED_FIX de longitud de regla en forecast de Cocina
Unidad S4_W09_D_W05_KITCHEN_RADAR_TYPED_DEV, revisión 0a5d3359112373c039e295714a93f143a652bb02. B7 todavía no está demostrado.
## B1 — Evidencia
API35 47483905577 ejecutó el caso auténtico. Pasaron Cocina real y los recibos/forecast (2 unidades), Inicio y cobertura parcial 1 de 6 (líneas 68–89); timeout en línea 90, texto de faltante no aparece. Guardia 47483905535 SUCCESS; no HTTP 429 ni fallo de compilación. El adaptador etiquetó el hecho con una regla de 81 caracteres; `FaroV5RadarReadCoordinator.valid` restringe `rule.length <= 80`, por lo que suprime el hecho conservando la cobertura parcial. Conteo literal comprobado, no subir el límite ni quitar la negativa. El caso no alcanzó todavía la revocación de ticket.
## B2 — Delta y reuso
Conservar lógica del forecast SQL16, formato, watcher, aislamiento, y una única explicación condicional. V4.4 L09/L10 aporta la distinción observación/condición, no un motivo para cambiar el contrato de señales de V5.
## B3 — Alternativas
Mismo patrón W09-A y semántica/legibilidad Compose ya revisada (https://developer.android.com/develop/ui/compose/accessibility). Acortar la regla sin eliminar horizonte, base o significado; descartar ampliar la cota, parsear UI, repetir observaciones o cambiar assertions para aceptar vacío.
## B4 — Exact1
Sólo `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenRadarRead.kt`. Redacción de menos de 80 caracteres, mismos filtros, exactos cálculo y fuente. CI idéntica por SHA, conservar receta auténtica y ausencia al revocar, verificando artefacto original. Sin cambios de workflow, ACL, owner, stock, pagos ni root.
## B5 — GO acotado
Corregir sólo el literal bajo checkpoint guardia y READY exact1 separado. Si el defecto cambia de categoría, leer logs y revalidar. V2/SQL16 productivos, H4 y ramas protegidas no tocados.
## B7 — RED_FIX
47483905577 FAILURE en aserción de señal; compilación y guardia no sustituyen el XML verde. Los workflows W05 históricos 47483905696, 47483905550, 47483905604 y 47483905562 se detuvieron en su preflight de otra unidad, antes de probar; no afirmar resultados funcionales. A/B/C mantienen certificados sus propios alcances.
