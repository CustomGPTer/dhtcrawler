<p align="center"><img src="screens/dhtcrawler-icon.svg" width="96" height="96" alt="DHT Crawler icon"></p>

<h1 align="center">DHT Crawler</h1>

<p align="center"><b>A private torrent catalogue that builds itself.</b><br>A free Android app. No adverts, no tracking.</p>

<p align="center"><a href="https://torusapps.com/dhtcrawler/"><b>Download DHT Crawler APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/dhtcrawler/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/dhtcrawler-1.webp" width="220" alt="DHT Crawler screen 1"> <img src="screens/dhtcrawler-2.webp" width="220" alt="DHT Crawler screen 2"> <img src="screens/dhtcrawler-3.webp" width="220" alt="DHT Crawler screen 3"></p>

## Open source

DHT Crawler is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`DHTCrawler/`](DHTCrawler/) folder.
- **How it is secured:** [SECURITY.md](SECURITY.md) explains what it protects against and how.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds DHT Crawler from this code and confirms the published APK matches it file for file (apart from its signature).
- **Forks are welcome,** but they must keep the credit "Based on DHT Crawler by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK (platform 35, build tools 37.0.0):

```
cd DHTCrawler
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease
python3 ../.github/verify_apk.py DHTCrawler.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without a `keystore.properties` file the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

## About DHT Crawler

DHT Crawler keeps a searchable catalogue of torrent names, sizes and file lists on your phone. Add your own, or switch on the background crawler and it fills itself from the public DHT.

### Finding

- **Background crawler:** Off until you switch it on. Runs with a notification you can stop from at any time, and picks up again after a restart if you left it on.
- **Your own imports:** Add .torrent files and magnet links. Every file is checked before it is saved.
- **Availability checks:** Ask the DHT how many people are sharing one entry, only when you tap Check.

### Your rules

- **When it runs:** Wi-Fi only, any allowed connection, or Wi-Fi and charging. Optional VPN-only mode.
- **Gentle on the phone:** Gentle, Normal, Fast or Extra fast speed. Pauses for Battery Saver and low battery, with a daily mobile-data limit.
- **What it keeps:** Adult content and your blocked keywords skipped by default. A storage limit that never removes favourites or your own imports.
- **How far it searches:** Choose how many DHT nodes the crawler keeps in touch with, from 1,000 to 50,000 (10,000 to start).

### Keeping it

- **Search that works:** Whole words, word starts, phrases and words to leave out. Filter by type, size, seeds, how new and quality (4K, HDR, x265 and more), sort by seeds or size, and save searches that tell you about new finds.
- **Tidy results:** Site adverts trimmed from names, the 4K and 1080p copies of one episode grouped together, and junk hidden. The original name is always kept.
- **English titles:** Russian, Chinese and Japanese names shown in English, translated on your phone, and found with English words in Search.
- **Export and back up:** Export a search, your favourites or everything as a web page you can search offline, a spreadsheet, a magnet list or a database backup that opens on a computer and moves to another phone. Passphrase-encrypted backups too.
- **App lock:** An optional PIN with fingerprint or face unlock, and screens hidden from screenshots while it is on.

> **Please read before you download:** Some uses of DHT Crawler can break the law. [What the law says](https://torusapps.com/law/#dhtcrawler).

## Download the DHT Crawler APK

- **Official download:** [torusapps.com/dhtcrawler](https://torusapps.com/dhtcrawler/), where you confirm you have read the note above before the APK downloads.
- **Needs:** Android 10 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Internet access |
| :---: | :---: | :---: |
| None | None | Yes |

Full details: [privacy policy](https://torusapps.com/dhtcrawler/privacy/) and [terms of use](https://torusapps.com/dhtcrawler/terms/).

---

DHT Crawler is developed by Jonathan Jackson, is open source under GPL-3.0, and is one of the free Android apps at [Torus Apps](https://torusapps.com/), all with no adverts and no tracking. Questions: [hello@torusapps.com](mailto:hello@torusapps.com).

If it's useful to you, you can [buy me a coffee](https://torusapps.com/coffee?from=github). Even one helps, and nothing is ever locked.
