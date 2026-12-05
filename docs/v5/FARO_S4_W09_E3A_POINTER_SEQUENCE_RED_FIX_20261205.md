# W09 E3A · RED_FIX de secuencia obsoleta (sin divulgar ruta)
Unidad S4_W09_E3A_SQL16_FINANCE_OWNER_READ_DEV. No amplía scope.

## B7 — RED_FIX
Código 1332ae07935ed7df0b3dfa202b6baf3708d48570, guardia 47496544013 SUCCESS. CI 47496545144 compiló y ejecutó ambos casos en Linux/JDK21. Original 15923225829, ZIP 0f4a1a71b9476d8dbcd941855a7cf4e5f6a2a6bb6450452a1429112d563dbf0f, XML 0877774c1cb3ac79ad59cfd96e38d07a706b3b1c6252f62d9e070f053eb2879a. La proyección 500→375 desde el WAL exclusivo pasó sin mutar originales. Caso adversarial falla en la última rama, línea 3872: para misma generación y nueva secuencia se abre la ruta del registro solicitado antes de identificar la discrepancia; fuga NoSuchFileException en vez de denegación limpia. Revocación/expiración previas se alcanzaron sin fallo. No declarar B7.

## B1 — Evidencia exacta
La lectura de puntero completo autenticado y la comparación antes de montar evitan elegir tablas por la secuencia solicitada. El fallo no es red ni compilación. No cambiar SQL, ancho de datos, identidad ni POSIX.

## B2 — Reuso
Usar el mismo lease vivo y el mismo MaterialWriteGate de FileSql16DevRootLeaseOwner. Mantener withPinnedHouseholdCustody, requireFresh y SQLite readonly; no basar acceso en el nuevo precheck solo, ni convertir Kitchen en Finance. El gate es reentrante según el uso existente de la custodia.

## B3 — Alternativas
Rechazar antes de resolver rutas del pin cuando full pointer difiere es preferible a capturar IOException genérica: conserva alertas/quarantine reales bajo archivos potencialmente dañados. Referencias SQLite WAL y Android app sandbox de B5 E3A sin delta; no modificar esquemas ni sidecars. Tipado nulo para secuencia no seleccionada; fallo existente para pérdida de lease durante custodia no se silencia.

## B4 — Rutas exactas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt

Prevalidar puntero completo bajo gate/OS lease antes de entrar a withPinnedHouseholdCustody, revalidar allí como antes; si la secuencia observada difiere, retornar null. Mantener prueba positiva WAL, negativa de misma generación/otra secuencia sin receipt/stock, referencias y TTL. Workflow existente ya permite RED_FIX exact2 con igualdad literal; no tocarlo. CI del SHA nuevo y ambos XML casos.

## B5 — Puerta
GO para corregir exact2 tras guardia y READY separado; prohibido esconder fallos del lease o ampliar la autoridad de Finance. No B7 hasta los dos casos verificados. W09 global/W10/W11 pendientes.
