# R3-B3B RED_FIX · Android instrumentation SQLite test oracle

## B1
Source a66db2420477f516792faf42f29d336d7f8e08ea code guard 51969985860 SUCCESS, WAIT checkpoint 37a55ba58bafb8ff0856256a668fd0ce3c7d448d guard 51970102355 SUCCESS. Directed run 51969986002: Linux job 160682437316 SUCCESS, 40/40 original XML verified; artifact 17920337909 SHA256 cd7e2f13a452eb33d42cd4d52c19cc0d7031fab464850b85c6a5427ad822e37b; four suites P/E/T/G 10 cases each no failures/errors/skips. Android job 160682437203 failed before emulator at :app:compileV2CoreDevAndroidTestKotlin, unresolved import androidx.sqlite.driver.bundled.BundledSQLiteDriver, test line 9; no Android tests run, no Android XML uploaded. Native transport and app main compilation reached successful compile before instrumentation. No B7 PASS.

## B2
Instrumentation classpath lacks bundled driver (implementation dependency); production builder uses existing bundled driver and Linux evidence unaffected. Android mutation oracle can independently use android.database.sqlite.SQLiteDatabase public API for actual synthetic UPDATE, SELECT verifying provenance and revision, WAL checkpoint and verified close. No engine/Gradle dependency change. Preserve all negatives and test counts.

## B3
Android platform SQLiteDatabase openDatabase/OPEN_READWRITE/NO_LOCALIZED_COLLATORS and rawQuery existing SDK, https://developer.android.com/reference/android/database/sqlite/SQLiteDatabase; SQLite WAL https://sqlite.org/wal.html. Use actual isolated fixture only; no create if missing.

## B4
Authorized original exact10 remains same; actual change ONLY v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/FaroV5BetaAndroidGenesisBootstrapApi35Test.kt. No extra route. READY separately after guard.

## B5
Reconcile exact HEAD, writer, guard, preserve original red and Linux 40/40. Run directed CI at corrected SHA, verify 18 Android and Linux originals if re-triggered, STOP on repeated same root cause or any scope increase. No ownership, phone or production.

## B7
RED_FIX, source a66db2420477f516792faf42f29d336d7f8e08ea, original CI 51969986002 FAILURE (Android tests NOT_RUN, Linux 40/40 PASS original). Compile oracle issue only; no acceptance claim.
