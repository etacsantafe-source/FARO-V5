# FARO V5 — B3C3C1C2 G1 inventario diferencial de escritores Android / raíz WAL

Fecha 2026-12-01. Rama work/s3-night-20261102. Base HEAD 95a8fe6e9b21a064267746f1c3b931a6a8f1b942.
**G1: PARTIAL / B5 NO-GO; DOCUMENTACIÓN SOLAMENTE. No se probó la ausencia de escritores Android externos o paralelos. Sin READY, B6, SQL16 ACTIVE, PRE/POST ni Apply.**

## B1 — evidencia concreta inspeccionada en la rama
- v5/app/src/main/AndroidManifest.xml blob 8596555bd6e11804af69da3d3cd1e3aa7454ef2c: Application default, BootstrapActivity exportada, InitializationProvider no exportado y metadato WorkManagerInitializer removido. La presencia de androidx.work como dependencia sigue siendo real; remover un initializer NO acredita cero servicios o receivers en manifiesto combinado.
- v5/app/src/v2CoreDev/AndroidManifest.xml blob 97a23a12983f1a6e9ac973a4b4948142d477c439: variant DEV local con provider/receiver/service/activity-alias tools:node=removeAll, actividad local exportada, sin INTERNET y otros permisos. No hay android:process explícito en este archivo. La comprobación de XML fuente NO sustituye el merged manifest final ni demuestra singleton process en Android.
- v5/app/src/s3IntegratedDev/AndroidManifest.xml blob e0442a8556d20be7ed4f619527d0c679b8b7a737: Application neutral, servicio/provider/receiver removidos y activity launcher propia, sin android:process explícito. Variante distinta, NO confundir su aislamiento histórico con garantía del actual owner de SQL16.
- v5/app/src/debug/AndroidManifest.xml blob af22ff7b2d4febf8f2294e78422be6cfb6c65836: varias Activities de certificación y un ContentProvider TEST exportado=false. No asumir que esta configuración sea intercambiable con V2 Core DEV ni S3 Integrated DEV.
- v5/app/build.gradle.kts blob 87f37526a95e986038018610ce2557ad3e323cc3: variantes separadas por applicationIdSuffix; dependencia de androidx.work.runtime y de los módulos reality, evidence, auxiliary, workspace, generation y maintenance. El aislamiento de paquetes de DEV es una barrera útil, NO un inventario de processes.
- v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt blob d13a367b23df0da2a345bf41f5cabc42631049ab: companion sharedGate = SingleProcessMaterialWriteGate() y openWithLease; única instancia gate compartida en esta autoridad; la evidencia sólo cubre su proceso.
- v5/app/src/main/kotlin/ar/com/faro/v5/app/FaroV5ActiveGenerationGraphOwner.kt blob d690f6ea59c6f94ad5c3e9dd966542b43994ad73: opener del graph activo con verificación de selected pointer; hay caminos internos separados de host certificado.
- v5/app/src/main/kotlin/ar/com/faro/v5/app/FaroV5MaintenanceRuntime.kt blob a39960af29569edbafc6a8d3ebd34c18d5b724bb: quiescence y runtime de restauración/switch/export; tiene rutas capaces de escribir journals y fases. No mezclar con lector inerte.
- v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt blob 576f731a3bf3dbd0c84f1c9a147382be6556fb53: múltiples DEV sessions Reality/Workspace/Evidence/Auxiliary, leases via finance9-dev-root.lock y FileChannel.open con CREATE/WRITE, más lector SQLite SQL16 bajo INTENT/receipt de OTRO owner. No invocar esos openers desde owner Maintenance observador.
- v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W05ManualPurchaseDevApplyHost.kt blob 76d9ee0fdecb4a3f254b1669895d033ee62198c8: Review/Apply expresamente confirmado usa gate.withMaterialWrite y graph host; es escritor legítimo DEV en otro canal y NO prueba ausencia de otros hosts.
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt blob 882abeb39bc68534d05e330ade891aeb587e0c10: SDS/fileKey, FileLock owner único y readers J1/SQL15/SQL14. Su lease no obliga a escritores arbitrarios a cooperar.
- B7 C1C1C1 acotado: docs/v5/FARO_S4_W05_A3_B3C3C1C1C1_MULTIWRITER_QUIESCENCE_B7_PASS_XML7_20261201.md blob 45ff015b9e04a73ee201e397c5af270894c3f7d4, guard del checkpoint 46725469339 SUCCESS; 7/7 test-only no habilita runtime.

## B2 — V4.4 y reuse
V4.4 carece de una prueba multiwriter física equivalente. Reutilizar los manifiestos variantes, graph, owner único y SingleProcessMaterialWriteGate ya existentes; NO crear segundo coordinator/lock, NO reaplicar pruebas B7. La diferencia relevante es la cobertura: G1 requiere procesos y canales de escritura REALES, no unos 10 subprocess de laboratorio.

## B3 — contrastes y alternativas
SQLite WAL https://www.sqlite.org/wal.html exige coordinación con sidecars; su modo read-only puede crear/usar WAL-index. SQLite isolation https://www.sqlite.org/isolation.html cubre snapshots por conexión, no la frontera de 10 bases. SQLite ATTACH https://www.sqlite.org/lang_attach.html no asegura atomicidad multi-DB bajo WAL. Opciones:
A. Dar por suficiente SingleProcessMaterialWriteGate: DESCARTAR como prueba interprocess.
B. Basarse en XML fuente de manifests: DESCARTAR; falta manifiesto fusionado de la build exacta.
C. Auditar merge manifest + entradas reales de cada flavour, rutas de FileLock, sesiones y owners, y probar rechazo al superponer un lease: ADAPTAR como entrada G1 DEV. El test Android de aislamiento puede requerir Actions API35; G15 físico sigue NOT_RUN.
D. Permitir reader SQL16 bajo owner mientras otros hosts usan graph: DESCARTAR hasta verificación de release/fail closed de todos los openers.

## B4 — contrato exacto para resolver G1
- Registrar MANIFEST MERGE REAL para V2 Core DEV y la variante aislada que monte SQL16, incluido android:process, services, providers, receivers y android:exported, con SHAs/artefactos de CI. No extrapolar desde otras variantes.
- Inventario exhaustivo por código de los cinco SQLite owners: reality, evidence comercial, evidence web, auxiliary, workspace; cada constructor/openExisting/write/close, canales indirectos a graph y workflows/proveedores de Android. Diferenciar code path compilado vs test/debug only.
- Probar que el FileLock real finance9-dev-root.lock y write gate impiden a sesiones cooperativas abrir/escribir DURANTE observación Maintenance; fallar cerrado con lock extranjero, gate revocado, pointer ABA y proceso nuevo. No otorgar grant, writer adicional ni CREATE a observador.
- Documentar cualquier ruta non-cooperating writer o component en proceso secundario. Sin prueba de cierre sobre el conjunto G1 no puede pasar de PARTIAL.
- Sólo con matriz completa y CI exacta de Android/JVM, reauditar G2–G5. La autorización de próxima B6 debe ser independiente y por rutas exactas.

## B5 — auditoría previa y disposición
**NO-GO.** Hay componentes legítimos que escriben DB/journal y un gate exclusivamente de proceso; el XML fuente no acredita ausencia real de otros procesos ni de todas las rutas de escritura. Afirmar G1 PASS con este inventario parcial sería inseguro. Este turno sólo añadió evidencia documental; no se tocó código, no se emitió permiso READY, no se hizo Android CI ni instalación G15. PRE/POST, C4J1, D2B1, SQL16 ACTIVE, V2 productiva, pagos, stock y Auto/Noche siguen OFF; main/V4.4 intactos.
