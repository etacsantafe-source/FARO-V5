# Objetivos M4A · RED_FIX preflight exact1
## B1
Source 3fff649cc5575ac541b843da9ed5a1b07ab57650 guard 51694200736 SUCCESS; checkpoint ab43452ec4b63eb17ff94b9ad0a23bb4e73f1252 guard 51694517858 SUCCESS; CI 51694200930 build-and-jvm SUCCESS. Original JVM XML 2/2 PASS (productObjectiveExactSealedReadAndCorrections, productObjectiveAbsentDetailsRemainUnknown), build artifact 17811414928 SHA256 9dba2c9465c21032b38761f30f7f305ca62bfc565ec0029520e0f4ccbd8aca79. Android jobs 159804958592 (200%) and 159804958643 (100%) fail before any phase, exit 141. Original ZIP 17812757599 ae93e6d386e10695b5bf10e6f404a57d698e38e3c9d807231cc34a8d057bdad8, 17813270878 0d909358d67d28fcb6ae79baa48262b41694b8653d5f08565c8a255905245787; hashes verified, no Android XML or phase files. 7 NOT_RUN.
## B2
Both logs boot then phase shell exits 141 after approximately 15 seconds; phase directory absent. Early phone service check uses adb shell cmd -l | tr | grep -Eq under pipefail; grep -q exits before draining, upstream may SIGPIPE; retries plus final unguarded identical pipeline explains symptom. Reproduced broken pipe on local large matching stream: old nonzero, drain grep -E redirected 0, absent service 1, upstream explicit error 7. Diagnosis of probable script failure, not Android product assertion. Do not repeat identical SHA blindly.
## B3
GNU grep manual https://www.gnu.org/software/grep/manual/html_node/Usage.html and Bash pipelines https://www.gnu.org/software/bash/manual/html_node/Pipelines.html: early exit and pipefail; drain the whole stream using non-quiet grep redirected, capture command status and log service checks. Keep actual service existence and boot readiness as prerequisites. Preserve all original cases, exact hashes, conditions and offline checks. Scope predicates accept only same-unit exact1 RED_FIX with original source as last review; preserve original exact11 path and prior-PASS gate.
## B4
Existing approval exact11 Sentinel_f410d4bb6ee4819181ca7ccbaf0a689c covers the sole original workflow route:
- .github/workflows/faro-v5-product-first-objectives-m4a-read-android.yml
No app or test changes; exact1 subset.
## B5
Local reproduction, bash syntax, exact scope/preflight, diff only workflow; run same original 7 Android cases, with no weakening or skip. New SHA requires immutable producer provenance; repeat only directed workflow. Preserve both red ZIP originals and JVM evidence. If same symptom recurs STOP and localize. No G15, production or Inicio.
## B7
RED_FIX same unit; JVM 2 PASS, Android 7 NOT_RUN. No B7 PASS. No product change demonstrated by CI failure.
