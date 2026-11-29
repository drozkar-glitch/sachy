import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.awt.BasicStroke
import java.awt.Color
import java.awt.LinearGradientPaint
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.GeneralPath
import java.awt.geom.Point2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.util.Properties
import javax.imageio.ImageIO

plugins {
    kotlin("multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val keystoreProps = Properties().apply {
    val propFile = rootProject.file("keystore.properties").takeIf { it.exists() }
        ?: project.file("keystore.properties").takeIf { it.exists() }
    if (propFile != null) {
        propFile.inputStream().use { load(it) }
    }
}

fun resolveSigningValue(propKey: String, vararg envKeys: String): String? {
    for (ek in envKeys) {
        val envVal = System.getenv(ek)?.trim()
        if (!envVal.isNullOrEmpty()) return envVal
    }
    val propVal = keystoreProps.getProperty(propKey)?.trim()
    if (!propVal.isNullOrEmpty()) return propVal
    return null
}

val resolvedVersionName: String =
    (project.findProperty("APP_VERSION_NAME") as? String)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv("APP_VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv("VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
        ?: "1.0.0"

val resolvedVersionCode: Int =
    (project.findProperty("APP_VERSION_CODE") as? String)?.trim()?.toIntOrNull()
        ?: System.getenv("APP_VERSION_CODE")?.trim()?.toIntOrNull()
        ?: System.getenv("VERSION_CODE")?.trim()?.toIntOrNull()
        ?: System.getenv("GITHUB_RUN_NUMBER")?.trim()?.toIntOrNull()
        ?: 1

kotlin {
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    val iosTargets = listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    )

    iosTargets.forEach { iosTarget ->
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
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
        }

        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.9.3")
            implementation("androidx.credentials:credentials:1.3.0")
            implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
        }
    }
}

android {
    namespace = "cz.mares.sachy"
    compileSdk = 36

    defaultConfig {
        applicationId = "cz.mares.sachy"
        minSdk = 24
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
    }

    signingConfigs {
        val ksPath = resolveSigningValue("storeFile", "KEYSTORE_PATH", "CM_KEYSTORE_PATH", "ANDROID_KEYSTORE_PATH")
        val ksPass = resolveSigningValue("storePassword", "KEYSTORE_PASSWORD", "CM_KEYSTORE_PASSWORD")
        val kAlias = resolveSigningValue("keyAlias", "KEY_ALIAS", "CM_KEY_ALIAS")
        val kPass = resolveSigningValue("keyPassword", "KEY_PASSWORD", "CM_KEY_PASSWORD")

        if (!ksPath.isNullOrBlank() && !ksPass.isNullOrBlank() && !kAlias.isNullOrBlank() && !kPass.isNullOrBlank()) {
            val ksFile = file(ksPath).takeIf { it.exists() } ?: rootProject.file(ksPath)
            if (ksFile.exists()) {
                create("release") {
                    storeFile = ksFile
                    storePassword = ksPass
                    keyAlias = kAlias
                    keyPassword = kPass
                }
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Automaticke generovani 1024x1024 px 24-bit RGB kralovske 3D ikony pro iOS (bez alfa kanalu dle Apple ITMS-90717)
val generateIosIcon by tasks.registering {
    group = "ios"
    description = "Generates 1024x1024 Royal 3D Knight AppIcon PNG for iOS"

    doLast {
        System.setProperty("java.awt.headless", "true")
        val iconDir = rootProject.file("iosApp/iosApp/Assets.xcassets/AppIcon.appiconset")
        if (!iconDir.exists()) {
            iconDir.mkdirs()
        }

        val contentsFile = File(iconDir, "Contents.json")
        val targetPngName = if (contentsFile.exists()) {
            val rawJson = contentsFile.readText()
            Regex("\"filename\"\\s*:\\s*\"([^\"]+\\.png)\"")
                .find(rawJson)
                ?.groupValues
                ?.getOrNull(1)
                ?: "AppIcon-1024.png"
        } else {
            contentsFile.writeText(
                """
                {
                  "images" : [
                    {
                      "filename" : "AppIcon-1024.png",
                      "idiom" : "universal",
                      "platform" : "ios",
                      "size" : "1024x1024"
                    }
                  ],
                  "info" : {
                    "author" : "xcode",
                    "version" : 1
                  }
                }
                """.trimIndent()
            )
            "AppIcon-1024.png"
        }

        val size = 1024
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

            // 1. Kralovsky mahagonovo-obsidianovy podklad
            g.paint = LinearGradientPaint(
                Point2D.Float(0f, 0f),
                Point2D.Float(size.toFloat(), size.toFloat()),
                floatArrayOf(0.0f, 0.52f, 1.0f),
                arrayOf(Color(0x4A, 0x1F, 0x10), Color(0x26, 0x10, 0x09), Color(0x09, 0x0D, 0x16))
            )
            g.fillRect(0, 0, size, size)

            // 2. Jemny sachovnicovy vzor 6x6
            val tile = size / 6f
            for (r in 0 until 6) {
                for (c in 0 until 6) {
                    g.color = if ((r + c) % 2 == 0) {
                        Color(253, 230, 138, 22)
                    } else {
                        Color(5, 7, 12, 38)
                    }
                    g.fill(
                        RoundRectangle2D.Float(
                            c * tile,
                            r * tile,
                            tile + 0.5f,
                            tile + 0.5f,
                            0f,
                            0f
                        )
                    )
                }
            }

            // 3. Tepla zlata zare za 3D jezdcem
            g.paint = RadialGradientPaint(
                Point2D.Float(size * 0.48f, size * 0.44f),
                size * 0.44f,
                floatArrayOf(0.0f, 0.55f, 1.0f),
                arrayOf(
                    Color(245, 158, 11, 72),
                    Color(245, 158, 11, 26),
                    Color(0, 0, 0, 0)
                )
            )
            g.fillRect(0, 0, size, size)

            // 4. Jemna vnitrni zlata intarzie
            g.paint = LinearGradientPaint(
                Point2D.Float(64f, 64f),
                Point2D.Float(size - 64f, size - 64f),
                floatArrayOf(0.0f, 0.5f, 1.0f),
                arrayOf(
                    Color(253, 230, 138, 140),
                    Color(217, 119, 6, 95),
                    Color(254, 240, 138, 130)
                )
            )
            g.stroke = BasicStroke(8.5f)
            g.draw(RoundRectangle2D.Float(54f, 54f, size - 108f, size - 108f, 170f, 170f))

            fun sx(v: Double): Double = v / 108.0 * size
            fun sy(v: Double): Double = v / 108.0 * size

            val contourDark = Color(0x2B, 0x1D, 0x12)

            // 5. 3D vrzeny stin pod podstavcem
            g.paint = RadialGradientPaint(
                Point2D.Float(sx(55.0).toFloat(), sy(81.5).toFloat()),
                sx(26.0).toFloat(),
                floatArrayOf(0.0f, 0.65f, 1.0f),
                arrayOf(Color(0, 0, 0, 150), Color(0, 0, 0, 58), Color(0, 0, 0, 0))
            )
            g.fill(Ellipse2D.Double(sx(29.0), sy(76.8), sx(52.0), sy(9.2)))

            // 6. Spodni zlaty prstenec podstavce
            val goldBaseGrad = LinearGradientPaint(
                Point2D.Float(sx(29.5).toFloat(), sy(78.5).toFloat()),
                Point2D.Float(sx(78.5).toFloat(), sy(78.5).toFloat()),
                floatArrayOf(0.0f, 0.28f, 0.62f, 1.0f),
                arrayOf(
                    Color(0x78, 0x35, 0x0F),
                    Color(0xFE, 0xF0, 0x8A),
                    Color(0xF5, 0x9E, 0x0B),
                    Color(0x78, 0x35, 0x0F)
                )
            )
            val baseRing = Ellipse2D.Double(sx(29.5), sy(73.8), sx(49.0), sy(9.8))
            g.paint = goldBaseGrad
            g.fill(baseRing)
            g.color = contourDark
            g.stroke = BasicStroke(9.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(baseRing)

            // 7. Soustruzeny slonovinovy 3D podstavec
            val ivoryGrad = LinearGradientPaint(
                Point2D.Float(sx(30.0).toFloat(), sy(50.0).toFloat()),
                Point2D.Float(sx(76.0).toFloat(), sy(50.0).toFloat()),
                floatArrayOf(0.0f, 0.25f, 0.55f, 0.84f, 1.0f),
                arrayOf(
                    Color(0xD8, 0xCF, 0xBC),
                    Color(0xFF, 0xFF, 0xFF),
                    Color(0xF7, 0xEF, 0xE1),
                    Color(0xC5, 0xB3, 0x96),
                    Color(0x8D, 0x7A, 0x5E)
                )
            )
            val pedestal = GeneralPath().apply {
                moveTo(sx(31.2), sy(77.2))
                curveTo(sx(31.2), sy(72.4), sx(36.8), sy(70.6), sx(38.0), sy(67.2))
                lineTo(sx(70.0), sy(67.2))
                curveTo(sx(71.2), sy(70.6), sx(76.8), sy(72.4), sx(76.8), sy(77.2))
                curveTo(sx(69.5), sy(81.0), sx(38.5), sy(81.0), sx(31.2), sy(77.2))
                closePath()
            }
            g.paint = ivoryGrad
            g.fill(pedestal)
            g.color = contourDark
            g.stroke = BasicStroke(10.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(pedestal)

            // 8. Zlata obroucka nad podstavcem
            val collarRing = Ellipse2D.Double(sx(36.2), sy(64.2), sx(35.6), sy(6.0))
            g.paint = goldBaseGrad
            g.fill(collarRing)
            g.color = contourDark
            g.stroke = BasicStroke(8.5f)
            g.draw(collarRing)

            // 9. Kralovska 3D zlata hriva
            val maneGrad = LinearGradientPaint(
                Point2D.Float(sx(52.0).toFloat(), sy(24.0).toFloat()),
                Point2D.Float(sx(75.0).toFloat(), sy(67.0).toFloat()),
                floatArrayOf(0.0f, 0.38f, 0.76f, 1.0f),
                arrayOf(
                    Color(0xFE, 0xF0, 0x8A),
                    Color(0xF5, 0x9E, 0x0B),
                    Color(0xD9, 0x77, 0x06),
                    Color(0x78, 0x35, 0x0F)
                )
            )
            val mane = GeneralPath().apply {
                moveTo(sx(53.5), sy(24.8))
                curveTo(sx(66.2), sy(27.5), sx(75.2), sy(38.5), sx(74.4), sy(52.8))
                curveTo(sx(73.8), sy(59.2), sx(71.4), sy(63.6), sx(68.8), sy(67.0))
                lineTo(sx(59.8), sy(67.0))
                curveTo(sx(62.8), sy(56.0), sx(62.2), sy(38.8), sx(53.5), sy(24.8))
                closePath()
            }
            g.paint = maneGrad
            g.fill(mane)
            g.color = contourDark
            g.stroke = BasicStroke(10.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(mane)

            // 10. Hlavni 3D slonovinova hlava, sije a hrud jezdce
            val horse = GeneralPath().apply {
                moveTo(sx(37.6), sy(67.0))
                curveTo(sx(36.2), sy(58.0), sx(40.2), sy(50.6), sx(47.2), sy(45.8))
                curveTo(sx(41.6), sy(47.5), sx(34.6), sy(48.4), sx(31.0), sy(45.2))
                curveTo(sx(28.2), sy(42.6), sx(28.6), sy(38.0), sx(33.2), sy(34.0))
                curveTo(sx(37.6), sy(30.0), sx(42.2), sy(27.4), sx(45.8), sy(25.6))
                lineTo(sx(44.2), sy(20.6))
                lineTo(sx(51.6), sy(24.4))
                curveTo(sx(59.4), sy(24.6), sx(66.6), sy(32.2), sx(67.4), sy(45.8))
                curveTo(sx(68.0), sy(55.0), sx(65.8), sy(61.6), sx(67.4), sy(67.0))
                curveTo(sx(59.0), sy(69.2), sx(46.0), sy(69.2), sx(37.6), sy(67.0))
                closePath()
            }
            g.paint = ivoryGrad
            g.fill(horse)

            // Jemne 3D stinovani sije
            val neckShade = GeneralPath().apply {
                moveTo(sx(47.2), sy(45.8))
                curveTo(sx(53.2), sy(43.5), sx(57.2), sy(38.8), sx(58.0), sy(33.2))
                curveTo(sx(61.5), sy(38.2), sx(63.0), sy(48.4), sx(61.0), sy(66.4))
                lineTo(sx(53.0), sy(66.8))
                curveTo(sx(54.8), sy(56.6), sx(53.2), sy(49.4), sx(47.2), sy(45.8))
                closePath()
            }
            g.color = Color(138, 118, 90, 48)
            g.fill(neckShade)

            g.color = contourDark
            g.stroke = BasicStroke(11.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(horse)

            // Leskly 3D odlesk (rim light)
            g.color = Color(255, 255, 255, 210)
            g.stroke = BasicStroke(13.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            val rim = GeneralPath().apply {
                moveTo(sx(45.4), sy(27.8))
                curveTo(sx(41.0), sy(30.2), sx(36.0), sy(33.5), sx(32.8), sy(37.5))
                moveTo(sx(43.6), sy(49.4))
                curveTo(sx(39.5), sy(54.0), sx(38.6), sy(59.8), sx(39.4), sy(65.0))
            }
            g.draw(rim)

            // Nozdra a kralovske oko se zlatou duhovkou
            g.color = Color(0x3B, 0x28, 0x18)
            g.fill(Ellipse2D.Double(sx(31.8), sy(40.2), sx(2.6), sy(2.0)))

            g.color = Color(0x11, 0x18, 0x27)
            g.fill(Ellipse2D.Double(sx(41.2), sy(31.4), sx(5.0), sy(5.0)))
            g.color = Color(0xF5, 0x9E, 0x0B)
            g.fill(Ellipse2D.Double(sx(42.1), sy(32.3), sx(3.0), sy(3.0)))
            g.color = Color.WHITE
            g.fill(Ellipse2D.Double(sx(42.4), sy(32.5), sx(1.3), sy(1.3)))
        } finally {
            g.dispose()
        }

        val outFile = File(iconDir, targetPngName)
        ImageIO.write(img, "PNG", outFile)
    }
}

tasks.matching {
    it.name.contains("Ios", ignoreCase = true) &&
        (it.name.startsWith("compile") || it.name.startsWith("link") || it.name.contains("Framework"))
}.configureEach {
    dependsOn(generateIosIcon)
}
