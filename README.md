# Websiter

Upload a website (a .zip or a folder) and get back an Android APK. See [PLAN.md](PLAN.md).

## Use it

1. Create a fine-grained GitHub token for this repo only: **Contents: read and write**, **Actions: read**.
2. Open `builder/index.html` in a browser.
3. Pick your site, type the app name, press **Build APK**.
4. Download `app.apk` from the release it links to.

The site needs an `index.html` and must be static (no server-side code).

## Signing key (needed to update an installed app)

Without one, every build is signed with a throwaway key, so a new build only installs after uninstalling the old one. To keep one key:

    keytool -genkeypair -keystore key.jks -alias websiter -keyalg RSA -keysize 2048 -validity 10000
    base64 -w0 key.jks

In the repo's Settings > Secrets and variables > Actions, add `KEYSTORE_BASE64` (the output above), `KEYSTORE_PASSWORD` and `KEY_ALIAS` (`websiter`). Keep `key.jks` safe and never commit it.

## Parts

- `builder/` upload page
- `template/` Kotlin WebView app that your site goes into
- `scripts/prepare.py` checks the upload and puts it into the template
- `.github/workflows/build.yml` builds and releases the APK
