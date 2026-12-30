# Jaudiotagger Kotlin

Kotlin Multiplatform audio metadata library for reading, editing, and writing audio tags on Android and the JVM.

[![Kotlin](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.darkstar085/jaudiotagger-kt)](https://central.sonatype.com/artifact/io.github.darkstar085/jaudiotagger-kt)
[![License](https://img.shields.io/badge/License-LGPL--2.1-blue.svg)](LICENSE)
[![GitHub Release](https://img.shields.io/github/v/release/Darkstar085/Jaudiotagger-kotlin?display_name=tag)](https://github.com/Darkstar085/Jaudiotagger-kotlin/releases)

## Features

- Targets Android (API 21+) and JVM from shared `commonMain` code
- Reads and writes tags and technical audio properties
- Works with Android MediaStore and Storage Access Framework (SAF) via file-descriptor I/O
- Avoids runtime reflection

## Installation

Add the dependency from Maven Central:

```kotlin
dependencies {
    implementation("io.github.darkstar085:jaudiotagger-kt:1.0.2")
}
```

For Kotlin Multiplatform projects:

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.darkstar085:jaudiotagger-kt:1.0.2")
        }
    }
}
```

## Usage

```kotlin
import kotlinx.io.files.Path
import org.jaudiotagger.kt.AudioTagger
import org.jaudiotagger.kt.tag.FieldKey

val path = Path("/music/track.flac")
val file = AudioTagger.read(path)

println(file.properties.duration)
println(file.tag.first(FieldKey.ARTIST))

file.tag.set(FieldKey.TITLE, "New title")
AudioTagger.write(path, file.tag)
```

## Android

`FileDescriptorIo` lets you read and write tags directly through Android file descriptors, so you do not need to copy files out of MediaStore or SAF before editing them.

## Supported Platforms

| Platform | Support |
| --- | --- |
| Android (API 21+) | Yes |
| JVM | Yes |

## Supported Formats

MP3, FLAC, Ogg Vorbis, Ogg Opus, MP4/M4A, WAV, AIFF, WMA/ASF, APE, WavPack, DSF, DFF, RealAudio

## Build and Test

```bash
# Run JVM tests
./gradlew jvmTest

# Build Android AAR
./gradlew bundleAndroidMainAar
```

## Publishing

Maven coordinates:

```text
io.github.darkstar085:jaudiotagger-kt:<version>
```

Releases are published to Maven Central, and the Android AAR is attached as a [GitHub Release asset](https://github.com/Darkstar085/Jaudiotagger-kotlin/releases).

## License

Distributed under the GNU Lesser General Public License v2.1. See [LICENSE](LICENSE).
