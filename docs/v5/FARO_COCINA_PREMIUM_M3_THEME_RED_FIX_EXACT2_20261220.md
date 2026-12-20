# Cocina Premium M3 RED_FIX exact2 (same authorized unit)
20/12/2026 · S4_PRODUCT_FIRST_COCINA_PREMIUM_M3_DEV · D0 RED_FIX, R1 presentation only. Base f0e94b9d34a9b754c8f8b28fafcff9f997be61c2, guard 50580393066 SUCCESS; source ed08152b8c2480ca6473b52929dc67363ce45c1e guard 50580363183 SUCCESS. Writer RELEASED 4379. Original exact7 human authorization covers these two literal routes; no new scope.
## B7
RED_FIX, NOT PASS. Run 50580363168 job 156071937590 compiled exact APK, completed D14 seven cases with zero failures, then Cocina 100% 0/3: k01/k02/k03 all ComposeTimeoutException in openKitchen line 150 (title/panel). 200% NOT_RUN. Artifact 17348150358 retained; no visual acceptance. Directed navigation 50580363180, Home notice 50580363117, W03-E 50580363231, V2 core 50580363128 and X03/X09/Guardados/Activity directed green.
Other red: W05 50580363130 exact8 historical preflight rejected exact7 before tests; N015 50580363121 XML verifier counts FaroV5ShellNavigationContractTest 12,0,0,0 rather than old fixed 11 (all 12 green). W03-G 50580363142 timeout line 202 (Radar Home partial coverage; artifact 17347408789); W02-E 50580363153 timeout line 65 (Radar Chat contextual; artifact 17347473501). Not proven infrastructure; legacy Radar assertions are outside the new Cocina route and not changed by planned delta. Keep open, diagnose baseline separately if needed; do not mark red PASS or change their workflows/tests under this scope.
## B1
Three identical failures after tapping Cocina. Shell lines 715–717 wrap all non-Chat/Home ProductFirst entries in FaroV5Theme; FaroV5Theme calls FaroV5PresentationTheme(productVisual=false). FaroV5SurfaceHost lines 202–203 requires COCINA and LocalFaroV5ProductVisual.current; hence nested theme deterministically blocks mount. This is product defect, no timeout retry.
## B2
Exclude ONLY COCINA from existing legacy-theme wrapper so it inherits ProductFirst theme and host guard succeeds. Keep other destinations and legacy unchanged (including Finanzas/Inicio); preserve opt-in, no source changes outside the route.
## B3
Reuse inherited certified ProductFirst theme rather than removing the host opt-in guard or duplicating style. Existing test reproduces entry failure; no altered assertions, new fixtures, or coverage reduction.
## B4
Literal routes subset of original exact7:
1. `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt`
2. `.github/workflows/faro-v5-product-first-ux-d14-global-navigation-android.yml`
Workflow keeps original D14 exact2 and Cocina exact7 checks, adds explicit same-unit RED_FIX exact2 lane with literal paths and original gate/preflight + exact changed-path diff. No other modifications. Run original 7 D14 + Cocina 3 per scale, 20 PNG, APK provenance, offline API35.
## B5
Risk: false certification if mounted only in fixture; existing k01 normal host, k02 populated fixture, k03 empty+legacy verify all. Preserve all JVM oracles, 100/200, both themes and original XML/PNG. No owner/Apply/persistence; no Finanzas/Inicio change. STOP on functional or guard failure, M3 open. Historical out-of-scope CI red retained as open; do not weaken. D0 then separate READY after guard; B6 exact2; BLOCKED WAIT_CI and release writer; final B7 only on verified results.
