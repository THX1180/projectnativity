# Projectnativity 🎄

A Christmas video wallpaper plugin for [Projectivy Launcher](https://play.google.com/store/apps/details?id=com.spocky.projengmenu) on Android TV / Google TV.
Cozy Christmas videos from YouTube play behind your launcher — Dickensian streets, snowy villages and crackling yule logs.

* Curated Christmas collections, updated by the author through `programme.txt` (about 125 videos in three collections)
* Add your own YouTube videos from the settings (playlists and searches are experimental / buggy)
* Hide any video you don't like; long titles glide sideways so you can read them in full
* Picture quality (480p/720p/1080p at 30 or 60 fps), play order (Shuffled by default, or In order) and 6, 10, 20 or 30 videos per gathering
* **Keepsake**: save your collections, hidden videos, own links and settings to a file in Downloads, and restore them later
* A Dickensian settings screen (staves instead of settings) with snow, slideshow and golden glow, which can be switched off
* A built-in FAQ in the settings explains every option, and short tips fade in and out on the front page
* **No sound**: the plugin hands Projectivy picture-only streams (up to 1080p, light on the box), so sound does not work. Transitions are set in Projectivy's own wallpaper settings

## Install
1. Download `Projectnativity.apk` from the latest **Release** and install it on your TV (for example with the *Downloader* app).
2. In Projectivy: **Settings → Appearance → Wallpaper → Launcher wallpaper** and pick **Projectnativity**.
3. Pick a transition in Projectivy's wallpaper settings if you like (there is no sound, by design).

## Experimental
* **Stave Nine · Skip the Intro** (off by default): tries to start every video a number of seconds in (30 to 180). Projectivy's plugin API has no start position, so the plugin prepares a playlist with a standard "start here" tag; it only works if YouTube offers that playlist and Projectivy's player honours the tag. Otherwise videos play from the start. Feedback welcome.

## Good to know
* **Shuffled** shows every video in turn (videos not seen yet come first). **In order** keeps the programme's order: each new batch carries on where the previous one stopped and wraps round at the end, so every video gets its turn.
* A fresh batch is prepared about every hour and a half; Projectivy holds one batch at a time.
* **Skip a video:** briefly hold the play/pause button on your remote (not every remote has it). It is also the quickest cure for a black or frozen picture.
* **Black or frozen picture after the box slept?** Projectivy sometimes keeps the old video, whose link has expired. Open any app or settings page and come back to the homescreen; Projectivy then fetches fresh videos. The app also checks every link before handing it over and asks Projectivy for fresh videos after a long sleep or when the internet returns.
* **YouTube robot check?** If YouTube blocks your connection (the "Notes · Last Gathering" line says so), the app pauses by itself and tries again later. Avoid installing and resetting many times in a row.
* The end of the "Notes · Last Gathering" line holds a small diary of wake-ups and reloads, useful when reporting a problem.

## Updating the programme (author)
Edit `programme.txt` in this repository. Every installation looks for a newer list every few hours,
and the settings screen has a "Fetch the Latest Programme" button.

The format is plain text:
```
# a note (ignored)
== Collection name | short description
https://www.youtube.com/watch?v=XXXXXXXXXXX
https://youtu.be/XXXXXXXXXXX | Optional nicer title
https://www.youtube.com/playlist?list=PLxxxxxxxx
search: cozy christmas ambience
```

## Version
1.1.3 is the current stable release; 1.2.0-exp adds the experimental Skip the Intro.

## Notes
* Not affiliated with YouTube or Projectivy. For personal use; sideload only.
* YouTube changes now and then, so the app may need an occasional update (bump the `newpipe` version in `gradle/libs.versions.toml`).
* Built on the [Projectivy wallpaper provider template](https://github.com/spocky/projectivy-plugin-wallpaper-provider) and the [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0).
* Fonts: [Cinzel Decorative](https://fonts.google.com/specimen/Cinzel+Decorative) (Natanael Gama) and [IM Fell English](https://fonts.google.com/specimen/IM+Fell+English) (Igino Marini), both under the SIL Open Font License 1.1 (licences in `docs/licenses/`), bundled unmodified.
