# Saqi-e-Kausar (ساقیِ کوثر)

Android app. Quotes of the 14 Masoomeen (a.s.): one in Urdu at 7 AM and one at 9 PM (users can change the times), with Arabic and source. Works offline and in every time zone.

## First setup (once)

1. Create a **public** GitHub repository named `Saqi-e-Kausar` under `wajuayaan-ui`. The app downloads quotes from this exact address.
2. Upload everything in this folder to the `main` branch, including the hidden `.github` folder.
3. In the repository open **Settings > Secrets and variables > Actions** and add two secrets from your signing key file: `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`.
4. Open **Actions > Build app > Run workflow**. When it finishes, download `Saqi-e-Kausar`. It holds the APK (for your phone) and the AAB (for the Play Store).
5. For the privacy policy link, open **Settings > Pages**, choose branch `main` and folder `/docs`. The link is `https://wajuayaan-ui.github.io/Saqi-e-Kausar/privacy.html`.

Never upload the signing key to GitHub. If you lose it, updates get difficult.

## Add or correct quotes (no app update needed)

1. Edit `content/quotes.json` on GitHub.
2. Add a line in the same format. `m` is the number of the Masoom, 1 to 14. Every `id` must be new and unique. Never reuse or change an old `id`.
3. Raise `version` by 1. Phones ignore the file if you forget this.
4. Commit, and check that the build in **Actions** is green. If the file has a mistake the build fails, and phones refuse the file and keep their old quotes.

Phones look for new quotes about once a day, and when the app is opened.

## Release a new app version

Raise both `versionCode` and `versionName` in `app/build.gradle`, commit, then upload the new AAB to the Play Store.
