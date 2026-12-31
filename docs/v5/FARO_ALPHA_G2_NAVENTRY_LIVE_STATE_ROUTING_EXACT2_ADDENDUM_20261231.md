# G2 NavEntry exact2 routing addendum
## B1
Prior native B7 and common stale UI state diagnosis in docs/v5/FARO_ALPHA_G2_NAVENTRY_LIVE_STATE_RED_FIX_EXACT1_20261231.md, D0 52e171b498594dfc46e77574efd2f86dd9654903 guard 52917357487 PASS. Exact1 READY 5405fea1412cca5430728216e74cd2640328fe4c preflight PASS; no code written.
## B2
Existing directed workflow trigger only includes itself and G2 AndroidTest, preflight hardcodes exact4 from prior RED_FIX. A surface-only commit will not trigger and exact1 cannot satisfy gate. 
## B3
Add workflow as second path already approved under G2 exact16. Extend trigger to exact shell path; change hardcoded two count checks to 2. Preserve all six assertions, build/sign controls, artifact rules, native runtime and guard.
## B4
Exact2: v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt and .github/workflows/faro-v5-private-alpha-g2-chat-dictation-update-directed.yml. Shell observes StateFlow inside retained NavEntry; workflow routing exact2 only. No Finance runtime or instrumentation changes.
## B5
No functional commit under exact1; replace READY through documented BLOCKED and independent exact2 READY after green guard, local real preflight. Check YAML and Bash syntax. No repeated try on identical cause: source change targeted at demonstrated stale Chat body, existing original tests unchanged.