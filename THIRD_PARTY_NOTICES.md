# Third-party notices

s3g TRKR is distributed under the [BSD 3-Clause License](LICENSE).
The components below retain their own license terms and notices.

## IBM Plex Mono

The app includes the Regular and Medium fonts, and the manual uses Regular.
Copyright © 2017 IBM Corp., with reserved font name “Plex”. The fonts are
distributed under the SIL Open Font License 1.1.
[App font license](assets/fonts/OFL.txt) · [Manual font license](docs/assets/fonts/OFL.txt)

## Shizuku API

The Thor APK bundles the Shizuku API, provider, shared, and AIDL libraries
(version 13.1.5) for the optional USB MIDI switch. Copyright © 2021 RikkaW.
The libraries use the [MIT License](assets/licenses/Shizuku-API-LICENSE.txt).
[Shizuku API source](https://github.com/RikkaApps/Shizuku-API)

## FluCoMa Core

Optional onset analysis uses FluCoMa Core’s MelBands and supporting tensor
headers. Copyright University of Huddersfield. BSD 3-Clause.
The standard source build looks for the copy in the sibling s3g Thru repository.
APK builds using it include the supplied license in
`assets/licenses/FluCoMa-LICENSE.txt`.
[FluCoMa Core](https://github.com/flucoma/flucoma-core) · [Reference source and license](https://github.com/s3g/s3g-thru/tree/f57f032e37b4ca5f1ebc04780d80bd0c0dbf8c6d/third_party/flucoma-core)

## Eigen

The optional FluCoMa analysis uses Eigen headers with `EIGEN_MPL2_ONLY`.
Eigen is primarily licensed under MPL 2.0, with identified files under
other terms. The reference headers are Eigen 3.4.0. APK builds using Eigen
include the license files supplied with those headers in
`assets/licenses/Eigen-COPYING.*`.
[Eigen source and licenses used by the reference build](https://github.com/s3g/s3g-thru/tree/f57f032e37b4ca5f1ebc04780d80bd0c0dbf8c6d/third_party/eigen)

## Android NDK runtime

The APK statically links the Android NDK’s LLVM C++ runtime. APKs built with an
NDK that provides `NOTICE.toolchain` include it under
`assets/licenses/Android-NDK-NOTICE.toolchain.txt`.
[Android NDK C++ support](https://developer.android.com/ndk/guides/cpp-support)

## Code from other s3g projects

The reverb, FM, RESON, TABLE, NOISE, LOWFORM, SCANNED and MOTION draw
from s3g Thru. Membrane Kick, Medium’s shared waveguides and modal materials, and the Scanned string adapter come from s3g ROUT and the corresponding s3g-dsp models. The standalone Thru BSD 3-Clause notice is also included in
the APK.
[Thru license](native/thru/LICENSE) · [APK notice](assets/licenses/Thru-Reverb-LICENSE.txt) · [Engine and effect provenance](native/thru/README.md)
