# Release 1.4.7 review

Version 1.4.7 (versionCode 44) is the first public APK signed with the replacement
personal release key. Before uninstalling 1.4.6 or earlier, export each local
profile's backup and verify the exported files are accessible outside the app.
Install 1.4.7 and restore the backups. The database schema and backup format
are unchanged.

- Checked the running US web and API services and Caddy routes. The public
  health check returned HTTP 200 and anonymous sync metadata returned HTTP 401.
  The Tokyo host had no AssetBoard service or listener on port 9443.
- Reproduced the persisted Tokyo server URL in a profile/settings regression
  test. After migration the profile suite passed, including the custom-server
  case. A local web login with a mock upstream targeted the new US URL.
- Reviewed 85 rendered images from the unmodified v1.4.6 UI and accepted
  them using the screenshot comparison tool. This replaced 74 local baselines
  and restored 11 missing baselines. The replaced images are archived in
  `build/screenshots-replaced/20261128-230931/` on the release machine.
- The release gate passed with 846 Android tests, 155 screenshot comparisons
  (zero changed, added or stale), and 73 web tests. Release lint reported
  zero errors and 40 warnings.
- No device was connected for an installation or a before/after comparison
  of real user backups. The two VPSs were inspected read-only.

Published commit `5ffada8` as [v1.4.7](https://github.com/konghw-git/OpenAssetBoard/releases/tag/v1.4.7).
The uploaded APK and R8 mapping matched their local SHA-256 digests. The APK
signer certificate SHA-256 is `023a85881211eecc6c7ebbe51ecbf0a1f9a65cda7ddc56b355764b5b6af099c3`.
