extension {
    name = "extensions/extension.mpe"
}

android {
    namespace = "app.ayham.extension"
    defaultConfig {
        // Same as Morphe's music extension; ONNX Runtime needs 24+.
        minSdk = 26
    }
    // JVM unit tests (src/test) for the pure logic; android.util.Log and the like return defaults there.
    testOptions {
        unitTests.isReturnDefaultValues = true
        // the Spotify bench analyses several songs at once (scripts/spotify-bench.ps1 -Threads)
        unitTests.all {
            // always run, never an earlier result reused: the tests read spec/, which Gradle doesn't know as an input
            it.outputs.upToDateWhen { false }
            it.outputs.doNotCacheIf("the tests always run") { true }
            it.maxHeapSize = System.getenv("TEST_HEAP") ?: "2g"
            // ONNX Runtime reports its use to Microsoft otherwise (the app: Models.reportingOff)
            it.environment("ORT_DISABLE_TELEMETRY", "1")
        }
    }
}

// The extension is plain Java; the Kotlin stdlib the build adds would only duplicate the app's own copy.
configurations.configureEach {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk7")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk8")
}

dependencies {
    // ONNX Runtime's Java API goes into the extension dex; its native libraries are
    // added to the APK by the "Automix v2 libraries" patch.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    testImplementation("junit:junit:4.13.2")
}
