# FARO V5 · W06-0B · B7 físico TEST_ONLY; siguiente delta W06-0C

## B7 — PASS acotado 3/3
Código a420857c8baea756a05d2e0220bac3b468adfd9d, guardia 47310031639 SUCCESS. Preauditoría 866f0abebd1989b4f096929e8a95c183b43544eb, guardia 47309630857 SUCCESS; permiso exact2 90d1fc598a8aa2d2e91aca761e35d50b5057b14f, guardia 47309805230 SUCCESS, preflight local y de Actions PASS.

CI dirigida 47310031758 SUCCESS, job 144962724506; artifact original 15827094569 del mismo SHA, ZIP SHA256 09797a9309dc04d951b4cef35f6529d16f0fb4ab0f817ebab9a4d5135f5ac0dc (igual al digest publicado), XML SHA256 72a38fa7bfa424b94a48eb5728a849743d7413bcd2a76938ffad2a7885160b19. ZIP descargado independientemente, XML 3 pruebas, 0 fallos, 0 errores, 0 skips:
- Una SQLite migrada por los instaladores reales 8→16, modo WAL: compra, gasto y recibo sintéticos persistieron juntos, luego de reabrir. Sin stock ni Outbox.
- Error real de FK de Finance después de escribir compra: rollback explícito y comprobación tras reabrir de cero compras, gastos, intentos y recibos. Sin stock ni Outbox.
- El perfil SQL16 existente no abre ninguno de los dos writers legados ni emite grant.

Prueba de factibilidad física de una conexión. No hay Review, tokens reales de owners, Apply multi-owner ni T01–T20 certificados. No altera W05 ni constituye GO global. Permiso TEST_ONLY consumido; W07 BLOCKED/READ_ONLY.

## Delta W06-0C — READ_ONLY, no constituye READY

- Reutilizar materialTargetPin y custodia léxica de FileSql16DevRootLeaseOwner, sin dar alcance adicional al perfil de Cocina. Una identidad de archivo y conexión para los dos bindings; jamás dos RealityStore ni ATTACH. Validar las cinco bases existentes, lease, full pointer y generación, incluso en el último gate antes de COMMIT. No mantener un callback de ámbito fuera del host ni invocar Workspace dentro del scope de Reality.
- Separar aprobación de la Review, política viva y token por intento. RealityFinance9Acl.issueActiveDevPolicyAndGrant reemite política vía upsert con revoked=0, por lo que no sirve para W06 como autorización derivada. Usar la semántica de issueGrantAfterTrustedStageAdmission: exige epoch esperado de política existente, viva, vigente y no revocada; nunca rehabilitar una revocación por reintento. Household autoriza su objeto independientemente.
- Usar una admisión SQL16 W06 de alcance exacto: una operación de compra Household + un EXPENSE Finance, sin mutadores genéricos. Scope por identidad referencial, no uuid; wrappers revalidan versión, cuenta, moneda e importe fijados por el plan. Authority recheck de ambos owners bajo el mismo orden de locks hasta el COMMIT. No exponer ingreso, transfer, pago ni stock.
- No afirmar rollback ante cierre incierto; conservar excepciones suprimidas, cuarentena y bloqueo de reintento hasta resolver el recibo. B7 posterior debe usar ambos bindings auténticos, no SQL directo. Siguiente: terminar el contrato exacto y B1–B5 propio de W06-0C, emitir READY sólo tras la guardia y probar rollback con un fallo del segundo binding de negocio.
