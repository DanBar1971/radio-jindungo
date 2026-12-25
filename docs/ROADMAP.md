# Radio Jindungo — acceptance criteria

## 0.1.0 foundation
- Permanent release package pt.jindungo.radio; debug variant uses .debug.
- Owner-generated and backed-up PKCS12 key, protected CI secrets, pinned certificate.
- Initial Android shell, artist preference default @dj_jindungo.
- Approved RJ app icon and horizontal automotive concept: red, white and black. Original supplied files still need to be added as binary assets.
- Build checks, no automatic public release.

## Playback milestone
- Verify a permitted public catalog and streaming mechanism with no Suno login; fail clearly when unavailable. No hidden authentication, scraped private content, bypasses, invented streams or republishing others' audio.
- Switch public artist, persist artist and last queue; use genuine covers and titles.
- Media3 ExoPlayer + MediaSessionService; previous/play/pause/next, shuffle without repeats, queue, playlists/albums where supported.
- Large driving screen; no duplicated navigation; search/settings intended for parked use.
- Audio focus, noisy audio handling, network recovery; no surprise autoplay.
- Launcher and steering wheel integration tested on actual Android head unit; native widget if supported. Android Auto is separate and not yet validated.

## Internationalization — required for v0.1.0
- Settings > Language, independent of the selected artist, song language and device language.
- Initial selection: follow Android system language, with Portuguese (Portugal) fallback for unsupported locales.
- Explicit choices: Portuguese (Portugal), English, Spanish, French, German and Italian. Persist choice across process restarts and APK upgrades.
- Use Android string resources and locale-aware formatting; no hardcoded UI strings. Translate player, settings, errors, update center, notifications and own widget controls.
- Preserve artist names, track titles, album titles and lyrics as provided by the source. Never automatically translate creative metadata.
- Switching language must not interrupt playback or reset queue/position. Verify landscape and portrait layouts, long labels, accessibility and fallback behavior.
- Language selector accessible when parked; show each language in its own language.

## Radio and discovery
- Default station Jindungo; remember last selected artist/station.
- Public-only stations: artist, mixed favorites, genre, discovery, trending and similar-song radio, when supported by a permitted source.
- Jindungo Mix with adjustable mix ratio where catalog availability permits.
- No mandatory Suno login; do not claim access to unsupported public catalogs or use unauthorized scraping.
- Clearly indicate unavailable stations; never substitute invented tracks or catalog data.

## Artwork and artist identity
- Show actual public track artwork prominently, and the actual currently playing artist's public profile avatar in the bottom now-playing bar and own launcher widget where supported (including mixed stations).
- Use authorized video cover URLs when available: muted loop, independent from audio playback, static poster fallback on missing video, errors or resource constraints.
- User-selectable animated covers: off (static), parked only (default when reliable parked signal exists), and always when permitted by the platform and local law, intended for passenger use. Never bypass Android Auto or head-unit driving restrictions. When vehicle state is unavailable, default to static; do not infer parked from missing signals. Keep video settings accessible while parked, never require interaction while driving.
- Mini player avatar remains static. Preserve playback on cover changes, stop video rendering when UI is hidden, and handle low-memory head units gracefully.
- Persist animation preference across restarts and upgrades. Actual public avatar/video access depends on verified authorized catalog source.

## Public project website — before public distribution
- GitHub Pages at https://danbar1971.github.io/radio-jindungo/ with approved branding, mobile and desktop layouts, language selector and real screenshots of tested app.
- Clearly label any concept mockups. Include features, limitations, installation and update instructions, changelog, source links, license and privacy notice.
- Download button links only to an authorized, signed GitHub Release APK with SHA-256 and version. Until available show a clear development status, no fake downloads.
- Obtain appropriate Suno integration permission before advertising live Suno playback. Contact Suno describing actual head-unit limitations and offer Apache-2.0 code for official integration.
- First signed technical preview may use user-selected local audio only to test playback controls, languages and upgrade path; label it as such. It is not the completed Suno radio.

## Release gate
- Signed APK, signer SHA-256 verified against owner-approved fingerprint.
- Monotonically increasing versionCode, same release application ID.
- Test installation then upgrade with settings preserved.
- Release only after owner approval. Update center must verify package, signer, checksum and version before handing off to Android installer.

## Native Suno acceptance gate — user correction 2026-12-23
- No hardcoded song snapshot, no external app/browser as playback, no fake album/playlist navigation.
- Fetch all available public songs dynamically with original covers; new songs appear without APK updates. Native Media3 playback on tap, full queue, artist browsing and collections. No listener Suno login.
- Do not label or publish a build as fulfilling the Suno requirement until an authorized live provider is proven on-device. Contact Suno for read-only public catalog and stream integration; offer open-source code.

## Update Center — 0.3.10
- Settings > Update: current version, manual release check, release notes, download and Android confirmation; six UI languages. Stable public GitHub Releases only. No GitHub credentials or ephemeral Actions artifact URLs in the APK.
- Release convention: tag vX.Y.Z, one uploaded asset RadioJindungo-X.Y.Z.apk with GitHub SHA-256 digest; keep same permanent signer, application ID and increasing versionCode. No automatic publication.
- Verify exact expected repository asset URL, HTTPS redirect allowlist, size, SHA-256, installed package ID, strictly greater versionCode, expected versionName, and signer matching currently installed package. Android installer performs final signature verification. Fail closed on missing digest or incompatible release.
- Private previews: Settings > Update > Install local APK imports a user-selected signed APK and verifies package, version and signer before invoking the installer. No public release required. No silent install, downgrade, or removal of app data. On Android 8+ the owner may need to allow installation from this app.
- Device acceptance: signed update, invalid signer, wrong package, downgrade, missing release, offline, cancellation and retention of preferences. Update only while parked. Until a real release is approved, automatic online downloads are unavailable; test APKs remain private Actions artifacts.
