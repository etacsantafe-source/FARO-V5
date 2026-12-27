# R3-C4F3A · historical W02-C objective history compiler OOM · exact1 NO_READY

## B1
Source a113f7053e3389c329a867d7046b74228e484bea run52142301731 failed twice, job161233845143 and exact same-SHA retry161239371171. Both fail :surface:compileDebugKotlin, Java heap GC overhead limit exceeded (second root cause Arrays.copyOf), with no Objective XML; not an assertion or a proven business regression. Preserve original failed runs. Prior C4F2 run52134348313 source67279751199f4d3465aee20c599ab22b39780c01 W02-C was successful after a retry, 8 original cases; recurrent infrastructure constraint.

## B2
Historical workflow uses --max-workers=2 and no explicit Kotlin/Gradle heap. Direct C4F3A Linux and Android compile use one worker and in-process Kotlin, explicit 4096m/1024m; proven compilation current SHA. No business sources or test selection changes. Do not retry again at same config.

## B3
Gradle JVM configuration https://docs.gradle.org/current/userguide/config_gradle.html and Kotlin compiler strategies https://kotlinlang.org/docs/gradle-compilation-and-caches.html. Use known successful serialized in-process build (4 GiB heap plus metaspace), no concurrency or coverage reduction. Keep timeout and immutable XML original checks; setup-java Gradle cache by wrapper + version catalog only if useful, no paid services or new connections.

## B4
Exact1: .github/workflows/faro-v5-s4-w02-c-objective-history.yml
Human exact route approval + guard + distinct READY, preflight and writer. Change Gradle invocation only: --max-workers=1, -Pkotlin.compiler.execution.strategy=in-process, "-Dorg.gradle.jvmargs=-Xmx4096m -XX:MaxMetaspaceSize=1024m -Dfile.encoding=UTF-8". Preserve all paths, selectors, verifier and artifact. The workflow self path already triggers W02-C. Do not rerun C4F3A direct or unrelated jobs.

## B5
Exact new CI SHA success with original ObjectiveHistoryTest 4/4 and ObjectiveReviewHostTest 4/4, no fail/error/skip; hash original ZIP/XML. If further OOM, STOP and inspect compiler/runner resource logs, no hiding. No functional code; no production/stock/payments/G15/Auto/Noche.
