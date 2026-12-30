# FARO F5B RED_FIX — exact1 CI signer literal, NO READY
Base c5dd767ca58fdcf62bad84d6208dc6d6d0d04e36, guard52663619629 SUCCESS, writer RELEASED5898; functional source af656318e25dd0e913a721b4349cf72729f628dd guard52663474660 SUCCESS. Diego authorized exact20 + chain Sentinel_95b6a40fc9288191b782666ff1166a05; this is strictly same-unit subset of an already authorized workflow. User asked Comprobá Sentinel_c01c8055c7248191a99be75ab6258f07.
## B7 — RED_FIX (not PASS)
Original run52663474641 job162977270183 FAILURE after BUILD SUCCESSFUL in 7m49s, both :app:assemblePrivateAlpha and :app:assemblePrivateAlphaAndroidTest complete. Original ZIP18205701400 6814 bytes, digest SHA256 28044323f6865dbd5ca54089da775d352c233c03347f38cbbb4109bea62ddc94 verified downloaded bytes and ZIP integrity, source-sha exact; build.log and app.apk.cert.txt original. Signer CN FARO Alpha SHA256 341994c516d63020da91c168f1d46fabcd5f5af4d32e1275e854c6e6aa0e6282 (matches existing identity and A2 public cert). Incorrect EXPECTED_CERT string in F5B workflow 341994c516d63020da91c168f1d46fabcd5f5bf4d32e1275e854c6e6aa0e6282; f5a→f5b replacement accidentally changed digest. Strict signature gate correctly refused wrong expected value before emulator; 0/3 cases ran, no functional finding. No APK binary artifact available; compile already passed, CI must rebuild on new workflow only. No release.
## B1
Original source, guard, native ABI compile, both APK build and signature output above; no functional red, no changes outside existing scope.
## B2
Compare exact original signer with unchanged FaroV5BetaAndroidGenesisIdentity.ALPHA_CERT and previously certified A2 public signer. Restore exact public digest, do not weaken comparison. Adjust exact cardinality assertions to one changed route, still verify per-path and preflight; original 19 other paths unchanged. 
## B3
No need to regenerate signing key, change Gradle, app identity or data. No bypass, no external secrets. Rebuild necessary only because failed branch didn't upload binaries. Reuse same directed CI, preserve original evidences.
## B4
Only `.github/workflows/faro-v5-private-alpha-f5b-fx-directed.yml` authorized subset; restore certificate literal and replace two exact20 count assertions with exact1 for RED_FIX. No other semantic changes, no historical test runs, app/test/evidence scope unchanged.
## B5
Local diff exact one path, assert fixed cert equals actual original and existing app literal, YAML and embedded bash syntax. READY separated after guard; local preflight exact single path. Actual CI one grouped emulator session and progressive evidence; B7 only after all native original cases and guard. STOP if repeat same cause. 
