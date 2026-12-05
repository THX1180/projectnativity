# Projectnativity 🎄

A Christmas video wallpaper plugin for [Projectivy Launcher](https://play.google.com/store/apps/details?id=com.spocky.projengmenu) on Android TV / Google TV.
Cozy Christmas videos from YouTube play behind your launcher — Dickensian streets, snowy villages and crackling yule logs.

* Curated Christmas collections, updated by the author through `programme.txt`
* Add your own YouTube videos from the settings (playlists and searches are experimental / buggy)
* Hide any video you don't like
* Picture quality and number of videos per gathering
* A built-in FAQ in the settings explains every option
* Sound and transitions are handled by Projectivy's own video wallpaper settings

## Install
1. Download `Projectnativity.apk` from the latest **Release** and install it on your TV (for example with the *Downloader* app).
2. In Projectivy: **Settings → Appearance → Wallpaper → Launcher wallpaper** and pick **Projectnativity**.
3. Turn sound off and pick a transition in Projectivy's wallpaper settings if you like.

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

## Notes
* Not affiliated with YouTube or Projectivy. For personal use; sideload only.
* YouTube changes now and then, so the app may need an occasional update (bump the `newpipe` version in `gradle/libs.versions.toml`).
* Built on the [Projectivy wallpaper provider template](https://github.com/spocky/projectivy-plugin-wallpaper-provider) and the [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0).
* Fonts: [Cinzel Decorative](https://fonts.google.com/specimen/Cinzel+Decorative) (Natanael Gama) and [IM Fell English](https://fonts.google.com/specimen/IM+Fell+English) (Igino Marini), both under the SIL Open Font License 1.1 (licences in `docs/licenses/`), bundled unmodified.
