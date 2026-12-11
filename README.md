# Flexible checklist

This is a general checklist application. Checklist itself can be imported from any external file or just created/edited in the application. One checklist (Cessna172, Hebrew version) is already included in application - if you don't need it just delete it in a main screen.

Tap the **FlexiCList** title bar or choose **Help** from the main menu for a guide to using the app. Choose **Help format** for the Markdown checklist format.

## Checklists editing
Open the **⋮** menu beside a checklist and choose **Edit**. To remove it from your list, choose **Delete** and confirm.

## Checklist order
Open the **⋮** menu beside a checklist and choose **Move up** or **Move down**. The app remembers your order and adds new checklists at the end.

## Checklists creation
Choose **Create new checklist** from the app menu and enter a filename. Clear **Use topics** to create a single list. The app opens a template in the editor, where you can set the checklist title and add items.

## Checklists import
Save your checklist as a UTF-8 Markdown file (`.md`). In the app menu, choose **Import checklist from local file** and select it in Android’s file picker. FlexiCList saves a copy in its checklist list.

You can also share a Markdown checklist from another app. Choose **FlexiCList** in the Android share menu to import the file into your checklist list.

To view a checklist directly from a file manager, choose **Open with → FlexiCList**. The app opens it using a temporary copy. Shared and opened files can be up to 1 MiB.

If the file is online, choose **Import checklist from url** and paste a file or directory address. You can leave out the scheme. The app tries HTTPS first and retries over HTTP if the HTTPS connection is unavailable. On GitHub, use the **Raw** link to the file.

If the server publishes a directory listing, select a `.md`, `.markdown`, or `.txt` file or open a subfolder. The `..` entry at the top goes up one level and appears even when the directory has no matching files. Selected files must contain UTF-8 Markdown in the format below and be at most 1 MiB. Open **Help format** in the app menu to see a Markdown example.

```markdown
# Example Checklist

## Engine Settings

- Mixture - Lean
- RPM 1000 - Set

## Paperwork

- Logbook - Update
```

Use one `#` heading for the title and a `- ` bullet for each item. Group every item under `##` topic headings or put all the bullets directly under the title for a single list.

```markdown
# Example checklist without topics

- Mixture - Lean
- RPM 1000 - Set
- Logbook - Update
```

The first ` - ` in an item separates its description and action. An item with only a description can omit the action. The app displays the action on a separate line.

## Save or share a checklist

Open the **⋮** menu beside a checklist. Choose **Save as markdown** to pick where to save the `.md` file, or **Share as markdown** to send the file to another app.

You can open, edit, save, and share checklists already stored in the older format. Saving an edit writes Markdown.

## Checklist progress

Tap an item to mark it passed and jump to the next unchecked item, wrapping to the beginning if needed. When every item in the topic or single-layer checklist has passed, the app returns to the previous screen. **Forward** advances one item without changing progress and returns to the previous screen from the last item. A green frame and the **Passed (tap to uncheck)** button identify passed items. Tap the button to uncheck the item and advance.

Progress is saved between app sessions. The main screen shows a progress bar and a passed/total count across each whole checklist. On the topic list, the passed color fills each row from the left in proportion to the items passed, with the unchecked color on the right. Partly completed topics show a passed/total badge when item counts are enabled and open at the first unchecked item. A checklist without topics opens straight to its first unchecked item, or to its first item if all have passed. **Reset all** is at the top of the topic list or the item screen for a checklist without topics.

## Item appearance

Open **Settings** to change the item screen’s maximum font size, background color, and the text colors for descriptions and actions. Leave the size blank to use automatic sizing. Enter a hex value such as `#404080` or tap **Choose color** and select a swatch. Tap **Custom color** in the palette to adjust the hue, saturation, and brightness. Check the preview before saving.

Settings also lets you change the general list background and the colors used for unchecked and passed topics.

Turn off **Show item counts in topics** and tap **Save** to hide the count badges on the topic list.

By default, right-to-left items show **Forward** on the left and **Back** on the right. To keep **Back** on the left for every item, turn off **Swap Back and Forward for right-to-left text** in **Settings** and tap **Save**.

## Hands-free mode

On Android 7.0 or later, enable **Hands-free mode** in **Settings**, select English or Hebrew commands, tap **Save**, and allow microphone access. FlexiCList reads the description and action in the language of their text. When **Listening** appears, say **Back**, **Forward**, **Done**, **Repeat**, or **Uncheck**. Touch controls are available during reading and listening. The selected command language and its phrases are shown in Settings.

Say **Topics** to return to the topic list. Finishing a topic selects the next unfinished one. Say **Open topic** to enter it or use **Next topic** and **Previous topic** to change the selection.

Speech runs on the device with the models included in the APK.

## Build from an offline checkout

The repository includes Gradle 8.7, the Android Gradle plugin and Maven dependencies, and the speech models and native sources. Keep the `vendor/` directory with the checkout. The build reassembles the large files from their numbered parts and verifies the Gradle distribution and speech files against their pinned SHA-256 checksums.

Use a JDK 17 and an Android SDK for the build computer’s OS and CPU. The required SDK packages are `platforms;android-35`, `build-tools;34.0.0`, `ndk;28.2.13676358`, and `cmake;3.22.1`. Set `JAVA_HOME` and `ANDROID_HOME` to their locations. The Android SDK is a separate host installation. See the backup and redistribution terms for the SDK. [Android SDK terms, section 3](https://developer.android.com/studio/terms)

```sh
./gradlew --offline assembleDebug
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`. Use `gradlew.bat --offline assembleDebug` on Windows. Use `assembleRelease` to build an unsigned release APK.

### Build on a disconnected Linux x86-64 computer

Copy the Git bundle, the private Android SDK backup, and the portable JDK archive to the computer. For the supplied Linux x86-64 kit, set `kit` to the directory containing those files and run the following commands. Adjust the installation paths if needed.

```sh
kit="/path/to/offline-kit"
toolchain="$HOME/.local/share/flexiclist-build"
(cd "$kit" && sha256sum -c SHA256SUMS)
mkdir -p "$toolchain/android-sdk" "$toolchain/jdk-17"
tar -xzf "$kit/android-sdk-linux-x86_64.tar.gz" -C "$toolchain/android-sdk"
tar -xzf "$kit/OpenJDK17U-jdk_x64_linux_hotspot_17.0.19_10.tar.gz" \
    -C "$toolchain/jdk-17" --strip-components=1
git clone "$kit/flexiclist.bundle" flexiclist
cd flexiclist
export JAVA_HOME="$toolchain/jdk-17"
export ANDROID_HOME="$toolchain/android-sdk"
./gradlew --offline assembleDebug
```

To refresh a portable copy after committing changes, create a new bundle from the branch you want to transfer with `git bundle create /path/to/flexiclist.bundle HEAD "$(git branch --show-current)"` and regenerate the kit’s checksums.

## Licensing and privacy

See the [project license](LICENSE), [third-party notices](THIRD_PARTY_NOTICES.txt), and [privacy policy](PRIVACY.md). The privacy policy and license texts are also available offline under **About → Privacy and licenses**.

See [release materials](RELEASING.md) for the licensing questions that need to be resolved and the source files to provide with a public APK.

The bundled Hebrew Cessna 172 checklist is sample content. Follow the checklist and documentation for your specific aircraft and verify item status on screen when using voice commands.
