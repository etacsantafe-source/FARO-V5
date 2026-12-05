# W10K — RED_FIX 1: outgoing view must not draw a stale receipt

## B7 — RED_FIX, no PASS
Code 3d1402c34560d897d81e61d5afb97aeb822b0e2e, guard 47544632638 SUCCESS. Android API35 run 47544632951/job 145750378511, original artifact 15943745223; ZIP SHA-256 7508dd7042d2579352cd2363a352cc33b07501fbedd2bb1a5d068afbc5b3f821, XML SHA-256 3f5f8f4473d23e2031a3d5a1cb2ddcb803be664da687c32a6feb7a924feed471. 1/1 executed, one failure. The real recipe Apply produced a receipt, but the first transition to Inicio still found the old native Cocina receipt (test line 53). Later Home/Chat assertions not reached. Root/owner unchanged.

Exact four-path fix within the same reviewed unit: make the SmartCompra Android view depend on the current route immediately and gate its foreground callback by that route; scrub any grant and already displayed detail before drawing an outgoing owner view. Dispose the scoped Android view when its entry is no longer current. Keep verification of no old receipt once the incoming Inicio sentinel is observable; do not convert the red result to PASS. No grant or Apply expansion, no altered receipt identity and no W11.
