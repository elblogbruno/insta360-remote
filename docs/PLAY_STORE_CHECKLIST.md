# Google Play Store Publishing Checklist — InstaRemote (`dev.i360remote`)

Everything technical inside the codebase is ready for Google Play (Android Mobile + Wear OS). Here is the exact step-by-step guide to generate your signed `.aab` bundles and complete Play Console submission.

---

## 1. Create Your Upload Keystore (One-Time)

Run once from the repository root (keep the `.jks` file backed up safely — never commit it to git):

```bash
keytool -genkeypair -v -keystore instaremote-upload.jks -alias instaremote -keyalg RSA -keysize 2048 -validity 10000
```

Then copy `keystore.properties.example` to `keystore.properties` (already in `.gitignore`) and fill in your passwords:

```properties
storeFile=../instaremote-upload.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=instaremote
keyPassword=YOUR_KEY_PASSWORD
```

---

## 2. Build Signed Android App Bundles (`.aab`)

```bash
./gradlew bundleRelease
```

Outputs ready for Google Play Console:
- **Phone track (`versionCode = 100001`):** `app-mobile/build/outputs/bundle/release/app-mobile-release.aab`
- **Wear OS track (`versionCode = 200001`):** `app-wear/build/outputs/bundle/release/app-wear-release.aab`

> Note: Keeping `100xxx` for Mobile and `200xxx` for Wear OS guarantees Google Play accepts both `.aab` files under the shared `applicationId = "dev.i360remote"`.

---

## 3. Store Listing Assets (Already Prepared)

- **App Icon (512×512 PNG):** `docs/store/icon-512.png`
- **Feature Graphic (1024×500 PNG):** `docs/store/feature-graphic-1024x500.png`
- **Phone Screenshots (Android):** `docs/screenshots/mobile-camera-v2.png`, `mobile-activity.png`, `mobile-devices.png`
- **Wear OS Round Screenshots:** `docs/screenshots/wear-video.png`, `wear-main.png`, `wear-telemetry.png`
- **Privacy Policy URL:** `https://instaremote.app/privacy.html`

---

## 4. Play Console Declarations (Copy-Paste Ready)

### A. Data Safety
- **Does your app collect or share any of the required user data types?** → **No** (all GPS coordinates, Bluetooth traffic, and optional `.m4a` audio stay strictly on-device or are sent directly to the user's own camera over local BLE; no server collection, no third-party SDKs).

### B. Foreground Service Permissions
Google Play requires a brief justification (and a short screen-recording demo video) for the foreground service types declared in `core-runtime`:
- **`location` (`FOREGROUND_SERVICE_LOCATION`):** *"Streams live GNSS/GPS coordinates over Bluetooth LE to the user's connected Insta360 camera while recording outdoor activities (cycling, hiking, motorcycling) with the screen locked."*
- **`connectedDevice` (`FOREGROUND_SERVICE_CONNECTED_DEVICE`):** *"Maintains the active Bluetooth LE GATT control connection to the user's Insta360 camera so recording state and shutter commands stay responsive while the screen is off."*
- **`microphone` (if declared / optional):** *"Records optional local AAC (.m4a) audio from the user's phone or connected external microphone synchronized with the active camera recording session."*

### C. Wear OS Release Track
1. In Play Console, go to **Setup → Advanced settings → Release types** and add **Wear OS**.
2. Upload `app-wear-release.apk` / `app-wear-release.aab` (`versionCode = 200001`) to the **Wear OS** track.
3. Upload the 3 round Wear OS screenshots from `docs/screenshots/wear-*.png`.
4. Note for reviewers: Mention that **Simulation Mode** is available in Settings so reviewers can test all camera controls and rotating bezel / touch mode switching without physical Insta360 hardware.

### D. In-App Purchase (`InstaRemote Pro` — One-Time Unlock)
1. In Play Console, go to **Monetize → Products → In-app products → Create product**.
2. Set **Product ID** to exact string: `instaremote_pro`
3. Set Name (`InstaRemote Pro`), Description (`Unlock Wake-on-BLE, synced external microphone audio, and GPX/CSV export forever — one-time purchase.`), and Price (`4.99 €` launch price).
4. Activate the product so Google Play Billing returns live localized pricing inside the app.

### E. Personal Developer Account Requirement (Google Policy)
- If your Google Play Developer account is a **personal account created after Nov 2023**, Google requires a **Closed Testing track with at least 12 opted-in testers for 14 continuous days** before granting Production access.
- Do **not** include external donation links (Ko-fi) inside the Android/Wear OS APK UI if you publish on Google Play (keeping Ko-fi on `instaremote.app` and GitHub is completely fine).
