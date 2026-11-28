plugins {
    java
    id("org.springframework.boot") version "3.5.3"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "net.rolibrt"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

configurations {
    compileOnly {
        extendsFrom(configurations.annotationProcessor.get())
    }
}

// Testcontainers 1.21.2 (from Spring Boot 3.5.3) uses Docker API 1.32, which Docker 29 refuses
// ("client version 1.32 is too old"). GitHub's runners have Docker 29. Remove this line when
// Spring Boot brings 1.21.4 or newer.
extra["testcontainers.version"] = "1.21.4"

repositories {
    mavenCentral()
    maven("https://jitpack.io")
}

configurations.all {
    exclude(group = "ch.qos.logback", module = "logback-classic")
    exclude(group = "ch.qos.logback", module = "logback-core")
    exclude(group = "org.springframework.boot", module = "spring-boot-starter-logging")
    exclude(group = "org.apache.logging.log4j", module = "log4j-to-slf4j") // avoid cycles
}

dependencies {
    implementation("com.github.ua-parser:uap-java:1.5.4")
    implementation("com.google.guava:guava:32.1.2-jre")
    // https://mvnrepository.com/artifact/com.alibaba/easyexcel
    implementation("com.alibaba:easyexcel:4.0.3")
    implementation("org.apache.commons:commons-csv:1.11.0")
    implementation("com.warrenstrange:googleauth:1.5.0")
    implementation("commons-codec:commons-codec:1.16.1")
    implementation("com.google.zxing:core:3.5.1")
    implementation("com.google.zxing:javase:3.5.1")

    // Bootstrap and Bootstrap Icons, served from the jar under /webjars (no CDN at run time)
    implementation("org.webjars:bootstrap:5.3.8")
    implementation("org.webjars.npm:bootstrap-icons:1.13.2")
    implementation("org.webjars:webjars-locator-lite")

    runtimeOnly("org.mariadb.jdbc:mariadb-java-client")
    implementation("org.springframework.boot:spring-boot-starter-log4j2")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-web") {
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-logging")
    }
    implementation("org.thymeleaf.extras:thymeleaf-extras-springsecurity6")
    compileOnly("org.projectlombok:lombok")
    developmentOnly("org.springframework.boot:spring-boot-devtools")
    annotationProcessor("org.projectlombok:lombok")
    testImplementation("org.springframework.boot:spring-boot-starter-test") {
        exclude(group = "org.springframework.boot", module = "spring-boot-starter-logging")
    }
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:mariadb")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.bootJar {
    archiveFileName.set("itpreminder.jar")
}

tasks.withType<Test> {
    useJUnitPlatform {
        // ./gradlew test -PexcludeTags=integration runs only the unit tests (no Docker needed).
        // Several tags are separated by commas: -PexcludeTags=integration,slow
        (project.findProperty("excludeTags") as String?)
            ?.split(',')?.map(String::trim)?.filter(String::isNotEmpty)
            ?.let { excludeTags(*it.toTypedArray()) }
    }
}