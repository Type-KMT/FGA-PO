import java.nio.file.Files

plugins {
    alias(libs.plugins.android.application)
    id("kotlin-parcelize")
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    androidResources {
        generateLocaleConfig = true
    }

    defaultConfig {
        applicationId = "io.github.typekmt.fga.po"
        minSdk = 24
        targetSdk = 36
        versionCode = System.getenv("FGA_PO_VERSION_CODE")?.toInt()?.also { require(it in 1..2_100_000_000) } ?: 1
        versionName = System.getenv("FGA_PO_VERSION_NAME") ?: "0.1.0"
    }

    buildTypes {
        getByName("debug") {
            isDebuggable = true
            applicationIdSuffix = ".test"
            signingConfig = signingConfigs.getByName("debug")
        }
        getByName("release") {
            isMinifyEnabled = true
            // TODO test app extensively before enabling
            // isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Personal Order release builds must remain unsigned.
            signingConfig = null
        }
        create("ci") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")

            ndk {
                //noinspection ChromeOsAbiSupport
                abiFilters.add("armeabi-v7a")
                abiFilters.add("arm64-v8a")
            }
        }
    }
    // Optional, local-only release inputs. No private art is stored in the checkout.
    providers.gradleProperty("fgaPrivateSupportAssets").orNull?.let { path ->
        require(System.getenv("CI") == null && System.getenv("GITHUB_ACTIONS") == null) {
            "Private support images cannot be built in CI"
        }
        require(!gradle.startParameter.isBuildCacheEnabled) { "Use --no-build-cache for a private build" }
        val root = File(path)
        require(root.isAbsolute && root.isDirectory && root.canonicalFile == root) { "Expected a canonical asset root" }
        require(!root.toPath().startsWith(rootProject.projectDir.canonicalFile.toPath())) {
            "Private support images must be outside the checkout"
        }
        val seen = mutableSetOf<String>()
        var pngCount = 0
        root.walkTopDown().onFail { _, error -> throw error }.forEach { item ->
            require(!Files.isSymbolicLink(item.toPath())) { "Symbolic links are not supported" }
            if (item != root) {
                val parts = item.relativeTo(root).invariantSeparatorsPath.split('/')
                require(parts[0] == "Support" && (parts.size < 2 || parts[1] == "servant")) {
                    "Expected Support/servant/<key>/po2_*.png only"
                }
                require(seen.add(parts.joinToString("/").lowercase())) { "Duplicate asset name" }
                if (item.isDirectory) {
                    require(parts.size <= 3)
                } else {
                    require(item.isFile && parts.size == 4 && parts.last().matches(Regex("po2_[A-Za-z0-9_.-]+[.]png")))
                    require(!file("src/main/assets/${parts.joinToString("/")}").exists()) { "Stock asset collision" }
                    pngCount++
                }
            }
        }
        require(pngCount > 0) { "Empty private asset overlay" }
        sourceSets.getByName("release").assets.srcDir(root)
    }

    lint {
        abortOnError = false
        disable += "MissingTranslation"
    }
    // run tests in CI builds instad of debug
    testBuildType = "ci"

    namespace = "io.github.fate_grand_automata"
}

kotlin {
    compilerOptions {
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.foundation.ExperimentalFoundationApi")
        optIn.add("androidx.compose.animation.ExperimentalAnimationApi")
        optIn.add("androidx.compose.ui.ExperimentalComposeUiApi")
        optIn.add("androidx.compose.foundation.layout.ExperimentalLayoutApi")
        optIn.add("androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi")
        optIn.add("androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi")
    }
}

dependencies {
    implementation(project(":libautomata"))
    implementation(project(":scripts"))
    implementation(project(":prefs"))

    implementation(libs.kotlin.stdlib)

    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)

    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.constraintlayout)

    implementation(libs.opencv)
    implementation(libs.tesseract4android)

    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.lifecycle.viewmodel.savedstate)
    implementation(libs.lifecycle.viewmodel.compose)

    implementation(libs.kotlinx.serialization.json)

    implementation(libs.dagger.hilt.android)
    ksp(libs.dagger.hilt.compiler)

    implementation(libs.timber)

    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size)
    implementation(libs.compose.material3.adaptive.navigation3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.material.icons.extended)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.accompanist.permissions)

    implementation(libs.coil)
    implementation(libs.coil.gif)

    // Reorderable 3.1.0 is built from its patched sources; see docs/REORDERABLE.md.

    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    testImplementation(platform(libs.junit.bom)) {
        because("kotlin-test comes with conflicting junit versions")
    }
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.willowtreeapps.assertk)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()

    val supportAssets = layout.projectDirectory.dir("src/main/assets/Support")

    /*
     * Assets are not on the unit test classpath, and relying on the working directory breaks
     * as soon as the test is run from the IDE instead of Gradle.
     */
    systemProperty("fga.supportAssets", supportAssets.asFile.path)

    /*
     * Triggers the task when the support assets change, so that the system property above is always
     * up to date.
     */
    inputs.dir(supportAssets).withPathSensitivity(PathSensitivity.RELATIVE)
}
