import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.awt.BasicStroke
import java.awt.Color
import java.awt.LinearGradientPaint
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.GeneralPath
import java.awt.geom.Point2D
import java.awt.image.BufferedImage
import java.util.Properties
import javax.imageio.ImageIO

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }

        androidMain.dependencies {
            implementation(compose.preview)
            implementation("androidx.activity:activity-compose:1.9.3")
            implementation("androidx.credentials:credentials:1.3.0")
            implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
        }
    }
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties()
if (keystorePropsFile.exists()) {
    keystorePropsFile.inputStream().use { keystoreProps.load(it) }
}
val envKeystorePath = System.getenv("CM_KEYSTORE_PATH") ?: System.getenv("KEYSTORE_PATH")

android {
    namespace = "cz.mares.sachy"
    compileSdk = 36

    defaultConfig {
        applicationId = "cz.mares.sachy"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        create("release") {
            if (!envKeystorePath.isNullOrBlank() && file(envKeystorePath).exists()) {
                storeFile = file(envKeystorePath)
                storePassword = System.getenv("CM_KEYSTORE_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CM_KEY_ALIAS") ?: System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("CM_KEY_PASSWORD") ?: System.getenv("KEY_PASSWORD")
            } else if (keystorePropsFile.exists()) {
                val storePath = keystoreProps.getProperty("storeFile") ?: ""
                if (storePath.isNotBlank()) {
                    storeFile = rootProject.file(storePath)
                    storePassword = keystoreProps.getProperty("storePassword")
                    keyAlias = keystoreProps.getProperty("keyAlias")
                    keyPassword = keystoreProps.getProperty("keyPassword")
                }
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            val releaseSign = signingConfigs.findByName("release")
            if (releaseSign?.storeFile != null && releaseSign.storeFile!!.exists()) {
                signingConfig = releaseSign
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

val generateIosIcon by tasks.registering {
    doLast {
        val iconDir = rootProject.file("iosApp/iosApp/Assets.xcassets/AppIcon.appiconset")
        iconDir.mkdirs()
        val outFile = iconDir.resolve("AppIcon-1024.png")

        val size = 1024
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

        // 1. 3D tmave bridlicove pozadi
        g.paint = LinearGradientPaint(
            Point2D.Float(0f, 0f),
            Point2D.Float(1024f, 1024f),
            floatArrayOf(0.0f, 0.52f, 1.0f),
            arrayOf(Color(0x0F, 0x17, 0x2A), Color(0x1E, 0x29, 0x3B), Color(0x09, 0x0E, 0x1A))
        )
        g.fillRect(0, 0, size, size)

        // 2. Smaragdova zare za figurou
        g.paint = RadialGradientPaint(
            Point2D.Float(512f, 455f),
            490f,
            floatArrayOf(0.0f, 0.55f, 1.0f),
            arrayOf(Color(16, 185, 129, 82), Color(59, 130, 246, 30), Color(0, 0, 0, 0))
        )
        g.fillRect(0, 0, size, size)

        // 3. Jemna perspektivni sachovnice pod podstavcem
        g.color = Color(255, 255, 255, 22)
        val tile1 = GeneralPath().apply {
            moveTo(170f, 750f); lineTo(340f, 675f); lineTo(512f, 750f); lineTo(340f, 825f); closePath()
        }
        val tile2 = GeneralPath().apply {
            moveTo(512f, 750f); lineTo(684f, 675f); lineTo(854f, 750f); lineTo(684f, 825f); closePath()
        }
        g.fill(tile1)
        g.fill(tile2)

        // 4. Stin podstavce
        g.color = Color(0, 0, 0, 115)
        g.fill(Ellipse2D.Float(280f, 770f, 464f, 84f))

        // 5. Zlaty 3D podstavec
        g.paint = LinearGradientPaint(
            Point2D.Float(305f, 760f),
            Point2D.Float(719f, 760f),
            floatArrayOf(0.0f, 0.32f, 0.7f, 1.0f),
            arrayOf(Color(0xD9, 0x77, 0x06), Color(0xFD, 0xE6, 0x8A), Color(0xF5, 0x9E, 0x0B), Color(0x92, 0x40, 0x0E))
        )
        g.fill(Ellipse2D.Float(305f, 725f, 414f, 92f))

        // 6. Stredni soustruzeny stupen
        g.paint = LinearGradientPaint(
            Point2D.Float(340f, 665f),
            Point2D.Float(684f, 755f),
            floatArrayOf(0.0f, 0.45f, 1.0f),
            arrayOf(Color(0xF8, 0xFA, 0xFC), Color(0xE2, 0xE8, 0xF0), Color(0x64, 0x74, 0x8B))
        )
        g.fill(Ellipse2D.Float(340f, 672f, 344f, 82f))

        // 7. Zlata 3D hriva jezdce
        val mane = GeneralPath().apply {
            moveTo(522f, 228f)
            curveTo(615f, 248f, 682f, 330f, 692f, 445f)
            curveTo(698f, 530f, 672f, 615f, 646f, 682f)
            lineTo(560f, 682f)
            curveTo(585f, 595f, 590f, 470f, 558f, 360f)
            closePath()
        }
        g.paint = LinearGradientPaint(
            Point2D.Float(530f, 228f),
            Point2D.Float(692f, 682f),
            floatArrayOf(0.0f, 0.5f, 1.0f),
            arrayOf(Color(0xFC, 0xD3, 0x4D), Color(0xF5, 0x9E, 0x0B), Color(0x92, 0x40, 0x0E))
        )
        g.fill(mane)

        // 8. Hlavni 3D plasticka hlava a krk jezdce
        val knight = GeneralPath().apply {
            moveTo(372f, 690f)
            curveTo(364f, 605f, 388f, 526f, 440f, 466f)
            curveTo(408f, 470f, 362f, 480f, 326f, 462f)
            curveTo(298f, 448f, 288f, 418f, 302f, 390f)
            curveTo(322f, 350f, 375f, 305f, 424f, 270f)
            lineTo(416f, 206f)
            lineTo(484f, 242f)
            curveTo(518f, 234f, 556f, 242f, 584f, 270f)
            curveTo(632f, 318f, 652f, 416f, 640f, 522f)
            curveTo(632f, 596f, 618f, 648f, 632f, 690f)
            closePath()
        }
        g.paint = LinearGradientPaint(
            Point2D.Float(300f, 215f),
            Point2D.Float(648f, 690f),
            floatArrayOf(0.0f, 0.38f, 0.74f, 1.0f),
            arrayOf(Color(0xFF, 0xFF, 0xFF), Color(0xF1, 0xF5, 0xF9), Color(0xCB, 0xD5, 0xE1), Color(0x64, 0x74, 0x8B))
        )
        g.fill(knight)
        g.color = Color(15, 23, 42, 70)
        g.stroke = BasicStroke(6f)
        g.draw(knight)

        // 9. Zlata obroucka
        g.paint = LinearGradientPaint(
            Point2D.Float(358f, 676f),
            Point2D.Float(666f, 676f),
            floatArrayOf(0.0f, 0.4f, 1.0f),
            arrayOf(Color(0xB4, 0x53, 0x09), Color(0xFD, 0xE6, 0x8A), Color(0x92, 0x40, 0x0E))
        )
        g.fill(Ellipse2D.Float(358f, 656f, 308f, 44f))

        // 10. Smaragdove svitici oko automatu
        g.color = Color(0x0F, 0x17, 0x2A)
        g.fill(Ellipse2D.Float(404f, 316f, 44f, 44f))
        g.color = Color(0x10, 0xB9, 0x81)
        g.fill(Ellipse2D.Float(413f, 325f, 26f, 26f))

        g.dispose()
        ImageIO.write(img, "PNG", outFile)
    }
}

tasks.matching {
    it.name.startsWith("compileKotlinIos") ||
        it.name.contains("Xcode", ignoreCase = true) ||
        it.name.contains("FrameworkIos", ignoreCase = true)
}.configureEach {
    dependsOn(generateIosIcon)
}
