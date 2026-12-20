# DHT Crawler security

This page explains what DHT Crawler does on the network and how it protects your catalogue, in plain terms.

## On the network

- **Ordinary DHT node.** The crawler joins the public BitTorrent DHT as an ordinary node and fetches only each torrent's description (its info dictionary), which is checked against its hash before it is saved (`CrawlEngine.kt`, `Bencode.kt`).
- **Nothing about other people is kept.** Node and peer addresses are held in memory only and never saved. A fresh random node ID and peer ID are used for every run, and no client name or version is sent.
- **You decide when it runs.** The crawler is off until you switch it on, and can be limited to Wi-Fi, charging or a VPN.

## On the phone

- **App lock.** An optional six-to-twelve-digit PIN, stored only as a PBKDF2-HMAC-SHA256 hash (210,000 rounds, random salt), with growing waits after wrong tries and optional fingerprint unlock.
- **Encrypted backups.** Backups are encrypted with AES-256-GCM using a key derived from your passphrase with PBKDF2-HMAC-SHA256 (210,000 rounds).
- **Screens are hidden** from screenshots and the recent-apps preview, and Android backup is switched off.

The catalogue itself is kept in the app's private storage. The lock protects the app; it does not separately encrypt the catalogue (DHT Crawler Pro does).

## Permissions

Internet (the DHT), notifications, running in the background while the crawler is on, start at boot (only if you left the crawler on) and fingerprint (optional). No adverts, no trackers, no analytics, no location.

## Check the APK matches this code

Every release is checked automatically: the **Verify release** workflow builds DHT Crawler from this source and compares every file inside the published APK with its own build. The only files allowed to differ are the signature files, which only the original signing key can make. You can run the same check yourself with `.github/verify_apk.py`.

## Reporting a problem

If you find a security problem, please email **hello@torusapps.com** with "DHT Crawler security" in the subject, rather than opening a public issue. Reports are read by the developer, and confirmed issues are fixed and credited (with your permission) on torusapps.com.
