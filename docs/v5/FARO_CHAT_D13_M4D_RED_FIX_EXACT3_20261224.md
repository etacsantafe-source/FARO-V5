# Chat M4D RED_FIX exact3

## B1
Base a33b42cc448154d0fd22674985bc05cf6939fa82, B6 90e7b7511c36e4c8851b1f42cf54aafe1d6eea11; guard 51530527025 and WAIT guard 51530554821 SUCCESS. Exact10 user authorizes this strict subset. No source owner changes, no app grants or core contract changes.

## B2
CI 51530527178 build FAILURE, job 159255515039; original build ZIP 17744932563 SHA256 d025eddc62a26dbb82ff4cc79343f8ae81f21c8ec5b0233869ee3ec7caa000c5 CRC verified; no Android XML because build did not reach compilation/test. Compatible cache from prior app-only producer lacked AndroidTest dependencies (androidx.test/core/runner/junit, compose UI test), pilot fail-closed. Related historical workflows 51530527340, 51530527093, 51530527008, 51530527007 compile :surface Kotlin NAMED_PARAMETER_NOT_FOUND at FaroV5SurfaceHost.kt:430 productBookmarkSourceRequest, same real shared compile defect, not unrelated infrastructure.

## B3
FaroV5AdaptiveShell.kt is an existing forwarding wrapper OUTSIDE approved exact10; cannot add parameter there. Use existing CompositionLocal route pattern for ephemeral request between SurfaceHost and ShellNavigation only; no wrapper/API change. Keep same object identity, current source lifetime, verification and one-shot. For APK producer use bounded pilot online hydration for AndroidTest despite compatible cache; record provenance+reason, do not weaken APK/XML checks. Existing Gradle cache content still reused.

## B4
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5SurfaceHost.kt
- v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt
- .github/workflows/faro-v5-product-first-chat-d13-m4d-bookmarks-android.yml

## B5
GO exact3 after guard and READY; both 100/200 original tests remain mandatory; verify affected S3 Guardados compile and tests. No weakening permissions or provenance.

## B7
RED_FIX, Android NOT_RUN. Preserve original build and related compiler errors.
