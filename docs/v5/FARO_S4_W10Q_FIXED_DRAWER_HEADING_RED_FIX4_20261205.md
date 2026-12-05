# W10Q — distinguish an open drawer from a scrolled item, RED_FIX4

## B7
RED_FIX, not PASS. Code aa3fc870c85a2d4defcfcabce91146f8fff55207, guard 47573244933 SUCCESS. API35 run 47573244876, job 145840668693, original artifact 15955541229; ZIP db1701ac2b80093126ca73785099b4b944ede7a3f7a09c96ffdd30932a1fbea2, XML eec0fa4f103b1ee610647f6b42d5851817fa4d207432952d28d59dad37d8e1ad. The stack reached the post-recreation owner loop and timed out on the drawer readiness check, not on the native receipt. The test's sentinel is the Inicio item inside the scroll column; it can leave the viewport when scrolling to another destination. The wide permanent drawer has no modal menu icon to fall back to. Source FaroV5ShellDrawerContent places its accessible FARO heading *outside* the scrolling list; use that observed fixed heading as open-drawer sentinel, leaving actual route scrolling, landscape, all four receipt identities, protected read-only permissions and retained original-material comparisons in place.

Exact already-authorized single instrumentation file; no change to the app, limits, enrollment, workflow, or expected evidence. Preserve all previous RED_FIX originals and no W11.
