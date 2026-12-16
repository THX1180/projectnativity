# Projectnativity: handover (state: v1.0.16 built and installed; user testing, "looking promising")

## 1) Main goal
**Projectnativity** is a free Christmas video-wallpaper plugin for **Projectivy Launcher** (Android/Google TV). It streams cozy Christmas YouTube videos behind the launcher and has a Dickens-style settings menu ("Staves", wreath icon, banner). It will be shared free with the Projectivy community. The user is **not a developer**. Repo `THX1180/projectnativity` (fork of Spocky's template); programme URL `https://raw.githubusercontent.com/THX1180/projectnativity/main/programme.txt`. Test device: Xiaomi TV Box S 3rd gen.

## 2) Done and decided
**Tech:** Kotlin, package `tv.projectivy.plugin.wallpaperprovider.sample`, app id `com.projectnativity.app`; NewPipe Extractor 0.26.5, OkHttp, leanback GuidedStep settings. GitHub Actions builds `Projectnativity.apk` (workflow ignores `programme.txt` and `*.md`). Version in `gradle/libs.versions.toml` (now versionCode 17 / 1.0.16). Programme in `programme.txt` and bundled `res/raw/default_programme.txt` (`== Collection | description`, YouTube links, `search:` lines, `#` comments). Current collections: Projectnativity main (68 videos), Snowy Villages (9), The Yule Log (10). "Fresh from the Hearth" was removed.

**Current settings menu:** Stave One Programme (tick collections) · Two Browse & Tidy (hide videos, delete own) · Three Add Your Own ("⚠ Buggy!": video, playlist or search) · Four Picture Quality (480-1080p, 30/60fps) · Five Play Order · Six Videos per Gathering (6/10/20/30/All) · Seven Fetch Latest Programme · Eight Atmosphere (snow + slideshow + sparkles on/off) · Problem Videos · FAQ · Notes · Last Gathering · Advanced · Programme Address.

**Key architecture (all in `WallpaperProviderService.kt`, `StreamResolver.kt`, `BatchMemory.kt`, `LinkCache.kt`, `PnRefreshJob.kt`):**
- `provideVideos()`: same-settings signature -> instant saved batch (`BatchMemory`, 4.5 h TTL, `complete` flag; refresh in background if >30 min old or incomplete); fixed amounts may use remembered links only if they fill the count; otherwise `gatherVideos()` (3 threads, early stop, 90 s deadline; "All" finishes in background rounds). When a bigger batch is ready the service broadcasts `ACTION_WALLPAPER_PROVIDER_UPDATED` so Projectivy re-asks.
- `PnRefreshJob`: JobScheduler job every 3 h (network, persisted) that binds to the service and triggers the same refresh.
- Failures: 1 h rest, 24 h after 3 failures; reasons kept; `ProblemsFragment` lists them and hides on select.
- Video selection is H.264 video-only (up to 1080p); **no sound by design** (Projectivy controls sound). 1440p/4K would need VP9/AV1, risky on weak boxes; not added.
- UI: `PnStepFragment` base (no transitions), `SettingsActivity.tidyPages()` hides all pages except the top one (fixed the overlapping menus), `PnAtmosphere.kt` (snow, slideshow, skips "4K" titles via `NO_PICTURE` + title filter), `PnGlisten.kt` (gold glow + sparkles, no sweeping shimmer), `FaqFragment` (texts in `strings.xml` arrays `faq_questions`/`faq_answers`, keep equal length), `WelcomeFragment` (first run only).
- Removed: music, Stave Six "Play One Collection" (suspected cause of short lists), counts in collection rows. Wording: "video(s)" not "film(s)", "Cozy" not "Cosy".
- Cannot do via Projectivy API: sound control, transitions, SponsorBlock, start offsets.

## 3) Rules, constraints, style
- I cannot compile or test in the sandbox: always say changes are **untested**; rely on GitHub build logs (first `e:` line) or user screenshots/"Notes · Last Gathering" text.
- Replies: short, mobile-friendly, lead with the answer, click-by-click for the user. Warm tone, no jargon. Never invent video IDs. Don't offer what the API can't do. Be honest when a cause is unproven (e.g. admit mistakes plainly).
- Before zipping: XML parse check, brace/paren counts (Catalog.kt has a harmless baseline +1), R-reference check. Deliver `projectnativity-vX_Y_Z.zip` (folder `projectnativity-main`), bump versionCode/Name each time, append an "Update" note to this file, present the zip. User then uploads the zip contents to GitHub, waits for the green build, installs the APK and reports back.
- Keep the user's own programme list; the live GitHub `programme.txt` is what devices fetch ("Fetch the Latest Programme").
- Sideload only. The extractor is GPL: **set the repo licence to GPL-3.0 before public sharing** (check `LICENSE`; still to do).
- Sandbox bash has no network; web_search works.

## 4) Exact next step
No build is pending. The user is testing v1.0.16 over a few days and will report back. In the new chat:
1. Ask for results of: (a) full list after a long idle, (b) Stave Three with a playlist, several searches and single links, (c) Problem Videos page, (d) anything odd in "Notes · Last Gathering".
2. If all is well: drop the "Buggy!" label, set the licence to GPL-3.0, polish the README, and prepare sharing with the Projectivy community.
3. Optional ideas the user liked but I skipped (add one at a time): thumbnails in Stave Two, favourites, skip-this-video, fades, Cozy Mode, seasonal start/end dates, 1440p/4K as "Experimental" with 1080p fallback.
4. If the GitHub build fails (v1.0.16 added new files: `PnRefreshJob.kt`, `ProblemsFragment.kt`, `WelcomeFragment.kt`, manifest service), fix the first `e:` line and bump to 1.0.17.

## Version history (short)
1.0.7 banner + atmosphere · 1.0.8 overlap, "video"/"Cozy", music removed, FAQ, Buggy label · 1.0.9 real overlap fix · 1.0.10 bigger logo, no ellipsis · 1.0.11 resolver reverted to 1.0.7 · 1.0.12 BatchMemory · 1.0.13 Stave Six removed · 1.0.14 shimmer removed · 1.0.15 "All" count fix + background completion · 1.0.16 scheduled refresh, Problem Videos, welcome, FAQ update.

## Update v1.0.17
- programme.txt (root + res/raw/default_programme.txt) replaced with the user's new list (85 unique videos, no duplicate links; the old list's 81I4GT5T71M and E5JuB7esLXE are gone).
- Shuffle fix: cause of repeats was that remembered links resolve fastest and always won early-stop; also batches reused the same random pick. New `ShuffleMemory.kt` remembers shown entries per round: unseen entries come first (random), new round starts once all were shown. Final batch order is also shuffled. UNTESTED.
- Runtime dedupe already existed (`distinctBy key()` in `enabledItems`).

## Update v1.0.18 (settings polish, UNTESTED)
- New look (user approved mockup "A · Candlelit Study"): gold double frame (`PnFrameView` in `PnFrame.kt`), bells-and-bow corner top-left (`pn_corner.png`, `PnCorner`), both added as top layers in `SettingsActivity`. The user rejected extra holly sprigs elsewhere (top-right / bottom-right): do NOT add them.
- Left panel is slid down below the corner at runtime (`keepBelowCorner` in `PnGuidanceStylist`, via translationY, clamped so it never leaves the screen). If it overlaps or runs off screen on the box, adjust the 0.82 factor or reduce wreath size.
- Fonts: code is ready (`PnLook.title/body/bodyItalic`, looked up by name) but NO font files are bundled yet. Drop `pn_title.ttf` (Cinzel Decorative Bold), `pn_body.ttf` and `pn_body_italic.ttf` (IM Fell English) into `sample/src/main/res/font/`; without them the plain serif is used. User still has to supply the files (no network in sandbox); check OFL licences and credit them in README.
- Background/wreath unchanged (original pn_background.jpg, pn_wreath.png).

## Update v1.0.19
- Removed the "Settings" breadcrumb word from the front page (`SettingsFragment` passes an empty breadcrumb). Mockup updated to match. Includes everything from v1.0.18 (untested).

## Update v1.0.20
- Fonts now bundled (untested): `res/font/pn_title.ttf` = Cinzel Decorative Bold, `pn_body.ttf` / `pn_body_italic.ttf` = IM Fell English Regular/Italic (real italic file existed in the user's zip). OFL licences in `docs/licenses/`, credited in README. Includes v1.0.18/19 changes. If a font fails to load the code falls back to plain serif silently.

## Update v1.0.21 (from the user's TV photo of v1.0.20; UNTESTED)
Fixed: (1) title "Projectnativity" wrapped to 2 lines -> `PnFit` shrinks one-line titles to fit (guidance title base 38sp, row titles base 24sp, which also fixes cut-off "Stave Three/Seven" titles); (2) row descriptions bigger (21sp), guidance quote 22sp; (3) rows leaked outside the gold frame while scrolling -> action list gets 6% top/bottom padding with clipToPadding in `PnActionsStylist.onCreateView`; (4) `pn_wreath.png` centre made transparent (original saved nowhere in repo; flood-filled the dark core) so snow/slideshow show through.
Known: the green actions panel still runs to the screen edge behind the frame (user did not complain).

## Upload from a tablet (no folders)
`.github/workflows/unpack.yml` (new) unpacks any `*.zip` uploaded to the repo root over the project (excluding `.github`), deletes the zip, commits and starts `build.yml` via `gh workflow run`. `build.yml` now ignores `*.zip` pushes. Setup is a one-time manual step by the user (create `.github/workflows/unpack.yml` in the GitHub web editor, add the `- '*.zip'` line to build.yml). Files deleted in a newer zip are NOT deleted from the repo. UNTESTED.

## Update v1.0.22
- v1.0.21 failed to compile: `GuidedActionsStylist.onCreateView(inflater, container)` takes a NON-null `ViewGroup` (fixed in `PnActionsStylist`). The zip-unpack workflow itself worked (it started the build). Still untested on the TV.

## Update v1.0.23
- v1.0.22 (first build that compiled) showed row titles clipped at the top on the TV. Likely cause: `PnFit` forced a 24sp base size, bigger than leanback's default, so the Cinzel line no longer fitted the row's fixed title box. `PnFit` now only SHRINKS (max = the size the view had when first seen). Font metrics themselves are fine (hhea ascent 976 > cap height ~760). Untested; if titles are still clipped, look at leanback's title box height / lineSpacing for rows.

## Update v1.0.24 (first-start sync, UNTESTED)
Problem: after a fresh install the first batch Projectivy got was incomplete/stale until the user ticked+unticked a collection (that sets `dirty`, and `SettingsActivity.onStop` then broadcasts PREFS_CHANGED so Projectivy asks again). Fix: `PreferencesManager.initialSyncDone` flag; on first service start (`onCreate`) and on first Settings open (`PnRefreshJob.warmUp`) a background gathering runs; after the first non-empty gathering `finishInitialSync` sets the flag and sends the same PREFS_CHANGED broadcast to Projectivy 4s later. If offline/empty the flag stays false and it retries next start.

## Update v1.0.25 (UNTESTED)
Problem: switching Stave Six to "All" left Projectivy showing the old count (20) until the user toggled 20/30/All again. Cause: "All" gathering is slow (up to 90s), Projectivy gave up waiting, and `servedSize` was then set to the finished result so the later "bigger batch" notice never fired; toggling back and forth only worked once the batch was remembered. Fix in `provideVideos`: (1) for "All", answer at once from whatever links are remembered (not only when a fixed amount is filled) and let the background refresh complete the batch and notify (servedSize = size actually served); (2) after any slow gathering (>8s, or "All") send PREFS_CHANGED 3s later so Projectivy asks again and gets the saved batch instantly.

## Update v1.0.26 (UNTESTED; cause of the "All still shows 20" problem NOT confirmed)
User still had to cycle settings (All -> 20/30 -> All) for Projectivy to show the full list, no errors in the last-gathering note. Changes: (1) `settleIfNeeded()` at every service start: if the saved batch for the current settings is missing or incomplete, gather quietly (automatic version of the manual cycle); (2) background refresh lock is now time-based (`tryStartRefresh`, stale after 8 min) instead of an AtomicBoolean that could stay stuck; (3) up to 6 rounds, Projectivy is told after EVERY round that produced more videos than it was given; (4) the "last gathering" note now ends with "Background: N round(s), Projectivy told X time(s), last told size S (HH:mm)". Hypotheses still open: the process is frozen/killed when only the background thread is running (no foreground service), or Projectivy ignores the PREFS_CHANGED broadcast sent from the service. If it still fails, ask the user for that note text.

## Update v1.0.27 (UNTESTED)
- Removed the "All the videos" mode (slow, flaky; user's own decision after photos showed Projectivy only filling after several settings round-trips). Stave Six now cycles 6/10/20/30/50; a stored legacy 0 reads as 30. The old `<= 0` branches in the service are harmless leftovers.
- Failed videos are retried after 10 minutes (was 1 hour); the one-day rest now needs 5 failures (was 3). Reason: the "last gathering" note showed 6 of 66 entries "skipped, failed recently" after the first run (probably transient failures) and the batch kept missing them.
- Facts confirmed for the user: batched mode only gives Projectivy N videos at once ("Show wallpapers N"); coverage of the whole collection comes from rotation (new batch every ~30 min, `ShuffleMemory` gives unseen videos first).

## Update v1.0.28
- FAQ texts brought in line with v1.0.27 (no "All" mode, 6/10/20/30/50, rotation and no-repeat shuffle, failed videos retried after 10 minutes, one-day rest after 5 failures, refresh wording). RULE: whenever behaviour changes, update `faq_questions/faq_answers` in strings.xml too.

## Update v1.0.29 (UNTESTED) - YouTube limiting / 360p / mass failures
Symptom (v1.0.27/28, TV photos): "Last gathering: 0 videos ... 66 entries gave nothing ... skipped, failed recently", later 1 video, and 360p picture. The `failures` map is in memory only (a box restart cleared it, which is why a reboot gave 1 video). Web search: YouTube SABR enforcement leaves clients with only a progressive 360p stream (NewPipe issue #13320); NewPipeExtractor >= 0.26.3 has an ANDROID_VR workaround; we use v0.26.5 (latest seen). YouTube also flags connections that send many requests; my v1.0.24-26 start-up/settle loops and v1.0.27's 10-minute retry may have made that worse. Cause NOT confirmed.
Changes: `StreamResolver` circuit breaker (6 problems in a row without a good answer -> pause 10/20/40/60 min, no per-video blame while nothing works), degraded streams (<=360p when >=720 wanted) are used but never cached, skipped videos no longer hide the real first error (count shown instead), `statusText()` appended to the note. Service: a poor batch (< half of requested, or mostly degraded) is never saved and never replaces a good saved batch; a poor saved batch triggers a background refresh. Notes line now = reset: forgets failures/pause/LinkCache/BatchMemory and starts a gathering (`PnRefreshJob.kickNow`). FAQ updated. If it still fails, ask for the Problem Videos page reasons + the note text.

## Update v1.0.30 (UNTESTED)
User went back to the last working build and it ALSO returned 0 videos, so the cause is outside the app. Web search: NewPipeExtractor throws `SignInConfirmNotBotException` ("YouTube probably temporarily blocked anonymous watch access with this IP", LOGIN_REQUIRED) - widespread reports, newest NewPipe issue #14103 dated 2026-12-05. Not yet confirmed on the user's box (ask for the Problem Videos page reasons or the v1.0.29+ note). Change: `StreamResolver` detects that exception, pauses ALL resolving 30/60/120/240/360 min (`botBlocked`, no per-video blame), and the note says so in plain words. FAQ mentions it. Ideas not done: cookies/login (NewPipe has none), proxy.

## Update v1.0.31 (UNTESTED) - gentler on YouTube
User's box recovered on v1.0.29 (the "0 videos" episode was probably a temporary YouTube block of the connection). Built on top of 1.0.29 + the 1.0.30 bot-check pause: new batch only after 90 min (was 30), 2 resolver threads (was 3), random 250-700 ms pause before every real YouTube request, at most 3 background rounds (was 6). FAQ wording adjusted (hour and a half). Direct-link entries (mp4 in programme.txt) deliberately NOT done yet; offered as the next step (needs a licence-safe set of clips).

## Update v1.0.32 (UNTESTED) - better shuffle
`ShuffleMemory` now stores a running number per entry ("key<TAB>n", old files still read): batches take never-shown entries first, then those shown LONGEST AGO (ties inside one batch random), so no reset round is needed and a just-shown video is last to return. The remembered batch is now served in a fresh random order on every Projectivy request (`freshOrder`), never starting with the same video as last time (a fixed saved order replayed the same first videos). FAQ updated. In-order mode unchanged.

## Update v1.0.33 (UNTESTED) - built from v1.0.32
Do NOT touch `PnAtmosphere.kt` (snow/slideshow pacing). Why menu scroll and snow interact: both run on the main thread; the atmosphere view redraws a full-screen slideshow, vignette and 48 flakes every 33 ms, and leanback list scrolling needs the same thread. Earlier attempt (v1.0.33/34) changed the snow pacing and made it stutter. This build leaves the snow alone and makes the LIST cheaper instead: `PnGlisten` is created once per row (not on every bind), `PnFit` reuses one `TextPaint`, the grid keeps 12 extra rows cached.
Changes: programme.txt and res/raw/default_programme.txt replaced with the user's programme.txt (104 entries, 3 collections, no duplicates). Setting values (picture quality "720p · 60fps", videos per gathering number) are gold (PnLook.GOLD, same as staves) and bold via `PnLook.highlight`. Browse video lists (`ItemsFragment`): titles 22sp, up to 2 lines, ellipsis, no shrinking (`PnActionsStylist(bigTitles = true)`); marquee scrolling NOT done yet. Wake/black-screen: service registers `ACTION_SCREEN_ON`; 6 s after wake it calls `tellProjectivy()` (max once per 10 min). Cause of the freeze is not confirmed (stale links or Projectivy's player); returning from another app cannot be detected by the plugin. FAQ entry added (17/17).
Kept as is by user request: word "Settings" on Welcome (and other pages), screen alignment/wreath/corner.
Not done yet: marquee titles, tips fading on front page, alignment changes, direct mp4 entries, bundled stills. Remember the `open val` bug: use `open fun` for values read in leanback's base constructor.

## Update v1.0.34 (UNTESTED) - titles scroll again
v1.0.33 confirmed working (Browse & Tidy opens). User: 22sp titles too big on a 55" TV and cut off. Now: video-list titles 17sp, single line, "..." at rest; after 1.8 s on a selected row the title scrolls right-to-left (MARQUEE) and stops/resets when selection moves. Done ONLY inside `PnActionsStylist.onAnimateItemFocused` + bind (no constructor reads, no `open val`, no itemAnimator change, no layout change). Tunables: `BIG_TITLE_SP`, `MARQUEE_DELAY_MS` in `PnActionsStylist`. If Browse breaks again, suspect this file first.

## Update v1.0.35 (UNTESTED) - no TextView marquee, plus crash note
v1.0.34 (TextView MARQUEE + setSingleLine on the title + `isSelected=true`) crashed when entering a collection in Browse & Tidy, same as the earlier marquee attempt. Real cause unknown (no log). So: marquee dropped. Titles stay `maxLines=1` + ellipsize END (the combination v1.0.33 and PnFit proved safe). After 1.8 s of focus (`onAnimateItemFocused`) a plain `ValueAnimator` moves `title.scrollTo(x,0)` right-to-left with ellipsize off and horizontal scrolling on; it is undone on unfocus/bind. All in try/catch. NEW `PnCrashNote.kt`: default uncaught-exception handler (installed in SettingsActivity.onCreate) writes the stack trace to files/last_crash.txt; the front-page Notes line shows "CRASH: ..." next time; selecting Notes clears it. If Browse crashes again, ask the user to photograph the Notes line.

## Update v1.0.36 (UNTESTED) - self-retry after YouTube pause
v1.0.35 confirmed OK (scrolling titles, Browse works). Problem: after raising the batch to 50, the first gathering fell short because YouTube had paused requests ("refused ... until 23:38"); nothing retried until the user left/re-entered Projectivy's config screen. Fix in `WallpaperProviderService`: `lastShort` (found < 90% of min(target, entries)) set in `gatherVideos`; `planRetryIfShort()` schedules `refreshInBackground()` at pause end +30 s (min 3 min, +random up to 20 s), up to 4 tries, reset when a gathering is not short; `refreshInBackground` already calls `tellProjectivy()` when the batch grows. `StreamResolver.pausedUntilMs()` added. FAQ (wallpaper doesn't change) mentions it. Front-page tips NOT built (user: only if this does not solve it).

## Update v1.0.37 (UNTESTED) - partial batches are served at once
v1.0.36 retry worked but Projectivy only got 2 videos until a manual trigger. Cause: YouTube pause (10/20/40/60 min steps) stops the gathering after a few found; a 2-video result is "poor" (not saved), and the quick path required the FULL target from remembered links before answering. Now `provideVideos` serves remembered links as soon as they reach half the target (`minGood`), refreshes quietly, and `refreshInBackground` tells Projectivy when the batch grows. First retry delay 2 min (was 3). Count line says 20 or 30 fills fastest; FAQ says 50 can take minutes. Limit that remains: while YouTube pauses us we cannot fetch new links; hammering it would make pauses longer.
Open request (NOT done, deliberately): front-page title "Projectnativity" sits lower than "Stave One". Cause: `PnGuidanceStylist.keepBelowCorner` shifts the whole left panel down below the corner, and leanback stacks wreath ABOVE title. Same height as the first row needs wreath beside title (tablet look) = layout restructure, the likely cause of the old v1.0.34 crash; do it ALONE in its own build, with PnCrashNote active. Also still open: tips on front page.

## Update v1.0.38 (UNTESTED) - batch 50 removed
User: 20 loads normally; batches rotate through almost the whole list anyway, so 50 is scrapped. Options now 6/10/20/30; a stored 50 reads as 30 (`PreferencesManager.itemsPerGathering`). FAQ updated.
Pending, together in ONE build (needs the left-panel restructure): wreath at left, "Projectnativity" title/version/quote beside it, level with Stave One; new garland image (user's upload `1000012281.png`, a transparent PNG with a bow and bells) above the title; user mock-up `1000012280.png` shows the target (wreath under the corner, garland spanning above the title, title right of the wreath). Then tips on the front page.

## Update v1.0.39 (UNTESTED) - new left panel with garland
`PnGuidanceStylist.onCreateView` now builds its OWN left panel (`buildPanel`) from `guidance.title/description/breadcrumb/iconDrawable` only: no custom leanback layout xml, no leanback ids (the old pn_guidance.xml route is the suspected v1.0.34 crash). Wreath at left (12.5% of screen width, 5% of height lower), column beside it: garland (`res/drawable-nodpi/pn_garland.png`, the user's garland resized to 1000 px, max 35% of width), breadcrumb (only when set, so "Settings" stays where it was), title 34sp gold with PnFit, description 22sp. Whole row starts 25.5% down, 6% from the left, to match the user's mock-up. Leanback's own panel is kept but hidden (GONE). If building fails, it catches Throwable and falls back to the old styled leanback panel (`styleOriginal` + `keepBelowCorner`). The title height now follows from this layout, not from a shift. Tunables are the fractions in `buildPanel`. Front-page tips still open: easy now because the description is a separate TextView in `buildPanel`.

## Update v1.0.40 (UNTESTED) - wake refresh, lighter background, backup, tips, persistent pause, default order
v1.0.39 confirmed good (garland, left panel). This build:
1. **Wake/black screen**: Projectivy cached our list for 3 h (`items_cache_duration_millis` was 10800000); now 30 min (values.xml). Manifest `updateMode` 1 -> 17 (bitmask: time_elapsed 1 + launcher_idle_mode_changed 16, UNVERIFIED that Projectivy treats it as a bitmask). Service answers `Event.LauncherIdleModeChanged(isIdle=false)` with `provideOnWake()`: from `BatchMemory` only (never network), freshOrder, at most every 5 min (`lastServedAt`). The v1.0.33 SCREEN_ON nudge stays.
2. **Menu smoothness without touching the snow**: `PnAtmosphereView` paints scrim+vignette ONCE into two quarter-size bitmaps (`buildOverlay`) and draws one layer per frame instead of a gradient rect + scrim rect (snow, slideshow, 33 ms pacing untouched). Actions list: `itemAnimator.changeDuration = 0`. Earlier: PnGlisten reuse, PnFit paint reuse, view cache 12.
3. **Backup**: `PnBackup.kt` (JSON: collectionsOff, hiddenVideos, myItems, maxHeight, maxFps, shuffle, videosPerGathering, atmosphere, programmeAddress). Front page rows "Keepsake · Save My Settings" (writes to getExternalFilesDir + Downloads via MediaStore on API 29+) and "Keepsake · Restore My Settings" (ACTION_OPEN_DOCUMENT picker; if none, the app's own saved copy). FAQ entry added (18/18).
4. **Tips**: `PnGuidanceStylist.tips` (set in `SettingsFragment.onCreateGuidance` from `R.array.front_tips`) replace the last paragraph of the front-page text; `PnTipRotator` fades 8 s hold / 0.6 s fade. No `open val` (the old constructor bug avoided).
5. **YouTube pause survives restarts**: `StreamResolver.init(context)` (called from `PreferencesManager.init`) stores/restores pausedUntil, botCheck, botStep, pauseStep in prefs "pn_youtube_state".
6. **Default play order is now In Order** (`PreferencesManager.shuffle` default false); only affects installs that never chose. Note: In Order with a batch of 20/30 shows the first 20/30 entries of the programme each time; Shuffled rotates through all.
Crash note (PnCrashNote) is still active; if anything crashes, the Notes line shows it.

## Update v1.0.41 (UNTESTED) - overnight freeze: process-independent reload + wake diary
v1.0.40 did not cure it. User's exact symptom: box sleeps overnight with a video playing; next day the SAME video shows, freezes, and never moves on; entering an app/config and returning fixes it. Likely: stream link expired (~6 h) and Projectivy neither re-asks nor skips; our in-process SCREEN_ON receiver only works if the service process is alive and Projectivy honours it (unknown, nothing proven).
Added: `PnWake.kt` (shared `tell()` broadcast + a 10-entry wake diary shown at the end of the Notes line as "Wake diary: ..."). `getWallpapers` records `lastProjectivyAsk` when the caller uid is not our own. `PnRefreshJob` now runs HOURLY (new JOB_ID 7302, old 7301 cancelled) and, if Projectivy has not asked for >2 h, calls `PnWake.tell` so Projectivy reloads (JobScheduler restarts our process, so it does not depend on the service being alive). `provideOnWake`: if BatchMemory expired (long sleep) it sets `pushNext` and gathers quietly; `refreshInBackground` then tells Projectivy even if the batch is not bigger. NEXT STEP: ask the user for a photo of the Notes line after a night's sleep (the diary shows: screen on / launcher in use / told Projectivy / Projectivy asked, with times) to see which signals actually arrive; fix from that evidence.
