# EduPulse for Android

EduPulse builds a personal dashboard automatically from WhatsApp notification previews. Each identified conversation has its own severity trend, flagged messages, topic summaries, and optional high-severity alerts. WhatsApp exports are unnecessary.

## Build and connect

1. Start the analysis API with an `API_KEY` in the repo's `.env`. For a local test, bind it to the computer's loopback interface. The first analysis may take longer while the Python models load.

   ```powershell
   python -m pip install -r requirements.txt
   python -m uvicorn api.main:app --host 127.0.0.1 --port 8000
   ```

2. Build with JDK 17, Android SDK Platform 35 and Build Tools 35.0.0 installed. Set `ANDROID_HOME` to that SDK or select it in Android Studio. The app supports Android 11 and later.

   ```powershell
   cd android
   .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
   ```

3. Connect an Android phone with USB debugging enabled. From `android/`, install the APK and forward the local API port with Android SDK Platform Tools.

   ```powershell
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   adb reverse tcp:8000 tcp:8000
   ```

4. Open EduPulse. Choose **Connect server**, enter `http://127.0.0.1:8000` and your `API_KEY`, and select **Connect and enable**. Use `http://10.0.2.2:8000` from an Android emulator. For devices outside development, enter your deployed HTTPS server URL.
5. Select **Grant notification access**, then turn on access for EduPulse in Android settings. Receive a new WhatsApp text notification from each of two groups. You can open each identified group and enable its high-severity alerts.

For sideloaded APKs, Android may require an additional **Allow restricted settings** step in EduPulse's App info before granting notification access. [Android restricted settings](https://support.google.com/android/answer/12623953)

## Data and coverage

- The app keeps captured messages, group names, sender names, scores, and alert preferences in its private storage. While monitoring is enabled, it sends captured text to the configured server. Topic analysis sends up to 100 recent analyzed messages from one conversation at a time. The supplied API stores no message history.
- For long previews, the app keeps the captured text and labels scores based on an excerpt. Message rules still scan the full captured text.
- The dashboard counts messages captured from notifications. It skips summaries and does not have access to WhatsApp history. If a notification contains readable messages but no conversation identifier, its messages appear under **Unassigned**.
- The app shows the time of the last capture and the number of analyzed messages. It queues captured messages when the server is unreachable and retries in the background. Use **Settings → Pause** to stop monitoring and **Clear history** while paused to remove local data.
- The debug APK is for testing. A public rollout needs a hosted HTTPS service, user authentication suitable for public clients, and a release signing setup.
