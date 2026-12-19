plugins {
    id("com.android.asset-pack")
}

val rawVersionInput = (project.findProperty("adoktl.version") as String?)
    ?: System.getenv("ADOKTL_VERSION_TAG")
    ?: rootProject.version.toString()
val parsedVersion = AdoktlPackaging.parseVersion(rawVersionInput, "full")

val syncAssetPack by tasks.registering {
    val assetsDir = rootProject.file("shared-assets")
    val fullI18nDir = rootProject.file("shared-i18n/full")
    val outDir = project.file("src/main/assets")
    val rawTag = parsedVersion.rawTag
    inputs.dir(assetsDir)
    inputs.dir(fullI18nDir)
    inputs.property("rawTag", rawTag)
    outputs.dir(outDir)
    doLast {
        AdoktlPackaging.syncUnpackedResources(assetsDir, fullI18nDir, rawTag, outDir)
    }
}

assetPack {
    packName.set("adoktl_resources")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}

tasks.configureEach {
    if (name != "syncAssetPack" && (name.contains("asset", ignoreCase = true) || name == "preBuild" || name.startsWith("generate"))) {
        dependsOn(syncAssetPack)
    }
}
