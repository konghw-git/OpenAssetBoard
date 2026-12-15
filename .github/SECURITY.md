# Security policy

## Reporting

Please **do not open a public issue** for a security problem. Use GitHub's
[private vulnerability reporting](https://github.com/konghw-git/OpenAssetBoard/security/advisories/new)
instead. Include what you did, what you observed, and the app version.

## Scope

The Android app works entirely locally by default. Optional network features include:

- **Self-hosted sync server (`server/`)**: signing in uploads the whole backup over HTTPS (stored plaintext on disk per account). When AI config sync is enabled for a signed-in account, the configured AI endpoint, model, and API key are also synced to the server's `user_ai_configs` table (plaintext on disk, scoped per account).
- **Read-only Web asset dashboard (`web/`)**: proxies login and read-only snapshot reads (`GET /api/sync`, `GET /api/sync/meta`) using `HttpOnly` session cookies and strict `style-src 'self'` CSP, with zero write routes and no persistent browser ledger storage.
- **User-configured AI assistant**: when you explicitly send a prompt (even when signed out), your question and the selected local excerpts are sent to the OpenAI-compatible endpoint you configured.
- **Optional utility requests**: weather, public holidays, and GitHub release update checks (all disabled when networking is turned off).

The parts worth auditing and reporting are therefore:

- **The backup file and on-device database**: both are unencrypted by design for portability; missing local encryption is a known trade-off, not a vulnerability.
- **The restore and merge paths**: imported backups and downloaded sync snapshots are validated before touching SQLite. Bypassing validation or corrupting invariants is a vulnerability.
- **Local secrets**: the refresh token and AI API key are encrypted with Android Keystore before being written to device preferences. Access tokens living only in memory are expected.
- **The self-hosted server & web proxy**: authentication, refresh token family rotation, rate limiting, per-user isolation, CSP enforcement, and read-only enforcement on `web/`. Missing end-to-end encryption of server snapshots or `user_ai_configs` is a known trade-off.
- **Exported Android components**: `MainActivity`, `SystemEventReceiver`, and the four Glance widget providers are exported in `AndroidManifest.xml` (`AlarmActivity` and `WidgetSheetActivity` are `android:exported="false"`).

Reports about missing encryption of the on-device database, backup files, or server-side storage are known trade-offs; reports about restore accepting invalid data, one account accessing another account's data, or `web/` exposing write endpoints or bypassing CSP are not.
