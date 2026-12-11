# FARO V5 · UX01-R2 · Recuperación excepcional writer CAS (verificada)

Fecha Argentina: 2026-12-11. Clase: D0 documental; ningún cambio funcional por recuperación.
Autorización humana explícita en la conversación del mismo día: recuperar únicamente el writer HELD época 4035 owner ASSISTANT.UX01.R2.READY.V1 tras pérdida de token, mediante revisión de identidad y compare-and-swap exacto; no takeover automático.

## Estado previo confirmado
- Rama funcional work/s3-night-20261102, READY HEAD b984e1203cf1f9aac727d286369437a2ddd8d2c4.
- Guardia READY 48773600909 SUCCESS en ese HEAD; permiso READY de tres rutas de UX01-R2.
- Ref writer previo 461d536a50fdc4a4fb635ab33968e20d3dfe693a, status HELD, epoch 4035, owner ASSISTANT.UX01.R2.READY.V1, target HEAD fcafb2afb9c6aa21894369d5c7e2c1d339de624f. Token de sesión perdido; no takeover por caducidad ni escritura funcional durante su recuperación.

## Recuperación realizada y verificaciones
- Se releyó HEAD, estado del único writer global y guardia. No se observó movimiento del ref ni segunda sesión con este writer; esto no equivale a demostrar ausencia absoluta de escritores externos que ignoren el protocolo.
- Un commit exclusivo en rama faro-v5-writer-lock cambió el registro HELD a RELEASED conservando epoch 4035, owner y token_hash, con human_recovery y SHA anterior registrados.
- update_ref usó expected_sha=461d536a50fdc4a4fb635ab33968e20d3dfe693a, sin takeover automático, y se verificó el ref nuevo f9dd72549e2c1201f1f77895e127e30e1889b009. Mensaje: FARO writer HUMAN_RECOVERY RELEASED 4035.
- Después se adquirió la época 4036 para B6, se publicó código acotado b1eb205fb633f816c745165d3e4d0db61629a803 y se liberó normalmente en c6f014c3d5fa1264071f136f74b1447c3a331d1b antes de CI.
- Pruebas de negocio y Android no forman parte del PASS de recuperación. Los commits históricos del writer conservan el registro aunque el último writer.json no incluya human_recovery.

## Decisión
PASS D0 de recuperación de lock acotada. Sin autoridad nueva, G15, W11, producción ni Auto/Noche. UX01-R2 conserva B7 independiente, writer se revalida en vivo.
