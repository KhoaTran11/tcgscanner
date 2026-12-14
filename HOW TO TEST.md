# Card Price Scanner: how to run it on your computer

Everything below keeps the big downloads on your **F: drive**. The first setup downloads about 5–10 GB in total: Android Studio, the Android SDK, Gradle files and an emulator image.

## 1. Install Android Studio on F:

1. Download Android Studio from developer.android.com/studio (the Windows installer).
2. When the installer asks for a location, choose `F:\Setting folder\Android\Android Studio`.
3. **Before you open Android Studio**, point its download folders at F:
   - Press Start and type **"Edit environment variables for your account"**.
   - Under *User variables*, click **New** and add these three:

     | Variable name      | Value                                   |
     |--------------------|-----------------------------------------|
     | `GRADLE_USER_HOME` | `F:\Setting folder\Android\.gradle`     |
     | `ANDROID_USER_HOME`| `F:\Setting folder\Android\.android`    |
     | `ANDROID_AVD_HOME` | `F:\Setting folder\Android\.android\avd`|

   - Click OK, then sign out and back in (or restart) so Windows picks them up.
4. Open Android Studio. In the setup wizard choose **Custom** and set the **Android SDK location** to `F:\Setting folder\Android\Sdk`.

## 2. Open the project

1. In Android Studio: **File → Open** and pick `F:\Setting folder\Claude\CardPriceScanner`.
2. Wait for **Gradle sync** to finish (bottom status bar). The first time takes 5–15 minutes.
3. If Android Studio offers to **upgrade the Android Gradle Plugin**, accept it.
4. If there are red errors, copy the error text into the Claude chat and it can fix them.

## 3a. Test on your Android phone (best: real camera)

1. On the phone: **Settings → About phone → tap "Build number" 7 times** to turn on Developer options.
2. **Settings → System → Developer options → turn on USB debugging.**
3. Plug the phone into the computer with a USB cable and tap **Allow** on the phone.
4. In Android Studio, pick your phone from the device list at the top, then press the green **Run ▶** button.
5. The app installs and opens. It stays on your phone afterwards.

## 3b. Test on the computer only (emulator + webcam)

1. **Tools → Device Manager → + (Create Virtual Device)**.
2. Pick **Pixel 8**, then a system image with **API 35** ("x86_64").
3. On the last page click **Show Advanced Settings**, then set **Camera → Back: Webcam0**.
4. Finish, select the new device at the top and press **Run ▶**.
5. Hold a card up to your webcam with the **set code** (e.g. `MACR-EN036`, under the picture on the right) inside the green box, wait for "Found", then tap the big green button.

No webcam? Drag a photo of a card onto the emulator window. That saves it to the emulator's photos. Then tap the **photo button** (bottom left) in the app and pick it.

If the emulator won't start, turn on **Windows Hypervisor Platform**: Start → "Turn Windows features on or off" → tick *Windows Hypervisor Platform* → restart.

## 4. Things to try

- Type `MACR-EN036` in the search box and press search.
- Type a name like `Ash Blossom` (partial names work).
- On the price screen, tap different **printings** and the **1M / 3M / 6M / 1Y** tabs.

## How it works

| Part | Where it comes from |
|---|---|
| Reading the card | Google ML Kit text recognition, on the phone, free. It reads the set code. |
| Card + TCGplayer price | YGOPRODeck free API (`tcgplayer_data=true` gives the price per printing) |
| Troll and Toad price | Their store's search feed. Best effort, may break if they change their site. |
| Price chart | yugiohprices.com if it is still updated; otherwise the app saves the price each day you check a card, so the chart fills up over time. |

Code map: `app/src/main/java/au/cardprice/scanner/`
- `camera/` reads the set code from the camera
- `data/` handles price sources and saved history
- `ui/` holds the screens (style C, "Market Terminal")
- `AppViewModel.kt` is the app logic
