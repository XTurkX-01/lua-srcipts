// Toolchain pinned to what AndroidIDE (last release v2.7.1-beta) can realistically run:
// AGP 8.2.x, Kotlin 1.9.22 with matching Compose compiler 1.5.10.
plugins {
    id("com.android.application") version "8.2.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
}
