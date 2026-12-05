# W10M1 — RED_FIX 1: use the fixture conversation directly

## B7 — RED_FIX, no PASS
Code 6dda3a782b1dc7134dfba7e8bd4edadbab4389a9, guard 47553672807 SUCCESS. Android run 47553673612/job 145778822908 built both producers and started the emulator, but Android test compilation failed in S4W10Sql16ObjectiveCreateAndroidTest.kt:72 with unresolved access to the internal grant chat property. No Android test executed and no XML or Objective Apply pass. Exactly one test route: declare the same fixed synthetic fixture conversation locally instead of accessing the internal property. Do not change host, permissions, target assertion, SQL or guards. No W11.
