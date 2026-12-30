import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// numer wersji: android/wersja.properties (kod – liczba rosnąca, po niej aplikacja poznaje nowszą wersję)
val wersja = Properties().apply { rootProject.file("wersja.properties").inputStream().use { load(it) } }
// klucz podpisu poza repozytorium: podpis.properties obok gradle.properties albo zmienne środowiska (GitHub Actions)
val podpis = Properties().apply { rootProject.file("podpis.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
fun klucz(n: String): String? = podpis.getProperty(n) ?: System.getenv("ZI_" + n.uppercase())

android {
    namespace = "io.github.plazel.zbiorkominfo"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.plazel.zbiorkominfo"
        minSdk = 26
        targetSdk = 36
        versionCode = (providers.gradleProperty("wersjaKod").orNull ?: wersja.getProperty("kod")).toInt()
        versionName = providers.gradleProperty("wersjaNazwa").orNull ?: wersja.getProperty("nazwa")
        ndk { abiFilters += (providers.gradleProperty("abi").orNull ?: "arm64-v8a,armeabi-v7a").split(',') }
        // adres sprawdzania aktualizacji (w testach podmieniany)
        buildConfigField("String", "AKTUALIZACJE", "\"" + (providers.gradleProperty("adresAktualizacji").orNull ?: "https://github.com/Plazel/ZbiorkomInfo/releases/latest/download/") + "\"")
        // -PadresKont: serwer kont do testów (t/android/konta.mjs)
        buildConfigField("String", "KONTA", "\"" + (providers.gradleProperty("adresKont").orNull ?: "") + "\"")
        buildConfigField("String", "KAFELKI", "\"" + (providers.gradleProperty("adresKafelkow").orNull ?: "https://tiles.openfreemap.org") + "\"")
        // -PbezPosrednika: dane na żywo tylko wprost od przewoźników (testy na emulatorze)
        buildConfigField("boolean", "POSREDNIK", (providers.gradleProperty("bezPosrednika").orNull == null).toString())
        buildConfigField("String", "DANE", "\"" + (providers.gradleProperty("adresDanych").orNull ?: "https://plazel.github.io/ZbiorkomInfo/data/") + "\"")
    }
    signingConfigs {
        if (klucz("plik") != null) create("wydanie") {
            storeFile = file(klucz("plik")!!); storePassword = klucz("haslo"); keyAlias = klucz("alias") ?: "zbiorkominfo"; keyPassword = klucz("haslo_klucza") ?: klucz("haslo")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("wydanie")
        }
    }
    // -Plokalnie: wydanie do testów na emulatorze, z serwerami na tym samym komputerze (t/android/serwer.py)
    if (providers.gradleProperty("lokalnie").orNull != null) sourceSets["release"].res.srcDir("src/lokalne/res")
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    packaging { jniLibs.useLegacyPackaging = true; resources.excludes += setOf("META-INF/*.version", "META-INF/LICENSE*", "META-INF/AL2.0", "META-INF/LGPL2.1", "kotlin/**", "DebugProbesKt.bin") }
    androidResources { localeFilters += listOf("pl") }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    lint { abortOnError = true; checkReleaseBuilds = false; disable += setOf("MissingTranslation", "IconLauncherShape"); error += "NewApi" }
    testOptions { unitTests { isIncludeAndroidResources = true; isReturnDefaultValues = true
        all { t -> t.maxHeapSize = "3g"; providers.gradleProperty("watki").orNull?.let { t.maxParallelForks = it.toInt() } /* -Pwatki=3 – klasy testów równolegle, każda w osobnym procesie */; t.systemProperty("robolectric.pixelCopyRenderMode", "hardware"); t.systemProperty("roborazzi.test.record", "true"); listOf("zrzuty", "ekrany", "motyw", "miasto", "okno", "linia", "nazwa", "dane", "konta", "teraz", "razem", "jezyk").forEach { k -> providers.gradleProperty(k).orNull?.let { t.systemProperty("zi.$k", it) } }
            listOf("https.proxyHost", "https.proxyPort", "javax.net.ssl.trustStore", "javax.net.ssl.trustStorePassword").forEach { k -> System.getProperty(k)?.let { t.systemProperty(k, it) } } } } }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17); optIn.add("androidx.compose.foundation.ExperimentalFoundationApi"); optIn.add("androidx.compose.foundation.layout.ExperimentalLayoutApi") } }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.core.ktx)
    implementation(libs.work)
    implementation(libs.maplibre)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.test)
    debugImplementation(libs.compose.test.manifest)
}
