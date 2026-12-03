plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(ktorLibs.plugins.ktor)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
    alias(libs.plugins.cyclonedx)
}

group = "com.ctfp"
version = "1.0.0-SNAPSHOT"

application {
    mainClass = "io.ktor.server.netty.EngineMain"
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        optIn.add("io.ktor.utils.io.ExperimentalKtorApi")
    }
}

detekt {
    config.setFrom("config/detekt.yml")
    buildUponDefaultConfig = true
    baseline = file("config/detekt-baseline.xml")
}

kover {
    reports {
        filters {
            excludes {
                classes("com.ctfp.GenerateOpenApiKt")
            }
        }
    }
}

dependencies {
    implementation(ktorLibs.network.tls)
    implementation(ktorLibs.serialization.kotlinx.json)
    implementation(ktorLibs.server.auth)
    implementation(ktorLibs.server.auth.jwt)
    implementation(ktorLibs.server.autoHeadResponse)
    implementation(ktorLibs.server.callId)
    implementation(ktorLibs.server.callLogging)
    implementation(ktorLibs.server.compression)
    implementation(ktorLibs.server.conditionalHeaders)
    implementation(ktorLibs.server.contentNegotiation)
    implementation(ktorLibs.server.core)
    implementation(ktorLibs.server.forwardedHeader)
    implementation(ktorLibs.server.hsts)
    implementation(ktorLibs.server.metrics.micrometer)
    implementation(ktorLibs.server.netty)
    implementation(ktorLibs.server.partialContent)
    implementation(ktorLibs.server.rateLimit)
    implementation(ktorLibs.server.requestValidation)
    implementation(ktorLibs.server.routingOpenapi)
    implementation(ktorLibs.server.statusPages)
    implementation(ktorLibs.server.swagger)
    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.dao)
    implementation(libs.exposed.datetime)
    implementation(libs.exposed.json)
    implementation(libs.flyway.core)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.kotlinmailer.smtp)
    implementation(libs.h2database.h2)
    implementation(libs.logback.classic)
    implementation(libs.micrometer.registry.prometheus)
    implementation(libs.micrometer.registry.otlp)
    implementation(platform(libs.opentelemetry.instrumentation.bom.alpha))
    implementation(libs.opentelemetry.ktor)
    implementation(libs.opentelemetry.jdbc)
    implementation(libs.opentelemetry.logback.mdc)
    implementation(libs.opentelemetry.sdk.autoconfigure)
    implementation(libs.opentelemetry.exporter.otlp)
    implementation(libs.postgresql)
    implementation(libs.bouncycastle.bcprov)
    implementation(libs.kotlinx.serialization.hocon)
    implementation(libs.zip4j)

    testImplementation(kotlin("test"))
    testImplementation(ktorLibs.server.testHost)
    testImplementation(libs.exposed.migration.core)
    testImplementation(libs.exposed.migration.jdbc)
    testImplementation(libs.testcontainers.postgresql)
}

tasks.test {
    environment(
        "UPLOADS_DIR",
        layout.buildDirectory
            .dir("test-uploads")
            .get()
            .asFile.absolutePath,
    )
    environment("UPLOADS_MAX_BYTES", "1048576")
    environment(
        "SETTINGS_FILE",
        layout.buildDirectory
            .file("test-settings.conf")
            .get()
            .asFile.absolutePath,
    )
    environment("SEED", "false")
    environment("JWT_SECRET", "test-only-jwt-secret-0123456789abcdef")
    environment("METRICS_TOKEN", "test-metrics-token")
    environment("RATE_LIMIT_GLOBAL", "100000")
    environment("RATE_LIMIT_AUTH", "100000")
    environment("RATE_LIMIT_SUBMISSIONS", "100000")
}

tasks.register<JavaExec>("generateOpenApi") {
    group = "documentation"
    description = "Generates the OpenAPI documentation to openapi.json"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "com.ctfp.GenerateOpenApiKt"
    args(
        layout.projectDirectory
            .file("openapi.json")
            .asFile.path,
        project.version.toString(),
    )
}

// SBOM of what ships in the fat jar: build/reports/cyclonedx-direct/bom.json
tasks.cyclonedxDirectBom {
    includeConfigs = listOf("runtimeClasspath")
    projectType = org.cyclonedx.model.Component.Type.APPLICATION
}

tasks.register<JavaExec>("generateMigration") {
    group = "build"
    description = "Diffs the Exposed tables against a Postgres database and writes the next Flyway migration"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "com.ctfp.GenerateMigrationKt"
}

ktor {
    openApi {
        enabled = true
        codeInferenceEnabled = true
        onlyCommented = false
    }
}
