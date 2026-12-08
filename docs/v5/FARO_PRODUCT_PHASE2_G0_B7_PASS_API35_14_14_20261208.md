# FARO V5 · Fase 2 Producto Primero · G0 Host Chat-first aislado — B7 PASS DEV

Fecha: 2026-12-08 (Argentina). Unidad: `S4_PRODUCT_FIRST_F2_G0_ISOLATED_CHAT_HOST_DEV`.
**Cierre**: **G0_B7_PASS_DEV_SCOPED**. Aceptación G0 Android API35 **14/14**. Este cierre **NO** significa Chat P0-01 listo para usuario real, ni P0-02 Inicio/Finanzas disponibles, ni aceptación física G15.
HEAD funcional auditado: `fe2c6f1dda54d8cb7ca143d3ae2fa90e163f7cbf`.
Baseline previo a G0: `ac90338684423b1d714d99a9c8616efe58935088`. Permiso READY documental aprobado en `bcc0080d37e52009be18476437fe7b45914f2456`; B1–B5 documentados, guardia de permiso `48111992445` SUCCESS.

## B1 — Evidencia exacta de implementación y CI

### Historial diferencial, no repetido
- Primera implementación seis rutas: `6515d3072f1b220608c34d99a73dc05a7499d1ac`, guardia `48113007504` SUCCESS, compilación G0 fallida por `androidx.activity.compose.setContent` import no disponible en `:app` — documentado B7 RED_FIX en `docs/v5/FARO_PRODUCT_PHASE2_G0_B6_COMPILE_RED_FIX_B7_20261208.md`.
- Primer RED_FIX dos rutas: `6cf9aa81dbe3b91e5afe02c5134af9ec16e11260` (TextView de estado nativo, shell Compose tipado existente), guardia `48114538418` SUCCESS; CI `48114539014` intento 1 RATE_LIMIT Maven Central HTTP429, intento 2 compilación/manifest/certificado PASS + Android **13 PASS/1 FAIL** (G0-T04 asumió falsamente Chat ya seleccionado en raíz nueva). B7 RED_FIX documentado en `docs/v5/FARO_PRODUCT_PHASE2_G0_B7_ANDROID_13_14_UI_RED_FIX_20261208.md`, checkpoint `703521c3791233be9e71a14997a4086ec5ae7096` y guardia `48117485066` SUCCESS.
- RED_FIX final dos rutas exactas: `fe2c6f1dda54d8cb7ca143d3ae2fa90e163f7cbf`. Sólo cambios en `.github/workflows/faro-v5-product-first-g0-android.yml` y `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4G0ProductFirstHostAndroidTest.kt`: G0-T04 pulsa explícitamente `Crear una conversación nueva` en drawer, espera composer real, envía, recrea y coteja contenido persistido. El programa de producción DEV NO cambió en este RED_FIX.
- **Guardia de protocolo SHA final**: GitHub Actions `48117897378` **completed/SUCCESS**, con preflight READY parent y B1–B5. Workflow G0 `48117897806` **completed/SUCCESS**, misma `head_sha` exacta, intento 1.
- **Suite Android API35**: `S4G0ProductFirstHostAndroidTest` ejecutó exactamente 14 casos, sin skipped/errors/failures (enforcement job `Verify 14 exact original test cases` SUCCESS); salida del log `G0_PRODUCT_FIRST_API35_B7_SCOPED_PASS 14`. XML originales y pruebas de paquete disponibles como artifact **16194327100** `faro-product-first-g0-original-android-xml-and-manifest` de run `48117897806`. Fuente: https://github.com/etacsantafe-source/FARO-V5/actions/runs/48117897806 .
- Build `:app:assembleProductFirstDev`, `:app:assembleProductFirstDevAndroidTest`, `:app:connectedProductFirstDevAndroidTest` PASS. Step `Certify package, merged manifest, signer and exact SHA` PASS: package `ar.com.faro.alpha.productfirstdev`, único launcher `FaroV5ProductFirstDevActivity`, sin permisos de red ni receivers/providers/services, app+test con certificado matching, backup deshabilitado según XML, test source SHA exacto.
- No otros tests históricos se reclaman como G0 actuales; W09/W10/W11 conservan sus certificaciones previas. No se empleó Moto G15 ni SQLite reales.

## B2 — Comparación con V4.4 y reutilización

Se preservan principios V4.4 de Workspace durable, atomicidad de owner, WAL/lease, pointer y recuperación, sin copiar V4.4 ni tocar `main`. Reutiliza `FaroV5SurfaceHost.install`, `FaroV5ShellNavigation` y portadores canónicos de Workspace. El shell inicia Chat, menú de Herramientas, estado no disponible honesto para módulos aún no montados; no duplica ningún owner ni Action. Los componentes W10/W11 no se reescribieron.

## B3 — Alternativas y dependencias

Alternativa técnica elegida: variante de Android aislada `productFirstDev`, Activity independiente de launcher W11 y estado de carga `TextView` nativo, dejando el Compose ya certificado en `:surface`. Rechazados subclase del launcher técnico, Compose UI duplicada, activar Internet/IA, ruta Finance/Apply por defecto y auto-crear Chat sin gesto del usuario. Referencias oficiales registradas en `docs/v5/FARO_PRODUCT_PHASE2_G0_HOST_B1_B5_DESIGN_20261208.md` y delta de aislamiento de grants `docs/v5/FARO_PRODUCT_PHASE2_G0_SEARCH_GRANTS_SECURITY_DELTA_20261208.md`.

## B4 — Solución implementada y alcance

- Package ID separado y raíz `noBackupFilesDir/faro-product-first-dev-root`; una Activity exportada; V2 productive OFF.
- `FaroV5V2CoreDevAuthority.SearchMode.WORKSPACE_ONLY`: G0 acuña exclusivamente el grant Workspace; LEGACY_FEDERATED permanece para W11/V2 y sus usos anteriores. Las 14 pruebas incluyen conteos diferenciados y revocación.
- No `assistantTurnPort`, `reviewPort`, `applyRequestPort`, `homeReadPort` ni gráficas sintéticas; Chat local con selección/guardado real. No acceso Finance/Objetivos/Asuntos por abrir.
- Mantener UX Chat-first y módulos no montados explícitamente indisponibles; P0-01 UX final, Inicio/Radar y Finanzas aún requieren sus B1–B7 individuales.

## B5 — Auditoría adversarial final

Cobertura **G0-T01–T09 y G0-S01–S05**: package/identidad sin red, launcher directo sin botones técnicos, no cero financiero falso, persistencia tras creación explícita de Chat y recreación, revocación foreground, rechazo de symlink, exclusión de lease entre sesiones, aislamiento de identidad y un launcher, grant Workspace único, comportamiento legacy federado, ACL revocado no revivible, imposibilidad de seleccionar modo mediante Intent y ausencia de Apply/owners ajenos. Todos son PASS **DEV/API35** acotados al archivo JUnit original del run.
No se probaron device-transfer de backups, accesibilidad hablada real, usuario/persistencia previa G15 ni nuevas capacidades de IA/Finanzas. Estos límites NO se maquillan como PASS.

## B6 — Finalización funcional

Unit G0 implementada, compilada y aceptada en la CI dirigida. La corrección de la única falla funcional-test de 13/14 se limitó a test/CI; app de producto aislado sigue exactamente la candidata compilada en `6cf9aa81dbe3`. No se agregan rutas ni se habilita producción.

## B7 — Disposición y puertas finales

**Resultado**: `PASS_G0_ANDROID_API35_14_14_DEV`, no cierre S4 global ni G15. Autoridad solo para G0 agotada: cambiar `FARO_PROTOCOL_WORK_PERMIT.json` a **BLOCKED**, `paths: []` en commit DOC_ONLY separado, con `last_code_review` PASS apuntando a `fe2c6f1d` y a este B7 blob.
Próxima prioridad: P0-01 Chat experiencia de producto (desde preauditoría vigente), preparar READY específico de nuevas rutas sólo tras examen diferencial, no reeditar G0 y no repetir W09/W10/W11. P0-02 Inicio/Radar y P0-03/P0-04 Finanzas siguen NO_READY. G15 sin instalar candidato, W11 intacto y Finance Apply físico anterior INCONCLUSO. Sin APIs pagas, Auto/Noche, datos productivos ni programaciones.
