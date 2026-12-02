# News Feeds

A simple Android TV app for reading headlines from RSS feeds. It's made for the remote: each feed has its own row of cards, and each card shows a headline with a 2–4 line description. Open a story to see a QR code, then scan it with your phone to read the full article.

## Features

- **Rows of headlines.** "Latest" (all feeds merged, newest first) appears at the top, followed by one row per feed.
- **Story view.** Shows the headline, a short description and a QR code that links to the original article. Use **Previous** and **Next story** to move through the row without going back.
- **Sources screen.** Turns feeds on or off on the TV. The choice is kept.
- **Works offline.** The last stories are cached, so the app opens instantly. If a feed fails, its saved stories stay visible.
- **Auto refresh.** Feeds refresh when the app opens and every 30 minutes while it's on screen. The **Refresh** button forces an update.
- Reads RSS 2.0 and Atom. It handles escaped HTML, HTML entities, 2-digit years and the WordPress "The post … appeared first on" footers.

## Feeds

The starting feeds are in [`Models.kt`](app/src/main/java/com/mailmirza/newsfeeds/data/Models.kt) (`Feeds.all`). To add, remove or reorder a feed, edit that list and push.

| Feed | URL |
|---|---|
| Global News · London | https://globalnews.ca/london/feed/ |
| Global News · World | https://globalnews.ca/world/feed/ |
| CBC · Top Stories | https://www.cbc.ca/webfeed/rss/rss-topstories |
| Al Jazeera | https://www.aljazeera.com/xml/rss/all.xml |
| Democracy Now! | https://www.democracynow.org/democracynow.rss |
| Dawn | https://www.dawn.com/feeds/home |
| Express Tribune · Pakistan | https://tribune.com.pk/feed/pakistan |
| Express Tribune · Technology | https://tribune.com.pk/feed/technology |

## Build

Every push to `main` triggers GitHub Actions. It runs the unit tests, builds the APK and attaches `NewsFeeds.apk` to a new GitHub Release.

To install on the TV from a PC with adb:

```powershell
adb connect <TV-IP>:5555
adb install -r NewsFeeds.apk
```

### Signing

Release builds are signed with a key that is **not** in this repo. CI reads it from these repository secrets:

| Secret | Value |
|---|---|
| `NEWSFEEDS_KEYSTORE_BASE64` | the `.jks` file, base64-encoded |
| `NEWSFEEDS_KEYSTORE_PASSWORD` | keystore password |
| `NEWSFEEDS_KEY_ALIAS` | key alias |
| `NEWSFEEDS_KEY_PASSWORD` | key password |

If the secrets are missing, CI publishes a debug build as a workflow artifact instead. To build a signed release locally, put a `keystore.properties` file (git-ignored) in the project root with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

Every update must be signed with the same key, or Android will refuse to install it over the existing app. Keep a backup of the keystore.

## Tech

Kotlin · Jetpack Compose for TV (`androidx.tv:tv-material`) · OkHttp · ZXing (QR codes) · Android's built-in XmlPullParser. Minimum Android 8.0 (API 26).

News content belongs to the respective publishers. This app only shows headlines and the short descriptions their public feeds provide, and links back to the original articles.
