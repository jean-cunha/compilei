plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.linha"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.github.jean_cunha.compilei"
        minSdk = 30
        // Decisão 007: targetSdk baixo para o proot poder executar binários
        // gravados na pasta de dados do app (mesma estratégia do Termux).
        // Isso impede a publicação na Play Store; a distribuição é por APK.
        targetSdk = 28
        versionCode = 12
        versionName = "0.11.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
    }
    packaging {
        jniLibs {
            // O proot vai no APK como "libproot.so". Com o empacotamento legado
            // o Android extrai o arquivo para nativeLibraryDir, onde ele pode
            // ser executado.
            useLegacyPackaging = true
        }
    }
    lint {
        // targetSdk 28 é proposital (decisão 007).
        disable += setOf("ExpiredTargetSdkVersion", "OldTargetApi")
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.commons.compress)
    implementation(libs.sora.editor)
    implementation(libs.sora.language.java)
    implementation(libs.termux.terminal.view)
    implementation(libs.termux.terminal.emulator)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
