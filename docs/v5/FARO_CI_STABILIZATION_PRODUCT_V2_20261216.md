# FARO V5 — Estabilización CI para producto V2
16/12/2026. Decisión humana «Ok. Deja todo durable y continuamos». Complemento obligatorio de FARO_CI_RESILIENCE_V1_20261215.md y entrega por módulos V2. Sin permiso funcional nuevo, sin cambio de guardia, CAS ni STOP.
## Clasificación basada en evidencia
HTTP429 Maven: resolución de tercero. Android 49835118500 intentos 1/2: APK, fixtures, UTP offline OK; ANR NexusLauncher previo a instrumentación, cuatro timeouts por intento antes de gestos/oráculos. Preflight insuficiente. Ver FARO_FINANCE_D25_JOURNEYS_LAUNCHER_RED_FIX_20261216.md. No afirmar caída general GitHub ni ausencia de defectos de producto. Verificadores XML históricos y READY no consumido: errores propios, no rebajar controles.
## Reglas permanentes
1. Separar resultado de infraestructura, build, instrumentación y auditoría. Clasificar por originales/logs; UNKNOWN/STOP si ambiguo. Conservar FAIL y NOT_RUN.
2. Preflight emulador descartable antes de instrumentación: API, boot, ADB, awake, keyguard, foco real, sin ANR/diálogo interceptando input, offline de app, escala/tema. Evidencia antes/después. Recuperación focalizada acotada, máximo tres comprobaciones/intentos por etapa conforme V1. Si no recupera, BLOCKED_INFRA antes de pruebas. No retry automático de assertions, crashes de app o fallos ambiguos; no alargar timeout para ocultar fallos.
3. Objetivo build una vez por SHA/variante y manifest inmutable de APK app/test y fixtures con hashes, identidad, procedencia, entorno. Separar build e instrumentación; reusar mismos bytes en reintentos de entorno sin recompilar. Caché coherente y UTP offline. Preservar XML originales, PNG, logs, permisos, negativas. Separación de jobs aún pendiente de implementación técnica.
4. Regresión por impacto/riesgo: conservar certificados no afectados. Inventariar dependencias/triggers antes de modificarlos; no suprimir pruebas relevantes para lograr verde. Mejoras transversales con unidad literal autorizada, READY y B7. No migración masiva sin auditoría.
5. Checkpoint WAIT_CI consume READY: BLOCKED sin rutas y B7 pendiente, mantener último B7 real hasta PASS/RED_FIX. Writer RELEASED durante CI. No otro código sin disposición previa y guardia.
## Entrega
A inmediata: workflow D25 launcher RED_FIX exact1 ya autorizado, preservar 28 casos/24 PNG, Kotlin, tests, grants, Inicio y workflows históricos intactos. B7 sólo con evidencia nueva.
B siguiente: preauditar unidad transversal mínima separación build/runner y triggers históricos por impacto; alcance literal y autorización antes de código. Aplicar a módulos restantes sin frenar por documentación rutinaria. Continuar M4C y M5/M6 Finanzas según protocolo.
C Cocina, Agenda, Compras y restantes; Inicio último/congelado. No núcleo, main, V4.4, G15, W11, producción, Auto/Noche ni APIs pagas.
Estado documental aprobado; implementación transversal pendiente. No nuevas pruebas certificadas.
