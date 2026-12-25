plugins {
    id("raidos.jvm.library")
    application
}

application {
    mainClass.set("dev.yantra.raidos.tools.snoop.MainKt")
}

dependencies {
    implementation(project(":bike:protocol"))
}
