plugins {
	java
	id("org.springframework.boot") version "4.1.3"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.woorizip"
version = "0.0.1-SNAPSHOT"
description = "woorizip API server"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.flywaydb:flyway-database-postgresql")
	// Boot 4.1.x에 맞는 springdoc은 3.1.x~3.2.x다 (springdoc FAQ 호환표).
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-api:3.2.1")
	// S3: 업로드 확인(HeadObject)과 자격 증명. POST 방식 업로드 서명은 SDK가 지원하지 않아 직접 만든다(infra.storage).
	implementation(platform("software.amazon.awssdk:bom:2.59.15"))
	implementation("software.amazon.awssdk:s3")
	runtimeOnly("org.postgresql:postgresql")
	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
	testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	// 개발용 버킷 확인 테스트가 IAM Identity Center(짧게 사는 로그인) 자격 증명을 읽는다.
	testRuntimeOnly("software.amazon.awssdk:sso")
	testRuntimeOnly("software.amazon.awssdk:ssooidc")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
}
