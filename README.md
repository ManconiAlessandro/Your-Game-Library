# 🎮 MyGameLibrary

> Fork of [Your Game Library](https://github.com/Vagabond1314/Your-Game-Library) by Vagabond1314, modified since December 2026 and distributed under GPL-3.0. See [NOTICE](NOTICE.md) for the changes. Not affiliated with the original author.

A clean, modern, and open-source Android application to track your video game collection, manage your backlog, log playtime, and analyze your gaming statistics.

![Android](https://img.shields.io/badge/Platform-Android-green.svg)
![License](https://img.shields.io/badge/License-GPLv3-blue.svg)

---

## 🌟 Features

* **🎯 Backlog Management:** Keep your gaming collection structured across three primary statuses:
  * **Playing:** Keep track of titles you are currently working through.
  * **Planned:** Manage your upcoming backlog so you never forget what to play next.
  * **Beaten:** Organize all the games you've finished.
* **⭐ Reviews & Playtime Logging:** Log total hours spent, add personal ratings, and write detailed reviews for games you've completed.
* **🔍 IGDB Integration:** Effortlessly search and import game metadata, release dates, and high-resolution cover art powered by the **IGDB API**.
* **📝 Manual Game Entry:** Add custom or indie games manually if they aren't available online.
* **🎨 Custom Lists:** Create personalized game lists, assign custom cover art, and pick unique theme colors for each list.
* **🎡 Backlog Spinner Wheel:** Indecisive about what to play next? Spin the interactive wheel to randomly pick a game from your collection.
* **📊 In-Depth Statistics:** Visualize your gaming habits with comprehensive insights:
  * Total hours played and total games completed.
  * Most played genres in your library.
  * Achievement tracking.

---

## 📷 Screenshots

| Playing Screen | Game Details | Statistics |
| :---: | :---: | :---: |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1785144159939.png" width="250" /> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1785144159911.png" width="250" /> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1785144159838.png" width="250" /> | *Add screenshot here* | *Add screenshot here* |

---

## 🛠️ Building from Source

To build this app locally using Android Studio or the command line:

1. Clone this repository and open its folder.

2. Build the APK (on Windows, use `gradlew.bat`):

   ```bash
   ./gradlew assembleRelease
   ```

3. The unsigned APK is in `app/build/outputs/apk/release/`: sign it with your own key before installing it.

---

## 🔑 API keys

The app and its source code contain no API keys. Enter your own in **Settings → API keys**:

* **IGDB** (Explore and game details, free): register an application in the [Twitch developer console](https://dev.twitch.tv/console/apps) with redirect URL `http://localhost` and client type *Confidential*, then copy its Client ID and a new Client Secret.
* **Steam** (only for Steam Sync): get a [Steam Web API key](https://steamcommunity.com/dev/apikey). It is tied to your account: do not share it.

The keys stay on the phone and are left out of its backups. Never commit them.

---

## 🔌 Credits

* Original app: [Your Game Library](https://github.com/Vagabond1314/Your-Game-Library) by Vagabond1314.
* Game data and cover images: [IGDB](https://www.igdb.com) (Internet Game Database).

## 📄 License

GNU General Public License v3.0, with no warranty: see [LICENSE](LICENSE).
