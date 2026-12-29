plugins { alias(libs.plugins.kotlin.jvm) }

kotlin { jvmToolchain(21); compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) } }
java { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
// tylko funkcje Javy 8 – te są w każdym obsługiwanym Androidzie (nowsze przechodziły kompilację, a w telefonie zamykałyby aplikację)
tasks.named<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>("compileKotlin") { compilerOptions.freeCompilerArgs.add("-Xjdk-release=1.8") }

dependencies {
    api(libs.gson)
    testImplementation(libs.junit)
}

// java -cp … io.github.plazel.zbiorkominfo.core.PorownajKt – porównanie z wynikami strony (t/android/)
tasks.register("wypiszKlasy") {
    val cp = sourceSets.test.get().runtimeClasspath
    dependsOn("testClasses")
    doLast { println(cp.asPath) }
}
