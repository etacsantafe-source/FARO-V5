# W10J — RED_FIX 1

## B7 — RED_FIX, no PASS
Code a9fa147796a503c319017593c4a6583067a95fac; guard 47541841191 SUCCESS. Android run 47541841108, job 145741621136 failed before emulator. Original log shows `ILLEGAL_SUSPEND_FUNCTION_CALL` in Sql16DevRecipeSaveHost.kt:396: the canonical Workspace review list is suspend. No Android XML and no Apply tested. Correct only two existing paths: make the strictly observational interface and implementation suspend, and call it through the existing synchronous Kotlin coroutine bridge used by the recipe operator. Same root, authority, permit and independent CI. No change in business or security semantics.
