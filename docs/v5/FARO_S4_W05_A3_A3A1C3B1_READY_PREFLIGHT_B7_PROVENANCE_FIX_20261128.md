# FARO V5 — A3A1C3B1 · reparación documental de preflight READY

Documento de corrección de metadatos del permiso, **no código funcional ni B7 nueva**.

## Evidencia de la guardia fallida
- B1–B5 C3B1 fueron auditados y publicadas sus pruebas exact4 en `dce8400f37828a5c010549963869f2f86f6b6b1f`; guard documental `46205269219` SUCCESS.
- Permiso nuevo READY publicado en `26d4c1d48f8647ec6c417d572b4fef0cd4a29f85`; guard `46205361504` **FAILURE** en `Verify exact READY permit preflight`, no en sus 14 self-tests ni en el historial de commits.
- Mensaje de fallo: `FARO_PROTOCOL_GATE_STOP: STOP: previous code change has no B7 disposition`.
- Causa: al sustituir el permiso consumido de B0 por READY de B1 se dejó `last_code_review = null`. Según `scripts/quality/faro-protocol-gate.py` (preflight/verify_permit) ese campo debe conservar la disposición auditada del último commit funcional, aunque el permiso actual cambie de unidad.
- El último commit funcional es B0 `c87c0c94fa2aec53c7e72392206fd7b4ff6dd46c`, con B7 **PASS** en `docs/v5/FARO_S4_W05_A3_A3A1C3B0_B7_PASS_20261128.md` (blob `9fc355a067581eb0f224b5e32d7ba3dc2e3a588a`, `## B7`). CI `46204555878` 23/23 PASS, guard `46204555893` SUCCESS, checkpoint de cierre `dff356212d7535a309dc13ad888a3df5f32e3eb6`, guard `46204958128` SUCCESS.

## Corrección autorizada
Restituir exclusivamente `last_code_review` del B0 anterior en el permiso de C3B1, sin cambiar `unit_id`, `reviewed_head`, cinco evidencias B1–B5, `status=READY`, cuatro rutas ni el estado B6/B7 de C3B1. No heredar el permiso B0: solo se conserva **el registro histórico del último B7** exigido por el gate. Actualizar puntero con advertencia de guard previo rojo y exigir guard nuevo SUCCESS antes de B6. Writer RELEASED al terminar.

Sin cambios en Kotlin, SQL, main, V4.4, S2, V2 productiva, Auto/Noche, pagos, stock real, G15. No afirmar C3B1 B6 PASS.
