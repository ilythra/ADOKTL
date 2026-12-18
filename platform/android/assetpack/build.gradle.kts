plugins {
    id("com.android.asset-pack")
}

val syncAssetPack by tasks.registering(Sync::class) {
    val packTask = project(":core").tasks.named("buildResourcePack")
    dependsOn(packTask)
    from(packTask.map { it.outputs.files.singleFile })
    into(project.file("src/main/assets"))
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
