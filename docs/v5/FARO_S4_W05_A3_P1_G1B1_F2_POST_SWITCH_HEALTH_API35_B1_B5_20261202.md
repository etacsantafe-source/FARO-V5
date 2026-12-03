# FARO V5 · G1B1 · health F2 post-switch aislado
Unidad `S4_W05_A3_P1_G1B1_F2_POST_SWITCH_READ_HEALTH_LEASE_API35_DEV`; base `bcedbeef3cbc0660d7674d064bc1b43a0f96594a`; requiere B7 selector Core.
## B1 — delta verificado
El factory canonical del post-switch F2 tiene dos callers: inspector interno de mantenimiento DEV/dormant (sin participación en V1 startup ni publicación de pointer) y test Android aislado. Hoy abre cinco SQLite sobre WAL bajo gate, pero sin root lease y con cierre graph.close legado. La clase inyectable de pruebas no representa un root runtime. El fixture Android conserva WAL comprometido generado antes de inspección; no demuestra exclusión de writers no cooperantes.
## B2 — reuso
Mismo FileDevRootLease y StoreCloseUnverified normalizado del selector Core; conservar pointer, journal, V2_ACTIVE_ENABLED false y fixture F2. V4.4 no aporta equivalente. Reutilizar workflow ADB API35 F2 de repositorio, sin repetir certificaciones de componentes ajenos.
## B3 — solución
Canonical explicita root y gate concreto. Tomar lease antes de I/O/health, no dentro de READ, y nunca reabrir si otro dueño lo conserva. Cerrar los cinco owners verificadamente antes de devolver Verified, volver a comprobar root/pointer/journal tras close, retener ante cierre incierto tipado/suprimido o identidad física dudosa. Preservar retorno BLOCKED sin publicar eventos ni modificar fences, journal o MaterialWriteAdmission. Inyectables no cambian política y shipping no se habilita.
## B4 — exact4 y CI
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/FaroV5V2RecoveryRuntimeHealthOwner.kt`
- `v5/app/src/main/kotlin/ar/com/faro/v5/app/FaroV5MaintenanceRuntime.kt`
- `v5/app/src/androidTest/kotlin/ar/com/faro/v5/app/FaroV5F2IsolatedActivationRecoveryInstrumentationTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-f2-health-lease-api35.yml`
Java21 JVM 14 (3 exclusión + 11 recuperación previa) y API35 emulator Android 6 (5 previas + 1: otro gate con lease propio bloquea canonical; después de cierre, read-only Verified; pin, journal y writer admission permanecen iguales). XML originales de ambos y evidencia de versión API35 (adb). No instalar físicamente ni afirmar cobertura de más variantes o no cooperantes.
## B5 — GO condicional
Scope exact4 tras guardia y READY separado, sin tocar los modos shipping, SQL16 ACTIVE, V2 productiva, pagos, stock real, Apply o Auto/Noche. Android F2 aislado no cierra G1B global; no inicia G2–G5.
