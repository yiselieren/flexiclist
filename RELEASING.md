# Distributing FlexiCList

## Native iOS target

The iOS source, build steps, feature differences, and test commands are
in the [iOS guide](ios/README.md). It uses Apple system frameworks with
no third-party packages. Its privacy policy and notices are bundled
separately from Android's documents. The checklist attribution and
permission checks below also apply to the iOS resources. Device signing
and public distribution are separate steps and are not configured here.

## License and bundled checklist

The original project was published with the [GNU GPL version 2 text](LICENSE). The APK links AndroidX, Material Components, and other libraries under the Apache License, Version 2.0. The Free Software Foundation treats Apache 2.0 as compatible with GPLv3 and incompatible with GPLv2. Confirm a compatible license grant for the combined APK before public distribution. If the original app code is licensed under GPLv2 only, obtain authorization from its copyright holders to change the license. [Apache Software Foundation licensing guidance](https://www.apache.org/licenses/GPL-compatibility)

Confirm the authors and redistribution terms for the [bundled Cessna 172 checklists](app/src/main/res/raw) and record the applicable attribution and licenses before distributing them. Keep each attribution with its checklist and the other release notices.

## Matching source

Publish each signed APK alongside its complete corresponding source with equivalent download access. Include the app source and resources, the build and packaging scripts, and the matching source and license notices for the libraries included in that build. Identify the exact build commit in the release. Keep private signing keys and local toolchain backups outside the release archive. [GNU GPL FAQ on offering source](https://www.gnu.org/licenses/gpl-faq.html#SourceAndBinaryOnDifferentSites)

Generate the app source archive from the commit used to build the APK. Run the following command from a checkout of that commit.

```sh
git archive --format=tar.gz --output=flexiclist-source.tar.gz HEAD
```

The [runtime dependency inventory](LICENSES/Runtime%20dependencies.txt) identifies the versions for this APK. The local `.offline-kit/release-materials/master/flexiclist-master-dependency-sources.tar.gz` contains the matching Maven source JARs and the ConstraintLayout 2.0.1 source release, with origin URLs and checksums. Verify the inventory against the build. Before publishing, include any source resources or build scripts omitted from those JARs from the upstream revisions for the resolved versions. [AndroidX release notes and commit links](https://developer.android.com/jetpack/androidx/versions) · [Material Components 1.12.0 source](https://github.com/material-components/material-components-android/tree/1.12.0) · [ConstraintLayout 2.0.1 source](https://github.com/androidx/constraintlayout/tree/2.0.1)

Install the Android SDK from its official distribution for building. Its tools are governed by their applicable license terms. [Android SDK terms](https://developer.android.com/studio/terms)

## Privacy and Google Play

Keep the [privacy policy](PRIVACY.md) current for the build being distributed. It is packaged in the APK under **About → Privacy and licenses**. For Google Play, publish it on a public web page and submit its URL and the Data safety form in Play Console. Account for URL requests and redirects, HTTP fallback, Android backup, and the user-selected file providers and sharing destinations when completing the form. [Google Play User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311) · [Data safety guidance](https://support.google.com/googleplay/android-developer/answer/10787469)
