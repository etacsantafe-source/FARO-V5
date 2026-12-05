# W06-2B2A · Review durable y frontera de locks
Base 0e3f1247fe7b77a50c758cedeeac884eef9e3bc4, guardia 47330116884 SUCCESS, writer RELEASED 3027, W06-2B1 5/5 con XML original. No se repite la matriz anterior.

## B1
El núcleo W06 ya aplica efectos reales con el grant Finance y una transacción. Su método interno resuelve PREPARED y hoy no exige CAS Workspace. ReviewedConversationApplyCoordinator documenta PREPARED → BeginApply duradero → Reality → ObserveCommitted, sin prometer transacción entre los stores. Workspace ya verifica envelope, revisión, identidad y joins del receipt. La parte independiente del root puede conectarse y probarse sin exportar puertos a producto.

## B2
Mantener la Review humana única (P07 opción A) y receipt-first histórico V4.4, sin modificar V4.4 ni ramas protegidas. Reutilizar WorkspacePlanReview, CAS, lookup de Reality y el ApplyTransactionExecutor probado W06-2B1; no reutilizar grants de recetas ni el selector Finance9.

## B3
Rechazar lock Workspace dentro de Reality, reserva rehidratada de SQLite, y autorización a partir de callback de interfaz. Reservar PREPARED bajo el mutex Reality, soltarlo antes de CAS Workspace, reacceder únicamente con la misma reserva efímera, efectiva una sola vez y de ese mismo store. Si Workspace no guarda APPLYING o cambian ID, revisión, envelope o fence, ningún binding se ejecuta. Un PREPARED sin confirmación no autoriza reintento.

## B4
GO interno DEV, nunca montaje externo. Rutas exactas (4): v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt, v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16ReviewedApply.kt, v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16ReviewedApplyTest.kt, .github/workflows/faro-v5-w06-sql16-reviewed-apply.yml. Adaptador recibe únicamente context de Review durable y verificador canónico privado futuro; valida review_id=intent, fingerprint y aprobación. En la misma custodia externa, CAS BeginApply, releer APPLYING vinculado al tx, luego revalidar/admitir el núcleo; publicar COMMITTED sólo con receipt sellado y dos efectos leídos por Reality. Ni JSON del usuario ni APPROVED solo es grant. Ante error mantener estado recuperable sin nueva ejecución. El owner root real y el emisor/revocador Finance viven en W06-2B2B: no se abre el constructor del núcleo en este paquete.

## B5
Probar Workspace SQLite real y Reality SQL16 DEV: aprobación y vínculo tx/receipt reales; rechazo antes de aprobación sin PREPARED; fallo/rechazo CAS post-reserva sin efectos ni segundo intento; crash simulado entre COMMIT y reflejo Workspace sin segundo Apply; comprobar por prueba que Workspace accede a Reality desde otro hilo fuera del monitor en BeginApply. Fixture de permisos sólo del lab; no certificar aún root, revocación entre procesos, Undo o T01–T20. Cero pagos/stock/egress/Android y W07 BLOCKED. Guardia y READY separados antes de B6.
