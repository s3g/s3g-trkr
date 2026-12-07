# AYN Thor audio profile

For AYN Thor Android 13 build `Thor_V1.0.0.377_20260206_165408_user`.

## Thor Audio app

Open **Thor Audio** and choose **Bypass EQ** or **Factory audio**. With
guided switching enabled, the app opens AYN's root script picker and selects
the corresponding bundled script. Tap **Run** in the AYN dialog. Factory
audio restarts the Thor. After applying bypass, press Back to return to the
app and see its 48 kHz AudioTrack check. On the headphone jack, the check
highlights the matching profile. Other outputs show the measured audio path
with both profile buttons available.

To enable guidance, choose **Set up guided switching** in the app, then
enable **Thor Audio** in Android Accessibility. The app navigates the English
Thor Settings and system file picker during a profile selection. In manual
mode, open **Run script as Root** and choose **Thor Audio** from the picker
menu to find both bundled scripts.

Build and install the companion from the repository root using Android
Platform 34, Build Tools 34.0.0 and JDK 17.

```sh
bash scripts/thor-audio-profile/build-app.sh
adb install -r build/thor-audio.apk
```

## Switch audio profiles with the standalone scripts

Stop playback, then open **Settings → Thor settings → Run script as Root**.
In the file picker, open **AYN Thor → Download → s3g-thor-audio-profile**.
Select one of these scripts and press **Run**.

- **Wired EQ bypass.sh** restarts Android audio. This releases the system EQ
  registered by Thor Settings until that service or Android restarts. Reopen TRKR or NOUT
  after the audio service restarts. `status.txt` records the last bypass result.
- **Factory audio restart.sh** restarts the Thor so AYN Settings can register
  its EQ again. The normal Android **Restart** action restores it as well.

The bypass affects the system output mix for the session, including the speakers.
A restart also restores the speaker EQ controls. The Audiohub's 96 kHz
four-channel FAST output already had an empty effect chain in the factory NOUT
test.

## Install the scripts

Copy the three profile files together into `Download/s3g-thor-audio-profile`
on the Thor, or use ADB from the repository root.

```sh
adb shell mkdir -p /sdcard/Download/s3g-thor-audio-profile
adb push scripts/thor-audio-profile/apply \
  'scripts/thor-audio-profile/Wired EQ bypass.sh' \
  'scripts/thor-audio-profile/Factory audio restart.sh' \
  /sdcard/Download/s3g-thor-audio-profile/
```

## Check the output

Play a pattern, then use `adb shell dumpsys media.audio_flinger` to inspect
the active track and its effect chain. On the wired jack, TRKR obtained a
48 kHz FAST track with a 384-frame buffer after detaching the AYN EQ. The
factory restart restored the EQ and the regular 960-frame track. With the
bypass active, the Novation Audiohub 2x4 used FAST at 48 kHz stereo (384 frames)
and 96 kHz quad (1,920 frames). Both USB runs had the EQ detached. For a
repeatable load, use [TRKR Performance Test](../../docs/building.md#performance-test-apk).
Separate analog capture is needed for pad-to-output timing.
