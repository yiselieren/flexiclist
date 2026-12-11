# Distributing FlexiCList

## License and sample checklist

The original project was published with the [GNU GPL version 2 text](LICENSE). The current APK includes AndroidX, Material Components, and other Apache License 2.0 code. The Free Software Foundation treats Apache 2.0 as compatible with GPLv3 and incompatible with GPLv2. Confirm the license grant for the combined APK before distributing it. If the original code is available only under GPLv2, changing its license requires authorization from its copyright holders. [Apache Software Foundation licensing guidance](https://www.apache.org/licenses/GPL-compatibility)

Confirm the author and redistribution terms for the Hebrew Cessna 172 sample contributed in the original source release before bundling it in a public release. Record the attribution and terms with the sample and the license notices.

## Source for the APK

Build each published APK from an identifiable source commit. Provide the complete corresponding source for that APK with equivalent access alongside the binary. Include the app source, resource files, scripts that build and package the app, native source archives in `vendor/speech`, and the matching source and notices for the libraries included in the APK. Preserve the upstream license notices and version identifiers. Tagging the APK’s exact build commit makes the source easy to identify. [GNU GPL FAQ on providing source](https://www.gnu.org/licenses/gpl-faq.html#SourceAndBinaryOnDifferentSites)

The [APK runtime inventory](LICENSES/Runtime%20dependencies.txt) lists the resolved Maven versions. Most upstream source artifacts are published as `-sources.jar` files at the same Google Maven or Maven Central coordinates. ConstraintLayout and its solver use the upstream [2.0.1 source release](https://github.com/androidx/constraintlayout/tree/2.0.1). The ONNX Runtime Android artifact has a Java source JAR and a [matching native release](https://github.com/microsoft/onnxruntime/tree/v1.23.2) with Android build instructions and pinned dependencies in `cmake/deps.txt`. Keep the corresponding native sources available with the release.

For the current dependency versions, the prepared `flexiclist-dependency-sources.tar.gz` under `.offline-kit/release-materials` includes the runtime source archives and a manifest of their origins and checksums. Pair it with a source archive made from a checkout of the commit that built the APK. Refresh the dependency archive if the packaged versions change.

```sh
git archive --format=tar.gz --output=flexiclist-source.tar.gz HEAD
```

The private Android SDK backup in `.offline-kit` is a host toolchain copy. Keep it separate from source and APK release downloads and follow the SDK’s redistribution terms. Use the published SDK packages to document the build prerequisites. [Android SDK terms](https://developer.android.com/studio/terms)

## Privacy policy

Keep the [privacy policy](PRIVACY.md) consistent with features in the published version. The APK includes it under **About → Privacy and licenses**. For a Google Play listing, publish the policy at a publicly accessible URL and complete the listing’s Data safety disclosures for the version you plan to distribute. [Google Play User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311)
