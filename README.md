# Now Playing Lyrics

When your Pixel's Now Playing recognises a song, this app puts a
"Lyrics: <song>" notification next to it in your shade. Tap it and the
lyrics open straight away. The app's own screen keeps a history of
recognised songs; tap any of them for lyrics.

Lyrics come from LRCLIB (lrclib.net, a free open database). If a song
isn't there, the "Google lyrics" button finds it. "Play / save" opens
the song in YouTube Music.

## Option A: GitHub builds it (no Android Studio)

1. Create a new **private** repository on github.com.
2. Upload everything in this folder to it, including the hidden `.github`
   folder. (On github.com: "Add file" → "Upload files", drag the whole
   folder contents in.)
3. Open the repo's **Actions** tab. The "Build APK" job starts by itself
   and takes about 5 minutes.
4. When it's green, open the repo's **Releases** page on your phone and
   download `NowPlayingLyrics.apk`. Open it and allow "install unknown
   apps" for your browser when asked.

## Option B: Android Studio

1. Install Android Studio (free) and open this folder with File → Open.
   If it asks about a Gradle wrapper, accept its offer to create one.
2. On your Pixel turn on Developer options → USB debugging, plug it in,
   and press the green Run button.

## Finish setup on the phone (both options)

1. Open **Now Playing Lyrics**. Allow notifications when asked.
2. Tap **Turn on notification access** and switch the app on.
3. Make sure Now Playing itself is on (Settings → Sound & vibration →
   Now Playing → "Show songs on lock screen / notifications").

That's it. Next time Now Playing names a song, the Lyrics notification
appears beside it.

## If nothing shows up

Open the app and tap **Troubleshooting**. It lists every app whose
notifications it has seen, and the last "Song by Artist" notification.
If Now Playing appears under a package name other than
`com.google.android.as`, add that name to `NOW_PLAYING_PACKAGES` in
`NowPlayingListener.kt` and rebuild.

Note: Now Playing titles are read as "Song by Artist", which suits an
English-language phone.
