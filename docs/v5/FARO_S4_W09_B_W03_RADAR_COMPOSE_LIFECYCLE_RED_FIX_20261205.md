# W09-B · Android Radar RED_FIX: presentación y cierre de Compose
Unidad S4_W09_B_W03_RADAR_FOREGROUND_SURFACES_DEV, SHA 685ccff588536f8115c9cccbf4b32ade7f533381. No permiso funcional global.

## B1 — Evidencia
API35 47479789553 compiló y ejecutó Instrumentation. Caída del proceso W03 al destruir Activity: ArrayIndexOutOfBoundsException en SlotWriter.moveSlotGapTo, CompositionImpl.dispose, LifecycleRegistry.backwardPass. El stack no permite confirmar la primera causa ni que se alcanzara la última aserción. No atribuir al teléfono real ni contar PASS. Guardia 47479789573 SUCCESS. En primer intento 47478579078 el caso verificó Asuntos e Inicio, pero tenía selector Chat inexistente; ese selector ya fue corregido. No confundir ambos fallos. X09 47478579071 intento 2, en SHA previo de este paquete, presentó otro problema Compose de acceso a SnapshotStateObserver desde hilos distintos; no hay equivalencia demostrada. Integración S3 sigue abierta.

## B2 — Delta y conservación
W09-A conserva hechos y autoridad; W09-B conserva consulta real en owner W03, cierre de nonce, supresión ante foreground/puntero, cap y cobertura. No tocar W03 owner, firma, persistencia, permiso DOM ni navegación FARO. V4.4 no aporta un mecanismo reutilizable para el ciclo de vida de Compose de V5; conservar la experiencia contextual sin nueva raíz.

## B3 — Hipótesis y alternativas
ADAPTAR ciclo de vida de DisposableEffect y rememberUpdatedState descrito en Android Developers https://developer.android.com/develop/ui/compose/side-effects . Reducir a una sola composición de Chat y hacer onDispose sólo cerrar el lease, sin escribir estado Compose ni retirar una segunda ventana mientras se desmonta. Android se volverá a probar para falsar esta hipótesis; no se afirma que AlertDialog por sí solo causó la excepción. Evitar subir todo Compose, bajar assertions, quitar prueba de pausa o ampliar esperas sin evidencia. Mantener la fecha/evidencia en una sección inline acotada, con borrado y control de cierre explícitos.

## B4 — Alcance exacto
- `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5RadarPanels.kt`
- `v5/app/src/w03AndroidTest/kotlin/ar/com/faro/v5/app/S4W03MattersAndroidTest.kt`
En ambos montajes, cerrar consulta de manera idempotente sin mutar estado del árbol desde onDispose. El observer de pausa cierra el lease mientras sigue attached y la entrega al árbol está condicionada por el handle vigente y RESUMED. Mantener tests y añadir marcas de fase inocuas (sin contenido de usuario) para conocer qué parte llega a ejecutarse. No ampliar la modificación fuera de presentación y prueba.

## B5 — GO acotado
GO sólo tras guardia y permiso exact2 separados. Retener: Asuntos real, Inicio cobertura parcial, Chat y referencia de fuente real, pausa/vuelta sin texto, teardown y XML original. Si falla de nuevo esta hipótesis, separar evidencia de runtime/runner de fallo de producto antes de tocar dependencias. W10/W11 pendientes; H4 separado; todo efecto productivo OFF.

## B7 — RED_FIX observado
47479789553 FAILURE en API35. B7 W09-B no demostrado; el permiso se bloquea antes de emitir un nuevo READY. W09-A y W01 no se reabren.
