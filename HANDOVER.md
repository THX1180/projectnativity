# Projectnativity: handover summary (state: v1.0.7 built; v1.0.8 requested, NOT yet written)

## 1) Main goal
Build **Projectnativity**, a free Christmas video-wallpaper plugin for **Projectivy Launcher** (Android/Google TV). It streams YouTube videos behind the launcher, has a cosy Dickens-style settings menu ("Staves", wreath icon, banner), and will be shared free with the Projectivy community. The user is **not a developer**. Repo `THX1180/projectnativity` (fork of Spocky's template); programme URL `https://raw.githubusercontent.com/THX1180/projectnativity/main/programme.txt`. Test device: Xiaomi TV Box S 3rd gen.

## 2) Done and decided
- **Scope:** wallpaper plugin only. Projectivy's API carries just uri/type/displayMode/title/source/author/actionUri. Cannot do: SponsorBlock, start-time offsets, duration slider, sound control (Projectivy's own), transitions.
- **Tech:** Kotlin, package `tv.projectivy.plugin.wallpaperprovider.sample`, app id `com.projectnativity.app`; NewPipe Extractor 0.26.5, OkHttp (`Http.client`), leanback GuidedStep settings. GitHub Actions builds `Projectnativity.apk` (fixed keystore; workflow ignores `programme.txt` and `*.md`). Version lives in `gradle/libs.versions.toml` (now versionCode 8 / 1.0.7).
- **Programme:** `programme.txt` in repo root (+ bundled `res/raw/default_programme.txt`): `== Collection | description`, YouTube links, `search:` lines, `#` comments. The user's own list must always be kept when delivering zips.
- **v1.0.5 (user: "works for the most part"):** 2 threads, completion-order gathering with early stop, `LinkCache` (disk, ~4.5h), failures remembered 1h, diagnostic line "Notes · Last Gathering" in settings.
- **v1.0.6:** playlists give up to 10 videos, searches up to 5 per gathering; "My Collection" tap-to-delete with a second-tap confirm.
- **v1.0.7:** new clean banner (wreath + gold title); settings atmosphere = `PnAtmosphere.kt` (`PnAtmosphereView` slideshow of programme thumbnails from i.ytimg.com + vignette + 48 snowflakes, `PnSlides`, `PnMusic`), `PnGlisten.kt` (gold glow on focused row, set in `PnStyle.kt` onBindViewHolder), "Stave Nine · Atmosphere" cycles full / no music / off (`pn_atmosphere`, default 2); `SettingsActivity` hosts the fragment in `R.id.pn_container` over the atmosphere view. Music is currently an original synthesised music-box loop (`res/raw/pn_ambient.ogg`, made by /home/claude/music/gen.py, numpy+scipy+ffmpeg libvorbis; script is not in the zip).

## 3) Rules, constraints, style
- I cannot compile or test in my sandbox: say fixes are untested; rely on GitHub build logs or screenshots (read the first `e:` line).
- Replies: short, mobile-friendly, click-by-click, lead with the answer. Never invent video IDs. Don't offer what the API can't do. British spelling, Dickensian wording ("programme", "Stave").
- Run before zipping: XML parse check, brace/paren counts (Catalog.kt has a harmless baseline +1), R-reference check. Deliver as `projectnativity-vX_Y_Z.zip` (folder `projectnativity-main`), bump versionCode/Name each time, append to this file.
- Sideload only; extractor is GPL, so set repo to **GPL-3.0** before public sharing (still to do).
- No network in the sandbox bash; web_search works. Music must be our own synthesis (public-domain tunes only; notes are in `docs/hark_melody.abc`).

## 4) Exact next step: build v1.0.8 (versionCode 9) from the user's latest feedback
User (with screenshots of v1.0.7) said: playlist/search is wonky, ditch it; menu looks good but there is overlap when opening a menu; replace music with a copyright-free Christmas classic ambient instrumental such as "Hark! The Herald Angels Sing"; change front-page text; say "videos" not "films".
Do, in order:
1. **Remove playlist and search support.** "Add Your Own" accepts single YouTube video links only (update prompts/strings/guidance and README). Delete `playlistVideos`, `searchVideos`, `PER_PLAYLIST/PER_SEARCH`, and `type` handling for playlist/search in `Catalog.kt`/`StreamResolver.kt`/`WallpaperProviderService.kt`/`ItemsFragment.kt`/`Titles.kt`; keep old programme lines parsing but skip them. Remove the "Fresh from the Hearth" collection and every `search:` line from `programme.txt` and `res/raw/default_programme.txt` (keep everything else).
2. **Fix the overlap** (two settings pages ghosting over each other, because the new backdrop makes the step background transparent): in the shared fragment base class override `protected fun onProvideFragmentTransitions() {}` (no-op, instant cuts); in `PnStyle.kt` onBindViewHolder also clear the leanback foreground (`if (Build.VERSION.SDK_INT >= 23) vh.itemView.foreground = null`) because the focused row currently shows a pale white wash with hard-to-read text; in `PnGlisten` draw a dark-green base (about alpha 150) under the gold wash and lower the gold alpha (about 70). Check minSdk before using `foreground`.
3. **Failure memory:** store the real error with each failed URL, show it in the "Last Gathering" note instead of just "skipped, failed recently", and shorten the block to about 15 minutes (the user's last report: 1 entry, 0 videos, "skipped, failed recently: watch?v=0zMNlE0Lx34", hiding the true cause).
4. **Front page text:** replace "Cosy Christmas films from YouTube, drifting ..." with "Cosy Christmas videos from Youtube..." (find it in `strings.xml`); change every user-facing "film(s)" to "video(s)" in strings, Kotlin text, diagnostic line, README (not in code identifiers needed).
5. **Replace the music** with a gentle ambient synthesis of "Hark! The Herald Angels Sing" (melody in `docs/hark_melody.abc`: G major, 4/4, quarter-note beat; pitches D G G>F | G B (B A) | d d d>c | B A B2 | ...). Re-render with numpy/scipy (soft pad on I-IV-V-vi chords, music-box/celesta melody at slow tempo about 60-70 bpm, long reverb, seamless loop, quiet about -24 dBFS RMS), encode with `ffmpeg -c:a libvorbis -q:a 2` to `res/raw/pn_ambient.ogg` (keep under about 1.5 MB). Optionally add a second carol only if the notes are verified from a public-domain source. Tell the user honestly that the audio is not auditioned.
6. Bump to 1.0.8, run the checks, append an "Update: v1.0.8" section here, zip, present the zip. Then the user uploads to GitHub, waits for the green build, installs, and reports back (overlap gone? glow readable? music OK?).
7. Later: GPL-3.0 licence, README polish, sharing with the Projectivy community; if slideshow/snow stutters on the box, reduce flakes or slide size.

## Update: v1.0.8 (versionCode 9) — built, untested (no compiler in sandbox)
User's new feedback overrode section 4 above: keep playlist/search (try to fix, label "Buggy!"), **ditch all music** (no Hark carol).
- Overlap: `PnStepFragment.onProvideFragmentTransitions() {}`; focused row foreground cleared (`PnStyle`); `PnGlisten` has dark-green base (alpha 160) + gold alpha 70.
- Slideshow skips videos with "4K" in the title and 5 hard-coded 4K IDs (`NO_PICTURE` in `PnAtmosphere.kt`); others fill in. Titles only known after programme refresh/cached.
- Music removed (`PnMusic`, `pn_ambient.ogg`). Atmosphere is now on/off (`pn_atmosphere` 1/0; any >0 = on; default 1).
- Counts removed from collection rows (Stave One/Two show description only). "film(s)" -> "video(s)", "Cosy" -> "Cozy" everywhere. Front page text: "Cozy Christmas videos from YouTube, playing gently behind your launcher..."
- Playlist/search: failures remembered 15 min with the real reason; playlist/search listings cached 30 min and retried once; search retries without the "videos" filter. "Stave Three" title carries "⚠ Buggy!".
- New FAQ page: `FaqFragment.kt`, texts in `strings.xml` arrays `faq_questions`/`faq_answers` (keep in sync with features).
- "Fresh from the Hearth" (search collection) removed from both programme files (per earlier "ditch search" feedback); the user's live GitHub `programme.txt` must be re-uploaded for it to disappear on devices. Can be restored if wanted.
- To check next: overlap gone? glow readable? Stave Three adds working? FAQ readable on TV?

## Update: v1.0.9 (versionCode 10) — untested
- Overlap truly fixed this time (v1.0.8 screenshot still showed pages ghosting): leanback `add()` keeps old pages in the view tree, and the transparent step background let them show. `SettingsActivity.tidyPages()` (called from `PnStepFragment.onResume` and a back-stack listener) sets every `PnStepFragment` view INVISIBLE except the top one.
- Front page text now: quote + "Choose a collection, can take up to one minute to load..." (`plugin_description`).

## Update: v1.0.10 (versionCode 11) — untested
- Banner `pn_banner.png` regenerated: title 54px / tagline 29px (was ~40/20), wreath smaller. Generated with PIL + Lora font.
- Guidance description no longer ellipsized (`maxLines=12, ellipsize=null` in `PnGuidanceStylist`) — "minut..." fix.
- User note: videos sometimes only appear after opening Projectivy settings and returning home (Projectivy re-asks for wallpapers then). Not changed.

## Update: v1.0.11 (versionCode 12)
User reported worse video quality and only ~4 videos in Projectivy's list on v1.0.10. v1.0.9 -> v1.0.10 changed only banner + PnStyle maxLines (no video code). To be safe, `StreamResolver.kt` was reverted to the v1.0.7 original (only "film"->"video" wording kept). Lost: playlist/search caching, search fallback, detailed failure reasons. Everything else (UI, FAQ, text, banner) kept.
If the problem remains: check Stave Four quality setting, Stave Seven count, and "Notes · Last Gathering" line (how many entries failed / not finished).

## Update: v1.0.12 (versionCode 13) — untested
Goal: Projectivy sometimes got an empty/short list right after settings changes (gather takes ~26s). Added `BatchMemory.kt` (last finished batch + settings signature on disk, TTL 4.5h) and `provideVideos()` in `WallpaperProviderService`: (1) same signature -> return saved batch instantly, background refresh if >30 min old; (2) settings changed but >= min(count,8) links already in LinkCache -> instant batch from `StreamResolver.remembered()`, refresh in background; (3) else normal gather. `gatherVideos()` saves its result to BatchMemory. Background refresh is single-flight (`refreshing`). Video resolve code itself untouched (still v1.0.7).
Collections kept as-is (user asked; I advised against removing them).

## Update: v1.0.13 (versionCode 14)
User found that Stave Six (Play One Collection) was the culprit for Projectivy not getting the full list; only "All ticked collections" worked. Cause not reproduced. Removed Stave Six entirely (ticking one collection in Stave One does the same); `soloCategory` pref still exists but `CatalogRepository.enabledItems` ignores it. Staves renumbered: Seven->Six (Videos per Gathering), Eight->Seven (Fetch Programme), Nine->Eight (Atmosphere). FAQ updated.

## Update: v1.0.14 (versionCode 15)
Removed the sweeping sheen from `PnGlisten` (user: "remove the shimmer"). Kept gold wash, edge, twinkling glints (+ sparkles), snow and slideshow.

## Update: v1.0.15 (versionCode 16) — untested
Bug: with Stave Six = "All", Projectivy's count varied (46, 60...). Causes (my v1.0.12 design): (a) quick path built a batch from whatever links were remembered; (b) an unfinished "All" batch (90 s deadline) was saved and served as if final. Fixes: quick path only for a fixed amount and only if it fills it; BatchMemory stores a `complete` flag (head line: signature, time, 0/1); incomplete saved batch is served but completed in background (up to 4 rounds, cache makes each round reach further); when the background batch is bigger than what was served, service broadcasts ACTION_WALLPAPER_PROVIDER_UPDATED so Projectivy re-asks. Gather threads 2 -> 3. `lastIncomplete = notFinished > 0 && results.size < wanted`.

## Update: v1.0.16 (versionCode 17) — untested, new files
- `PnRefreshJob.kt`: JobScheduler periodic job (3 h, network, persisted; RECEIVE_BOOT_COMPLETED added). It binds to `WallpaperProviderService` and calls `getWallpapers(Event.TimeElapsed)`, which already refreshes in the background if the saved batch is >30 min old. Scheduled from SettingsActivity.onCreate and Service.onCreate via `ensureScheduled`. Manifest: service `.PnRefreshJob` with BIND_JOB_SERVICE.
- `ProblemsFragment.kt` ("Problem Videos"): lists `StreamResolver.failedVideos()`; select hides (`hiddenItems += key`). StreamResolver now keeps Fail(time, reason, count); 3+ failures rest 24 h.
- `WelcomeFragment.kt`: first-run guide, shown once (`PreferencesManager.welcomed`).
- FAQ: two new entries appended (Problem Videos, refresh by itself); Videos-per-gathering answer updated.
- NOT done (offered but skipped): thumbnails in Stave Two, favourites, skip-video, fades, cozy mode, seasonal dates.
