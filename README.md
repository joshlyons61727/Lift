# Lift

A personal workout tracker for Android with a 1970s iron-gym look. Everything you log stays on your phone: there is no account and no cloud.

## Install or update

1. On your Android phone, open **https://github.com/joshlyons61727/Lift/releases/latest/download/Lift.apk**
2. When the download finishes, open `Lift.apk`. The first time, Android asks you to allow installs from your browser.
3. Tap **Install** (or **Update**). Updating keeps all your workouts.

Lift also tells you on its front page when a newer version is ready.

## Your data

- Workouts, templates, schedule and settings are saved in the app's own storage on the phone.
- **Settings → Your data → Automatic backups** saves a backup file to a folder you choose every time you log. Keep this on: uninstalling Lift, or clearing its storage, erases its data.
- **Back up to a file** and **Restore from backup** move everything between phones or from the original web version of Lift.
- The only thing Lift uses the internet for is checking this page for a newer version.

## How it's put together

| Folder | What's in it |
|---|---|
| `www/` | The whole app: one web page (`index.html`) plus the lift videos, photos and icon in `www/media/` |
| `android/` | The Android wrapper ([Capacitor](https://capacitorjs.com)) and a small helper (`LiftNativePlugin.java`) for saving files, backup folders and the back button |
| `.github/workflows/build.yml` | Builds `Lift.apk` and publishes a release whenever the app changes |

To build it yourself: `npm ci`, `npx cap sync android`, then `cd android && ./gradlew assembleRelease` (needs Node 22, JDK 21 and the Android SDK). The display font, Alfa Slab One, is downloaded during the GitHub build into `www/fonts/`.

The signing key in `android/app/lift-release.jks` is kept in this repository so every build can update the one before it. It only proves that an APK came from this project's build; don't install a "Lift" APK from anywhere but this page.
