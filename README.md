# Saqi-e-Kausar (ساقیِ کوثر)

**[Download the app](https://github.com/wajuayaan-ui/Saqi-e-Kausar/releases/latest/download/Saqi-e-Kausar.apk)** · [Website](https://wajuayaan-ui.github.io/Saqi-e-Kausar/) · [Privacy policy](https://wajuayaan-ui.github.io/Saqi-e-Kausar/privacy.html)

Free Android app with quotes of the 14 Masoomeen (a.s.) in Urdu, with Arabic and sources. One at 7 AM and one at 9 PM, in every time zone. Works offline and updates itself.

<img src="docs/screenshots/1-today.png" width="230" alt="Today's quote"> <img src="docs/screenshots/3-night.png" width="230" alt="Dark theme"> <img src="docs/screenshots/2-masoomeen.png" width="230" alt="The 14 Masoomeen">

# For the developer

The signing key lives only in the repository secrets `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`. Never upload it. Phones accept updates only if they are signed with this key.

## Add or correct quotes (no app update needed)

1. Edit `content/quotes.json` on GitHub.
2. Add a line in the same format. `m` is the number of the Masoom, 1 to 14. Every `id` must be new and unique. Never reuse or change an old `id`.
3. Raise `version` by 1. Phones ignore the file if you forget this.
4. Commit, and check that the build in **Actions** is green. If the file has a mistake the build fails, and phones refuse the file and keep their old quotes.

Phones look for new quotes about once a day, and when the app is opened.

## Release a new app version

1. Raise both `versionCode` and `versionName` in `app/build.gradle`.
2. Write what changed in `docs/whats-new.txt`. The app shows the first line.
3. Commit to `main`. GitHub tests, signs and publishes it, and phones find it within about a day.

The Play Store file (`.aab`) is in the build's artifacts under Actions. That version leaves updates to the Play Store.
