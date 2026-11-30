# FARO V5 — W05 A3A1C4J2 S1B0 · B7 PASS de caracterización del CAS LEGADO

Fecha local 2026-11-29. Rama work/s3-night-20261102. Unidad S4_W05_A3A1C4J2S1B0_LEGACY_FULL_POINTER_CAS_CHARACTERIZATION_DEV.
**B7 PASS EXCLUSIVAMENTE DE CARACTERIZACIÓN DEV.** Las pruebas confirman DOS debilidades actuales del CAS legacy: (1) se admite una solicitud stale después de ABA con la misma generación ID y diferente secuencia; (2) el FileLock root exclusivo NO restringe un escritor de puntero que no observa ese lock. **NO se certifica que el CAS sea seguro, ni que S1B global esté completo.** S1B real B5 NO-GO; SQL16 ACTIVE, Apply, material writes, rollback, pagos, stock real, V2 productiva y Auto/Noche OFF. G15 NOT_RUN.

## B7 — evidencia independiente comprobada

1. Predecesor S1A B7 PASS XML 56/56, CI 46331469346, cierre \`1c2e2a22a2db63011337d08bf7d9c29bdc4c5e6e\` con guard final 46331755427 SUCCESS; writer RELEASED epoch2420, permiso consumido. No repetir.
2. Auditoría global S1B B1–B5: \`docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B_EXACT_CAS_ROOT_OWNER_B1_B5_20261129.md\` blob 3640107e976d9ea62f46ad76904752f28cee44a8, explícito **NO-GO** para CAS real. Preauditoría S1B0 B1–B5: \`docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B0_LEGACY_CAS_CHARACTERIZATION_B1_B5_20261129.md\` blob 38a75a0b30246f532959fb7f2cf2d2e5aefbead9, GO limitado a **test+workflow**. Guard documental \`46336636480\` SUCCESS.
3. Permiso independiente exact2 READY en parent \`888cb67261c6248556f7087ea301b79f47d5560a\`, guard \`46336763097\` SUCCESS; preflight original en CI PASS. Código \`c62d2b1c405da6dcc3b3b0f8b1e67d20824db762\`, mensaje \`FARO-UNIT:S4_W05_A3A1C4J2S1B0_LEGACY_FULL_POINTER_CAS_CHARACTERIZATION_DEV\`. GitHub compare_commits confirma EXACTAMENTE DOS rutas: test nuevo \`v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16LegacyPointerCasCharacterizationT2Test.kt\` y workflow \`.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b0-cas-characterization.yml\`. CERO cambios en src/main y clases productivas; NO conecta ningún puerto de activación.
4. Guardia obligatoria de código \`46336934407\`, COMPLETED **SUCCESS** para SHA \`c62d2b1c405da6dcc3b3b0f8b1e67d20824db762\`.
5. CI dirigida \`46336934544\`, job \`141579310899\`, COMPLETED **SUCCESS** SHA \`c62d2b1c405da6dcc3b3b0f8b1e67d20824db762\`; Gradle \`BUILD SUCCESSFUL in 1m 43s\`. El paso \`Verify ORIGINAL JUnit XML for 12+5+6 = 23 tests\` terminó SUCCESS y el **log original** contiene:
   - \`Sql16LegacyPointerCasCharacterizationT2Test\`: 12 tests, 0 failures, 0 errors, 0 skipped; prefijo s1b0.
   - \`GenerationSwitchCoordinatorT2Test\`: 5 tests, 0 failures, 0 errors, 0 skipped.
   - \`GenerationPreSwitchAdmissionT2Test\`: 6 tests, 0 failures, 0 errors, 0 skipped.
   - **TOTAL 23/23 PASS con XML parseados y casos únicos**, no inferidos únicamente por Action verde. Artefacto original \`15340202152\`, nombre \`w05-a3a1c4j2s1b0-legacy-pointer-cas-original-xml\`, no expirado.
6. Test de reproducción sólo en \`@TempDir\`: \`FileActiveGenerationPointer.compareAndSet(sourceId,targetId)\` acepta nueva publicación N+3 cuando el original stale era source N y la secuencia cambió source N→target N+1→source N+2; readback físico demuestra diferencia de full pointer. Otra prueba obtiene \`finance9-dev-root.lock\` exclusivo y ejecuta CAS LEGADO mientras el lease sigue válido: la publicación ocurre, demostrando que el lock advisory no sustituye cooperación. Otra instancia reproduce bypass. Regresiones verifican expected ID incorrecto, misma generación no-op prohibida, doble lock JVM, lectura/sequence y duplicado secuencial de DurableRecordDirectory.
7. Esta certificación se limita a la constatación de brechas y regresiones intactas; NO se implementó ni testeó aún \`compareAndSet(expectedFullPointer)\` seguro; no es B7 PASS de S1B1/S1B2, S1C/S1D o S1 global. Mantenimiento del código productivo sin mutaciones.

### Próximo trabajo S1B1/2, sin permiso heredado

Diseñar expected FULL pointer CAS con secuencia y generationId bajo root lock **auténtico** C4J1, operación/ticket/journal exactos, gate quiescent y foreground; verificar que TODOS los escritores del puntero observen root lease o proveer mecanismo atómico no-replace bajo concurrencia. Java FileLock puede ser advisory y DurableRecordDirectory.publish tiene check-then-move; un wrapper de read full→CAS ID-only no basta para cerrar la carrera. Implementar sólo después de B1–B5 nuevos, prueba física de noncooperating writer/ABA/crash, guard y READY individual. Dejar SQL16 ACTIVE, rollback y Apply OFF.

**Disposición:** S1B0 B7 PASS (caracterización DEV) 23/23; consumir READY→BLOCKED, publicar puntero de continuidad con S1B real NO-GO y siguiente S1B1 B1–B5. Writer RELEASED después del checkpoint, guard final documental SUCCESS para cierre del turno.
