# Chat M4A RED_FIX2 — reapertura de Herramientas y Activity desplazable
Base b633504ca1bfc65746d38a00742875c3411bb3cb guard 51504122764 SUCCESS. Fuente 68cfcc6fee03d3cc48ea77540b90c04cc8a15133 CI 51504100258 FAILURE.
## B1
Conservar autorización exact9, Workspace-only, ningún grant de otros owners.
## B2
JVM 6/6 PASS XML 17734274313 sha256 280294b1cb78735d39d06f3ee00b03a2b82a0daf9ebf730d7c4c9e3a0aca8b19. 100 NOT_RUN por preflight HOME com.google.android.googlesdksetup/.DefaultActivity; ZIP 17734678979 sha256 d26e42a718b244f7414968681a0388ac6262c54e7dfd5cfcafde0d3b3b71c579. 200 XML FAIL ZIP 17735557848 sha256 41fff89b74c7176137c94909c278f296f2fea7f1fd6c694a66a5c5af804ed2e9: a02 línea127, segunda apertura Herramientas línea53 tras cerrar/abrir; se alcanzó captura a02-authorized y revocación read(first)==null. El helper vuelve a pulsar Herramientas aunque grupo permanezca expandido, colapsando Actividad. Captura 200 muestra header duplicado y timestamp recortado por layout fijos; no aceptar UI recortada como cómoda.
## B3
Helper abre Herramientas sólo si Actividad no está disponible, usar semánticas reales. En ProductFirst explicit Activity, una LazyColumn con consulta, cobertura, resumen y filas desplazables juntos, eliminar título duplicado (cabecera shell permanece); conservar pantalla legacy, permiso explícito y null/epoch. Helper inspect scrollToNode exclusivamente dentro lista Activity si necesario, sin reducir aserciones o plazos. Infra HOME 100 mantener guard, reintento por nuevo SHA; ningún bypass.
## B4
Exact3 del exact9 autorizado:
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ActivitySurface.kt
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4ChatD13M4AWorkspaceActivityAndroidTest.kt
- .github/workflows/faro-v5-product-first-chat-d13-m4a-workspace-activity-android.yml
## B5
Dos casos Android pendientes, seis JVM afectadas por ruta de Surface; mismos casos/exigencias, comprobar íntegra navegación, revocación y cobertura. Originales rojos conservados.
## B7
RED_FIX 68cfcc6fee03d3cc48ea77540b90c04cc8a15133; 6 JVM PASS, 1 Android FAIL, 1 NOT_RUN infra. B7 global pendiente.
