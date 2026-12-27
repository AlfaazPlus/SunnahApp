import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
    alias(libs.plugins.protobuf)
    alias(libs.plugins.androidx.room3)
}

android {
    namespace = "com.alfaazplus.sunnah"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.alfaazplus.sunnah"
        minSdk = 24
        targetSdk = 37
        versionCode = 23
        versionName = "1.1.0-alpha.2"

        resValue("string", "app_name_generated", "SunnahApp")
        resValue("string", "cleartextTrafficPermitted", "false")
        buildConfigField("boolean", "IS_PLAY_BUILD", "false")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Rasterizing vectors during the build is not reproducible.
        vectorDrawables {
            useSupportLibrary = true
            generatedDensities()
        }

    }

    val keystorePath = System.getenv("SUNNAHAPP_KEYSTORE_FILE")
        ?: (project.findProperty("SUNNAHAPP_KEYSTORE_FILE") as String?)
    val releaseStorePassword = System.getenv("SUNNAHAPP_KEYSTORE_PASSWORD")
        ?: (project.findProperty("SUNNAHAPP_KEYSTORE_PASSWORD") as String?)
    val releaseKeyAlias = System.getenv("SUNNAHAPP_KEY_ALIAS")
        ?: (project.findProperty("SUNNAHAPP_KEY_ALIAS") as String?)
    val releaseKeyPassword = System.getenv("SUNNAHAPP_KEY_PASSWORD")
        ?: (project.findProperty("SUNNAHAPP_KEY_PASSWORD") as String?)

    val keystoreFile = keystorePath?.let { rootProject.file(it) }

    val canSignRelease = keystoreFile != null
        && keystoreFile.exists()
        && !releaseStorePassword.isNullOrBlank()
        && !releaseKeyAlias.isNullOrBlank()
        && !releaseKeyPassword.isNullOrBlank()

    signingConfigs {
        if (canSignRelease) {
            create("release") {
                storeFile = keystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isMinifyEnabled = false

            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"

            resValue("string", "app_name_generated", "SunnahApp Debug")
            resValue("string", "cleartextTrafficPermitted", "true")
        }

        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            isCrunchPngs = false

            // Commit id in META-INF/version-control-info.textproto, for failed RB diffs.
            vcsInfo.include = true

            optimization {
                enable = true
            }

            if (canSignRelease) {
                signingConfig = signingConfigs.getByName("release")
            }

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-rules-reproducible.pro",
            )
        }

        // Play Store build: same as release, plus R8 obfuscation for DEX vitals.
        create("play") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            buildConfigField("boolean", "IS_PLAY_BUILD", "true")
            // initWith copies release ProGuard files, including -dontobfuscate.
            setProguardFiles(
                listOf(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    file("proguard-rules.pro"),
                ),
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/INDEX.LIST",
                "/META-INF/DEPENDENCIES",
                "DebugProbesKt.bin"
            )
        }
    }

    buildFeatures {
        viewBinding = true
        compose = true
        buildConfig = true
        resValues = true
    }

    androidResources {
        noCompress += "xz"
    }

    buildToolsVersion = "36.0.0"

    // AGP 9 + protobuf 0.10.1 needs per-variant generated dirs for IDE indexing;
    // keep them off `main` to avoid duplicate classes across build types.
    for (buildType in buildTypes) {
        val protoTaskName = "generate${buildType.name.replaceFirstChar(Char::uppercase)}Proto"

        sourceSets.named(buildType.name) {
            java.directories.add(
                layout.buildDirectory
                    .dir("generated/java/$protoTaskName/java")
                    .get().asFile.absolutePath
            )
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

base {
    archivesName = android.defaultConfig.versionName
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:${libs.versions.protobuf.get()}"
    }

    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                create("java") {}
            }
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.foundation.layout)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.viewmodel)
    implementation(libs.compose.livedata)
    implementation(libs.compose.material3.windowSizeClass)
    implementation(libs.compose.material3.adaptive)
    implementation(libs.androidx.activityCompose)
    implementation(libs.ui.graphics)
    implementation(libs.material3)
    implementation(libs.google.fonts)
    implementation(libs.compose.navigation3.runtime)
    implementation(libs.compose.navigation3.ui)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.hilt.navigation.compose)
    debugImplementation(libs.ui.test.manifest)

    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.core.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.lifecycle.livedata.ktx)
    implementation(libs.lifecycle.viewmodel.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
    implementation(libs.asynclayoutinflater)

    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    ksp(libs.kotlin.metadata.jvm)
    ksp(libs.androidx.hilt.compiler)

    // Room
    implementation(libs.androidx.room3.common)
    implementation(libs.androidx.room3.runtime)
    ksp(libs.androidx.room3.compiler)

    implementation(libs.workManager)
    implementation(libs.dataStore)
    implementation(libs.hiltWork)
    implementation(libs.retrofit)
    implementation(libs.kotlinxSerialization)
    implementation(libs.kotlinxRetrofit)
    implementation(libs.guava)
    implementation(libs.paging)
    implementation(libs.pagingCompose)
    implementation(libs.androidx.room3.paging)
    implementation(libs.androidx.sqlite.bundled)

    implementation(libs.accompanist.permissions)
    implementation(libs.protobuf.java)
    implementation(libs.xz)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okio)
    implementation(libs.jsonSchemaValidator)
    implementation(libs.multiplatform.markdown.renderer.m3)
    implementation(libs.multiplatform.markdown.renderer.coil3)
    implementation(libs.glance)
    implementation(libs.glance.appwidget)
}

tasks
    .withType<KotlinCompile>()
    .configureEach {
        if (name.contains("Debug", ignoreCase = true)) {
            dependsOn("generateDebugProto")
        } else if (name.contains("Release", ignoreCase = true)) {
            dependsOn("generateReleaseProto")
        } else if (name.contains("Play", ignoreCase = true)) {
            dependsOn("generatePlayProto")
        }
    }
