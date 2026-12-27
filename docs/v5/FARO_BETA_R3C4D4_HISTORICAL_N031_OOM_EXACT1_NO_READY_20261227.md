# FARO · historical N031 compile capacity repair exact1 NO READY
## B1
Latest source 86c23a6f668237c6a96735d473c1eb6c17334dab, historical run 52065553321. Original job 160988216878 failed before tests: Kotlin IR lowering/FaroV5ShellNavigation compiler Java heap space. Isolated same-SHA retry job 160996881876 FAILED before tests: :maintenance:compileKotlin GC overhead limit exceeded and Kotlin IR lowering. No XML produced, not infer functional failure or PASS. STOP further blind retries. Current workflow .github/workflows/faro-v5-s3-reality8-planning-due-host-directed.yml uses max-workers=2 and default Gradle/Kotlin memory; related previously authorized Reality8 host workflow exact1 source 38766eaa3c1ad6b79aa86a87300b50ece25381d2 used one worker, in-process Kotlin, JVM Xmx4096m metaspace1024m; original 56/56 B7 from CI52052675724. 
## B2
Apply only capacity correction to historical N031 workflow, preserve trigger and tests, same SDK/JDK, timeout 40 min unless actual need demonstrates otherwise: --max-workers=1 --no-parallel --no-configuration-cache -Pkotlin.compiler.execution.strategy=in-process "-Dorg.gradle.jvmargs=-Xmx4096m -XX:MaxMetaspaceSize=1024m -Dfile.encoding=UTF-8". Add artifact upload of all three original XML suites (current workflow validates XML but does not upload them). Preserve validators and 18 cases exactly; no functional code change. No suppressions, no skipping old reds.
## B3
Reuse validated capacity settings from sibling Reality8 host. Avoid repeated blind retry, no scope changes, paid infra or changes to global guard. 
## B4
Exact1: .github/workflows/faro-v5-s3-reality8-planning-due-host-directed.yml
Execute historical real host and canonical source tests 6+6, RealityPlanningOwnerSpiT2Test 6, original upload and independent XML hash check 18/18. Guard before code, separate READY, writer CAS, CI, B7.
## B5
Do not use D4 consumed permit; fresh exact1 human authorization required. If second same-cause OOM persists after capacity change, STOP and diagnose. All current D4 original evidence preserved; distinguish scoped D4 PASS from unresolved historical N031 regression verification. No product functionality changes, production, main, V4.4, G15, money or stock.
