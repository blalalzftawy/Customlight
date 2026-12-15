# Third-Party Notices & Attributions

Customlight is an unofficial modified fork of **Moonlight Android** (`GPL-3.0`). It retains upstream copyright notices and includes or depends on the following third-party open-source components.

---

## Upstream Core & Embedded Native Sources

| Component | Source / Location | Copyright / Author | License |
| --- | --- | --- | --- |
| **Moonlight Android** (`v12.2` / `versionCode 315`) | Upstream repository (`moonlight-stream/moonlight-android`), including `app/src/main/jni/evdev_reader/evdev_reader.c` (`root` flavor) | Cameron Gutman, Diego Waxemberg, Aaron Neyer, Andrew Hennessy, and contributors | GNU GPL v3.0 (`LICENSE.txt`) |
| **moonlight-common-c** | `app/src/main/jni/moonlight-core/moonlight-common-c` | Moonlight Stream developers | GNU GPL v3.0 (`app/src/main/jni/moonlight-core/moonlight-common-c/LICENSE.txt`) |
| **ENet** (Moonlight fork) | `app/src/main/jni/moonlight-core/moonlight-common-c/enet` | Copyright (c) 2002–2020 Lee Salzman | MIT License (`.../enet/LICENSE`) |
| **nanors** | `app/src/main/jni/moonlight-core/moonlight-common-c/nanors` | Copyright (c) 2021 Joseph Calderon | MIT License (`.../nanors/LICENSE`) |
| **SDL Joystick Helpers (`minisdl.c`, `minisdl.h`, `usb_ids.h`)** | `app/src/main/jni/moonlight-core/` | Copyright (C) 1997–2026 Sam Lantinga | zlib License (header in `minisdl.c`) |
| **Valve Controller Database (`controller_list.h`, `controller_type.h`)** | `app/src/main/jni/moonlight-core/` | Copyright (C) Valve Corporation | zlib License (header in `controller_list.h`) |

---

## Prebuilt Native Libraries (Downloaded via Gradle `:app:setupDeps`)

Downloaded at build time from `https://github.com/moonlight-stream/moonlight-mobile-deps/releases/download/v1/moonlight-android-deps.zip` into `libs/`:

| Component | Version (Verified) | Upstream Source / Commit (`moonlight-mobile-deps` `v1`) | Purpose | Copyright / License |
| --- | --- | --- | --- | --- |
| **OpenSSL (`libcrypto.a`)** | `4.0.2` (`opensslv.h`, tag `openssl-4.0.2`) | `https://github.com/openssl/openssl.git` @ `f089acdf4bc7ba94a79f4bf6eb7362c3e7d14aa9` | Cryptographic primitives for native streaming (statically linked by `Android.mk`) | Apache License 2.0 — Copyright 1999–2025 The OpenSSL Project Authors |
| **Opus (`libopus.a`)** | `1.6.1` (tag `v1.6.1`) | `https://github.com/xiph/opus.git` @ `22244de5a79bd1d6d623c32e72bf1954b56235be` | Audio stream decoding (statically linked by `Android.mk`) | BSD-3-Clause — Copyright (c) 2010–2011 Xiph.Org Foundation, Skype Limited / Copyright (c) 2011 Xiph.Org Foundation (`opus_defines.h`, `opus.h`) |
| **Expat (`libexpat.a`)** | `2.11.0` (`expat.h`) | `https://github.com/libexpat/libexpat.git` @ `bbdb35e85b68284cb20ad8876c56e9b80175babb` | Bundled in `moonlight-android-deps.zip`, **not linked** by `app/src/main/jni/moonlight-core/Android.mk` | MIT License — Copyright (c) 1997–2000 Thai Open Source Software Center Ltd and contributors (`expat.h`) |

**Corresponding Source Note (GNU GPL v3.0):** Under GNU GPL v3.0 Section 6, redistributing compiled APKs (whether commercial or non-commercial) requires providing the complete Corresponding Source, including Customlight's Java/C/Gradle/NDK sources, the `moonlight-common-c` submodule (`874ac9548f1bd6f095ef2b435c42cdde460e7821`, plus `enet` and `nanors`), and the upstream build scripts/submodules used to compile `libcrypto.a` and `libopus.a` (published in `https://github.com/moonlight-stream/moonlight-mobile-deps`, tag `v1`: `openssl-android.sh`, `opus-android.sh`, `archive-android.sh`).

---

## Gradle Runtime Dependencies (`app/build.gradle`)

Licenses verified from resolved Maven/Gradle POM metadata (and upstream license files where checked):

| Dependency | Version | Purpose | License |
| --- | --- | --- | --- |
| `org.bouncycastle:bcprov-jdk18on` | `1.85.2` | Cryptographic provider for pairing/certificates | Bouncy Castle Licence (MIT-style permissive) |
| `org.bouncycastle:bcpkix-jdk18on` | `1.85` | X.509 certificate & PKIX/CMS generation | Bouncy Castle Licence (MIT-style permissive) |
| `org.jcodec:jcodec` | `0.2.5` | H.264/HEVC bitstream SPS/PPS handling | BSD-2-Clause / FreeBSD License (`FreeBSD` in POM) |
| `com.squareup.okhttp3:okhttp` (incl. `okhttp-android`) | `5.5.0` | Host HTTP/HTTPS client | Apache License 2.0 |
| `org.jmdns:jmdns` | `3.6.3` | mDNS local network host discovery | Apache License 2.0 |
| `com.google.android.material:material` | `1.12.0` | Material 3 & Material You `DynamicColors` UI | Apache License 2.0 |
| `com.github.cgutman:ShieldControllerExtensions` | `1.0.1` | NVIDIA Shield controller extension bindings | MIT License — Copyright (c) 2022 Cameron Gutman |
| `com.android.tools:desugar_jdk_libs` | `2.1.5` | Java 8+ API desugaring on older Android API levels | GNU GPL v2 with Classpath Exception |
| `com.android.tools:desugar_jdk_libs_configuration` | `2.1.5` | D8/R8 desugaring configuration for `desugar_jdk_libs` | BSD-3-Clause (The Android Open Source Project) |

### Resolved Transitive Runtime Dependencies (`nonRootReleaseRuntimeClasspath`)

Verified via `./gradlew :app:dependencies --configuration nonRootReleaseRuntimeClasspath` and cached Maven POM metadata:

| Group / Artifact | Resolved Version | License (Verified in POM) |
| --- | --- | --- |
| `androidx.*` (`appcompat`, `core`, `core-ktx`, `activity`, `fragment`, `lifecycle-*`, `constraintlayout`, `recyclerview`, `transition`, `documentfile`, `coordinatorlayout`, `drawerlayout`, `dynamicanimation`, `emoji2`, `profileinstaller`, `savedstate`, `startup-runtime`, `viewpager2`, etc.) | Per Gradle resolution | Apache License 2.0 |
| `org.bouncycastle:bcutil-jdk18on` | `1.85` | Bouncy Castle Licence |
| `com.squareup.okio:okio` & `okio-jvm` | `3.18.1` | Apache License 2.0 |
| `org.jetbrains.kotlin:kotlin-stdlib` (+ `common`, `jdk7`, `jdk8`, `kotlin-bom`) | `2.2.21` | Apache License 2.0 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` & `kotlinx-coroutines-core-jvm` | `1.6.4` | Apache License 2.0 |
| `org.jetbrains:annotations` | `13.0` | Apache License 2.0 |
| `com.google.errorprone:error_prone_annotations` | `2.15.0` | Apache License 2.0 |
| `org.slf4j:slf4j-api` | `2.0.7` | MIT License (`slf4j-parent:2.0.7`) |
| `com.google.guava:listenablefuture` | `1.0` | Apache License 2.0 (`guava-parent:26.0-android` POM) |

---

## Test-Only Dependencies & Build Toolchain

Not packaged into release APKs:

- `junit:junit` (`4.13.2`) — Eclipse Public License 1.0 (EPL-1.0)
- `org.robolectric:robolectric` (`4.16.1`) — MIT License *(plus transitive test runtime dependencies such as Guava, ASM, Hamcrest, ICU4J, SnakeYAML, SQLite4Java, Conscrypt — not packaged into release APKs)*
- `androidx.test:core` (`1.6.1`) — Apache License 2.0
- **Build Toolchain:** Gradle `9.7.1`, Android Gradle Plugin `9.4.0`, Android NDK `29.0.14206865`
