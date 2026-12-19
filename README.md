# PoseCam

Android companion app for the BiomeBot Minecraft mod's full-body tracking. The phone camera runs MediaPipe
Pose Landmarker (33 landmarks, no ARCore needed) and streams them to your PC over local Wi-Fi (UDP).

## Use
1. Phone and PC on the same Wi-Fi.
2. Find the PC's IP: `ip -4 addr show` (look for `192.168.x.x` on your Wi-Fi interface).
3. Allow the UDP port through the PC firewall (CachyOS uses ufw):
   `sudo ufw allow from 192.168.1.0/24 to any port 7777 proto udp`
4. In PoseCam: **Settings**, enter the PC IP and port (default 7777), go back, press **Start**.
5. In Minecraft: **F8** turns tracking on, **F9** recenters (face the camera, stand straight), **F10** shows the debug HUD.

Place the phone 2–3 m away so your whole body is visible. Single-camera depth is weak: the
*Depth sensitivity* setting scales forward/back motion.

### Settings
| Setting | What it does |
|---|---|
| PC IP / port | where the UDP packets go |
| Smoothing | exponential smoothing on the phone (the mod adds a One Euro filter on top) |
| Depth sensitivity | multiplies the z (toward/away) axis |
| Deadzone | changes smaller than this are ignored (stops jitter) |
| Mirror / invert X Y Z | swap left and right, or flip an axis if your setup is reversed |

### Packet format (big-endian, 544 bytes)
`"PTRK"` magic (int), sequence number (int), phone time in ms (long), then 33 × (x, y, z, visibility) floats.
x/y/z are MediaPipe *world* landmarks in metres, centred on the hips (x = image right, y = down, z = away from the camera).

## Build
Needs JDK 21 and the Android SDK (platform 37.2).
```
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # packet layout, mirror/deadzone, version codes
```
The APK contains 64-bit ARM code only (almost every phone since 2017).

## Releases and auto-update
Push a tag like `v1.2.3` and GitHub Actions builds a **signed** release APK and publishes it to Releases
with auto-generated notes. The app checks the latest release on launch and from *Settings → Check for updates*,
shows the changelog, downloads the APK with a progress bar, and opens the installer.
"Skip this version" hides that release from the automatic check.

```
git tag v1.2.3 && git push origin v1.2.3
```
versionCode is derived from the tag (`1.2.3` → `1002003`), so every tag must be higher than the last.

### Signing key (one time)
Android only installs an update if it is signed with **the same key** as the installed app. Lose the key and every
user has to uninstall and reinstall. Create it once and back it up somewhere safe (not in this repo):
```
keytool -genkeypair -v -keystore posecam-release.jks -alias posecam -keyalg RSA -keysize 4096 -validity 36500
```
Add it to the repo as GitHub Secrets (Settings → Secrets and variables → Actions), or with the gh CLI:
```
base64 -w0 posecam-release.jks | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PASSWORD     # paste when asked
gh secret set KEY_ALIAS --body posecam
gh secret set KEY_PASSWORD          # paste when asked
```

### Limitations
- Android always shows its own install confirmation: the app can prompt and download, never install silently.
  The first time, Android asks you to allow PoseCam to "install unknown apps".
- The update check uses the public GitHub API (60 requests per hour per IP without a token); the app reports the
  rate limit instead of failing silently.
- **Private repo:** the API and asset downloads would need a GitHub token baked into the app, and anyone with the APK
  could extract it. Keep this repo (or at least a releases-only repo) public instead.
