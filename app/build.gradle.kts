import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.accessiblestudio.qmztxp"
    minSdk = 24
    targetSdk = 36
    versionCode = 91
    versionName = "1.5.4.0.37"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Two ARM ABIs only. A phone is one of these two; the x86 and x86_64 builds were only
    // ever useful for emulators, and together they were 46 MB of the download.
    ndk {
      abiFilters += listOf("arm64-v8a", "armeabi-v7a")
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }

  // Compress the native libraries inside the APK. They are 80% of the download and are
  // stored uncompressed today; the system extracts them at install time instead.
  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.systemProperty(
          "robolectric.dependency.repo.url",
          "https://maven-central.storage-download.googleapis.com/maven2"
        )
        it.systemProperty("robolectric.dependency.repo.id", "central")
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("GEMINI_API_KEY")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // Real MP3 encoding: LAME 3.100 for Android, LGPL 3.0. See THIRD_PARTY_LICENSES.md.
  implementation("com.github.axet:lame:1.0.9")
  // Opus encoding that does not depend on Android 10. libopus is BSD 3-Clause, the
  // Android wrapper is LGPL 3.0. See THIRD_PARTY_LICENSES.md.
  implementation("com.github.axet:opus:1.0.6")
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.onnxruntime.android)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

abstract class SyncVersionedApkTask : DefaultTask() {
  @get:InputFile
  abstract val sourceApk: RegularFileProperty

  @get:OutputFile
  abstract val destApk: RegularFileProperty

  @get:Input
  abstract val appVersionCode: Property<Int>

  @get:Input
  abstract val appVersionName: Property<String>

  @get:Internal
  abstract val versionJsonFile: RegularFileProperty

  @get:Internal
  abstract val gradleBuildFile: RegularFileProperty

  @get:Input
  abstract val autoBumpNextBuild: Property<Boolean>

  @TaskAction
  fun syncApk() {
    val src = sourceApk.get().asFile
    val dst = destApk.get().asFile
    if (src.exists()) {
      dst.parentFile?.mkdirs()
      dst.parentFile?.listFiles()?.forEach { existing ->
        if (existing.isFile && existing.extension.equals("apk", ignoreCase = true) && existing.name != dst.name) {
          existing.delete()
        }
      }
      src.copyTo(dst, overwrite = true)
      val canonicalDebug = File(dst.parentFile, "app-debug.apk")
      if (canonicalDebug.name != dst.name) {
        src.copyTo(canonicalDebug, overwrite = true)
      }

      updateVersionJsonMetadata(
        jsonFile = versionJsonFile.get().asFile,
        vCode = appVersionCode.get(),
        vName = appVersionName.get(),
        apkName = dst.name,
        sizeBytes = dst.length()
      )

      if (autoBumpNextBuild.getOrElse(false)) {
        bumpBuildGradleVersion(gradleBuildFile.get().asFile, appVersionCode.get())
      }
    }
  }

  companion object {
    fun updateVersionJsonMetadata(
      jsonFile: File,
      vCode: Int,
      vName: String,
      apkName: String?,
      sizeBytes: Long?
    ) {
      if (!jsonFile.exists()) return
      var updated = jsonFile.readText()
        .replace(Regex(""""versionCode"\s*:\s*\d+"""), """"versionCode": $vCode""")
        .replace(Regex(""""versionName"\s*:\s*"[^"]*""""), """"versionName": "$vName"""")
        .replace(Regex("""(/releases/download/)v[^/]+/"""), "$1v$vName/")
      if (sizeBytes != null) {
        updated = updated.replace(Regex(""""apkSizeBytes"\s*:\s*\d+"""), """"apkSizeBytes": $sizeBytes""")
      }
      if (!apkName.isNullOrBlank()) {
        updated = updated.replace(
          Regex(""""apkUrl"\s*:\s*"([^"]*)/AccessibleStudio_V[^"]*\.apk""""),
          """"apkUrl": "$1/$apkName""""
        )
      }
      jsonFile.writeText(updated)
    }

    fun bumpBuildGradleVersion(gradleFile: File, builtVersionCode: Int) {
      if (!gradleFile.exists()) return
      val gText = gradleFile.readText()
      val codeRegex = Regex("""(^\s*versionCode\s*=\s*)(\d+)""", RegexOption.MULTILINE)
      val nameRegex = Regex("""(^\s*versionName\s*=\s*")([^"]+)(")""", RegexOption.MULTILINE)
      val codeMatch = codeRegex.find(gText) ?: return
      val nameMatch = nameRegex.find(gText) ?: return
      val curCode = codeMatch.groupValues[2].toIntOrNull() ?: builtVersionCode
      val curName = nameMatch.groupValues[2]
      val nextCode = maxOf(curCode, builtVersionCode) + 1
      val parts = curName.split(".").toMutableList()
      val lastDigitIdx = parts.indexOfLast { it.toIntOrNull() != null }
      val nextName = if (lastDigitIdx >= 0) {
        parts[lastDigitIdx] = ((parts[lastDigitIdx].toIntOrNull() ?: 0) + 1).toString()
        parts.joinToString(".")
      } else {
        "$curName.1"
      }
      val codeReplaced = codeMatch.groupValues[1] + nextCode.toString()
      var nextGradle = gText.replaceRange(codeMatch.range, codeReplaced)
      val nameMatch2 = nameRegex.find(nextGradle)
      if (nameMatch2 != null) {
        val nameReplaced = nameMatch2.groupValues[1] + nextName + nameMatch2.groupValues[3]
        nextGradle = nextGradle.replaceRange(nameMatch2.range, nameReplaced)
      }
      gradleFile.writeText(nextGradle)
    }
  }
}

abstract class BumpBundleVersionTask : DefaultTask() {
  @get:Input
  abstract val appVersionCode: Property<Int>

  @get:Input
  abstract val appVersionName: Property<String>

  @get:Internal
  abstract val versionJsonFile: RegularFileProperty

  @get:Internal
  abstract val gradleBuildFile: RegularFileProperty

  @get:Input
  abstract val autoBumpNextBuild: Property<Boolean>

  @TaskAction
  fun bumpOnBundle() {
    SyncVersionedApkTask.updateVersionJsonMetadata(
      jsonFile = versionJsonFile.get().asFile,
      vCode = appVersionCode.get(),
      vName = appVersionName.get(),
      apkName = null,
      sizeBytes = null
    )
    if (autoBumpNextBuild.getOrElse(false)) {
      SyncVersionedApkTask.bumpBuildGradleVersion(gradleBuildFile.get().asFile, appVersionCode.get())
    }
  }
}

val isCiBuild = providers.environmentVariable("GITHUB_ACTIONS").orNull?.equals("true", ignoreCase = true) == true
val skipAutoBump = providers.gradleProperty("skipAutoBump").orNull?.toBooleanStrictOrNull() == true
val shouldAutoBump = !isCiBuild && !skipAutoBump
val versionedApkFileName = "AccessibleStudio_V${android.defaultConfig.versionName}.apk"
val syncVersionedDebugApk = tasks.register<SyncVersionedApkTask>("syncVersionedDebugApk") {
  sourceApk.set(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))
  destApk.set(rootProject.layout.projectDirectory.file(".build-outputs/$versionedApkFileName"))
  appVersionCode.set(android.defaultConfig.versionCode ?: 1)
  appVersionName.set(android.defaultConfig.versionName ?: "1.0")
  versionJsonFile.set(rootProject.layout.projectDirectory.file("version.json"))
  gradleBuildFile.set(layout.projectDirectory.file("build.gradle.kts"))
  autoBumpNextBuild.set(shouldAutoBump)
  outputs.upToDateWhen { task -> !(task as SyncVersionedApkTask).autoBumpNextBuild.getOrElse(false) }
}

val syncVersionedReleaseApk = tasks.register<SyncVersionedApkTask>("syncVersionedReleaseApk") {
  sourceApk.set(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
  destApk.set(rootProject.layout.projectDirectory.file(".build-outputs/$versionedApkFileName"))
  appVersionCode.set(android.defaultConfig.versionCode ?: 1)
  appVersionName.set(android.defaultConfig.versionName ?: "1.0")
  versionJsonFile.set(rootProject.layout.projectDirectory.file("version.json"))
  gradleBuildFile.set(layout.projectDirectory.file("build.gradle.kts"))
  autoBumpNextBuild.set(shouldAutoBump)
  outputs.upToDateWhen { task -> !(task as SyncVersionedApkTask).autoBumpNextBuild.getOrElse(false) }
}

val bumpBundleVersion = tasks.register<BumpBundleVersionTask>("bumpBundleVersion") {
  appVersionCode.set(android.defaultConfig.versionCode ?: 1)
  appVersionName.set(android.defaultConfig.versionName ?: "1.0")
  versionJsonFile.set(rootProject.layout.projectDirectory.file("version.json"))
  gradleBuildFile.set(layout.projectDirectory.file("build.gradle.kts"))
  autoBumpNextBuild.set(shouldAutoBump)
  outputs.upToDateWhen { task -> !(task as BumpBundleVersionTask).autoBumpNextBuild.getOrElse(false) }
}

tasks.matching { it.name == "assembleDebug" }.configureEach {
  finalizedBy(syncVersionedDebugApk)
}
tasks.matching { it.name == "assembleRelease" }.configureEach {
  finalizedBy(syncVersionedReleaseApk)
}
tasks.matching { it.name == "bundleDebug" || it.name == "bundleRelease" }.configureEach {
  finalizedBy(bumpBundleVersion)
}
