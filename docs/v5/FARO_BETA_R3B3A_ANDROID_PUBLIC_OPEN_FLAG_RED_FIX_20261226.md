# FARO R3-B3A — RED_FIX public Android SDK open flag

Base 6cdc03e1f6b5a9bf8a8957fce720570e1c00afb0, original source ae04a2432c7c38b55db8c1b224f22dc4b5950b11, code guard 51964145546 SUCCESS, WAIT_CI guard 51964235346 SUCCESS.

## B7 — RED_FIX
Original CI 51964145623 job 160663918157: isolated native C compilation SUCCESS x86_64/arm64, Gradle compileV2CoreDevKotlin FAILURE. Compiler UNRESOLVED_REFERENCE O_DIRECTORY, FaroV5BetaAndroidGenesisIdentity.kt:128. Android emulator steps skipped; original XML not generated, artifact listing empty. NOT_RUN 10 cases. Preserve original red. This is a localized SDK API incompatibility, not a runtime or engine test failure.

## B1
Exact log above, original SDK compile reached app after surface/platform compilation. No change to native transport P2/beta needed.

## B2
Android public OsConstants omits O_DIRECTORY. Use public O_RDONLY|O_NOFOLLOW|O_NONBLOCK|O_CLOEXEC, check already-pinned directory before open, verify descriptor fstat S_ISDIR, dev/ino/uid before fsync, after close revalidate exact pathname. O_NONBLOCK avoids FIFO blocking; no writes on open. Preserve every identity and sync check, no hardcoded Linux flags or fallback. Native C continues actual O_DIRECTORY.

## B3
Android SDK docs https://developer.android.com/reference/android/system/Os and https://developer.android.com/reference/android/system/OsConstants. Existing native code uses actual POSIX open/fstat. Public SDK compatibility change not new security guarantee; prove on real API35.

## B4
Same R3-B3A approved exact5 unchanged, actual source delta one authorized path FaroV5BetaAndroidGenesisIdentity.kt. Separate READY after documentary guard. All original 8 A cases + 2 affected native P2 cases retained.

## B5
GO after guard/preflight, no unaudited change. No permissions, main, production, G15 or launcher. No B7 PASS until original XML.
