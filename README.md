# News Feeds

<p><img src="docs/artwork/icon.png" width="96" alt="App icon"> &nbsp; <img src="docs/artwork/banner.png" width="256" alt="TV banner"></p>

An Android TV app that plays news from RSS feeds like a news channel. One story fills the screen, with its photo, headline and a short description, and moves on by itself. Stories are grouped by region, and a QR button opens the full story on your phone.

## Screenshots

**A story playing**: the photo from the feed, the headline and a short description, with Up next below. (News photos are blurred here because they belong to the publishers.)

![A story playing](docs/screenshots/story.jpg)

**Choose a region (▲)**:

![The region picker](docs/screenshots/regions.jpg)

**QR button**: scan to read the full story on your phone:

![The QR pop-up](docs/screenshots/qr.jpg)

**Sources (▼ → Sources)**: switch feeds on or off and move them between regions:

![The Sources screen](docs/screenshots/sources.jpg)

**Suggested feeds**: a checked list by region; OK adds one:

![Suggested feeds](docs/screenshots/suggested.jpg)

**Add a feed from your phone**: scan the code and paste a link on your phone (address blurred):

![Add a feed from your phone](docs/screenshots/add-feed.jpg)

## On screen

- **One story at a time.** The story's photo fills the right side, fading into the dark, and zooms in slowly. Stories without a photo get the region's colour instead. Each story stays for 12 seconds, shown by a progress bar.
- **Regions.** All, World, Canada, Pakistan and Tech, plus any you create (for example UAE). Tabs at the top show which region is playing. When a region runs out, the next one starts.
- **Up next.** A strip at the bottom shows the next three stories with thumbnails.
- **Time in words.** For example "20 minutes ago", "1 hour ago", "12 days ago".
- **2-week rule.** Stories published more than 14 days ago are dropped everywhere.

## Remote

| Key | Action |
|---|---|
| ▲ | Region picker |
| ◀ ▶ | Previous / next story |
| OK | Pause / play |
| ▼ | Buttons: QR, Pause, Next, Refresh, Sources |
| BACK | Close whatever is open |

## Adding feeds

- **From your phone.** Go to Sources → *Add a feed from your phone*. The TV shows a QR code and starts a small web page, served only on your home Wi-Fi and only while that screen is open. Every request needs the one-time key in the QR code. On the phone, paste a feed link or just a website (e.g. `dawn.com`): the TV finds the feed and shows a preview. Then pick or create a region and tap **Add to TV**. The same page lets you rename, move, switch off or remove feeds.
- **Suggested feeds.** Sources → *Browse suggested feeds* shows a ready-made list by region. Press OK to add or remove a feed. The list is in [`Suggested.kt`](app/src/main/java/com/mailmirza/newsfeeds/data/Suggested.kt). `tools/check_feeds.py` re-checks every address on GitHub whenever `tools/` changes.
- **On the TV.** In Sources, OK switches a feed on or off and ◀ ▶ moves it to another region.

Your feeds and regions are saved on the TV (`feeds-config.json`). The eight starting feeds are in [`Models.kt`](app/src/main/java/com/mailmirza/newsfeeds/data/Models.kt).

## Build

Every push to `main` triggers GitHub Actions. It runs the unit tests, builds the APK and attaches `NewsFeeds.apk` to a new GitHub Release.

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

Every update must be signed with the same key, or Android will refuse to install it over the existing app. Keep a backup of the keystore.

## Artwork

The app icon and TV banner are in [`docs/artwork`](docs/artwork).

## Tech

Kotlin · Jetpack Compose for TV · OkHttp · Coil (photos) · NanoHTTPD (phone page) · ZXing (QR codes) · Android's built-in XmlPullParser. Minimum Android 8.0 (API 26).

News content belongs to the respective publishers. This app only shows the headlines, short descriptions and photos their public feeds provide, and links back to the original articles.
