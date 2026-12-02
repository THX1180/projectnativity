# Projectnativity: handover summary

## 1) Main goal
Build **Projectnativity**, a free Christmas video-wallpaper plugin for **Projectivy Launcher** (Android/Google TV). It streams YouTube videos, has a cosy Dickens-style settings menu (wreath icon, banner, holly/lantern background), and will be shared free with the Projectivy community. The user is **not a developer**. Repo: `THX1180/projectnativity` (forked from Spocky's template). Test device: Xiaomi TV Box S 3rd gen.

## 2) Done and decided
- **Scope:** Aerial Views-style wallpaper plugin only. Projectivy's wallpaper API carries just uri, type, displayMode, title, source, author, actionUri. Cannot do: SponsorBlock, segment picking, duration slider, **start-time offset / skipping intros** (told the user no), sound (Projectivy's own setting), transitions (Projectivy's).
- **Tech:** Kotlin package `tv.projectivy.plugin.wallpaperprovider.sample`, app id `com.projectnativity.app`. NewPipe Extractor 0.26.5 (JitPack), OkHttp, desugaring. Video-only H.264 mp4 (or HLS for live). Build by GitHub Actions (`assembleDebug`, publishes `Projectnativity.apk` as a Release, fixed committed keystore so updates install over old ones). Workflow ignores changes to `programme.txt` and `*.md`.
- **Programme:** plain-text `programme.txt` in repo root (also bundled as `res/raw/default_programme.txt`). Format: `== Collection | description`, then YouTube links, `search: words`, optional `| title`; `#` = comment; old JSON still parses. `Titles.kt` fetches friendly names via oEmbed on "Fetch the Latest Programme". The user's list was de-duplicated (90 entries; I removed 14 repeats) and is in the repo files.
- **Confirmed working by the user (v1.0.2/1.0.3):** video playback, quality options, the "Configure" button (fix = relative `.SettingsActivity` meta-data + an `activity-alias` named `com.projectnativity.app.SettingsActivity`).
- **v1.0.2:** quality cycles 480p30, 720p30, 720p60, 1080p30, 1080p60 (`maxHeight` + `maxFps` prefs); default 720p30; stream picker prefers best height then fps within the chosen limits; films-per-gathering options; in-memory 2h cache of resolved video links.
- **v1.0.3:** fixed empty Browse/Items screens. Cause: leanback `GuidedStepSupportFragment` builds actions inside `super.onCreate`, so arguments must be read BEFORE `super.onCreate` (done in CategoriesFragment and ItemsFragment). Checkbox handlers now use `action.isChecked`.
- **v1.0.4 (current zip, PROBLEMATIC):** added Stave Five "Play Order" (shuffle / in order), Stave Six "Play One Collection" (`soloCategory` pref), and an "All" films-per-gathering option (0 = all; options 6, 10, 20, 30, All). In "All" or "in order" mode the service resolves everything with 3 threads, keeps resolving in the background after the 100s deadline (`pool.shutdown()`), candidates are `take(target + 4)` otherwise.

## 3) Rules, constraints, style
- I can't compile or test in my sandbox; rely on GitHub build logs (user sends a log zip or screenshot; read the first `e:` line).
- Instructions: click-by-click, short, mobile-friendly, lead with the answer. Never invent video IDs. Don't offer features the API can't support. Be honest that fixes are untested/guesses.
- Sideload-only; extraction library is GPL, so set the repo to **GPL-3.0** before public sharing (still to do).
- Always keep the user's own `programme.txt` when delivering zips.

## 4) Current problem and exact next step
User reported on **v1.0.4**: (a) quality settings "seriously degraded and broken"; (b) "All the films" shows a varying number of wallpapers in Projectivy's "Show wallpapers" list; (c) 6/10/20/30 also don't show the right counts.
My likely causes (unverified): background resolving (3 threads, NewPipe is CPU/network heavy) competing with playback; the 100s deadline truncating "All"; spares cut to `target + 4`, so any failed videos shrink the list; possibly YouTube rate-limiting parallel lookups. The cause of the "quality" breakage is not yet identified.
Next steps:
1. Ask the user ONE question: what exactly breaks with quality (setting won't change, picture worse, or freezing)?
2. Rework `WallpaperProviderService.kt` / `StreamResolver.kt`: remove background continuation and go back to 2 threads; candidates = `target*2 + 6` with early stop; persist resolved links to disk (~4.5h) so repeat gathers are instant and "All" completes over successive gathers; remember failures for ~1h.
3. Add a diagnostic line to the settings screen: "Last gathering: X of Y films in Z s, N failed, first error: ..." (record the failure message in `StreamResolver.resolve`) so we can see real numbers without logs.
4. Zip as v1.0.5 (versionCode 6), run XML/brace/R-reference checks, user uploads to GitHub, waits for the green build, installs, and reports the diagnostic line plus the quality behaviour. If it is still broken, revert Stave Five/Six/"All" to v1.0.3 behaviour.
5. Later: GPL-3.0 licence, README polish, sharing with the community.


## Update: v1.0.5 (built, untested)
- Removed background resolving; 2 threads; completion-order gathering with early stop; candidates = target*2+6 (All = everything, 90s limit, rest remembered for the next gathering).
- LinkCache: resolved links saved to disk ~4.5h; failures remembered 1h.
- Settings shows "Notes · Last Gathering" diagnostic line.
- In-order mode now only means the programme order (first N films), not 'gather everything'.
- Quality breakage cause still unidentified; awaiting user's description.

## Update: v1.0.6 (built, untested)
User confirmed v1.0.5 mostly works. Fixes in v1.0.6:
- Playlists now give up to 10 films, searches up to 5 per gathering (was 1 random film per entry, so playlists repeated one video and failed searches gave 0). Spares are tried if some fail; search errors are recorded in the diagnostic line.
- "My Collection": Tap to delete label, and a second tap is needed to confirm.
- "Fresh from the Hearth" (3 searches) picks new random films on every gathering, by design.

## Update: v1.0.7 (built, untested)
- New cleaner TV banner (wreath + readable gold title + tagline) generated with PIL; launcher icon unchanged.
- Settings atmosphere: `PnAtmosphereView` (slideshow of programme film thumbnails from i.ytimg.com, cached in filesDir/slides, vignette, 48 falling snowflakes, ~30fps), `PnGlisten` (gold glow + sheen + glints on focused rows), `PnMusic` (original synthesised music-box loop `res/raw/pn_ambient.ogg`, ~96s, plays only while settings are open, fades in).
- "Stave Nine · Atmosphere" cycles: full -> no music -> all off (pref `pn_atmosphere`, default 2).
- SettingsActivity now hosts the fragment in `R.id.pn_container` on top of the atmosphere view.
