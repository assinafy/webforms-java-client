# Installation

## Requirements

- Java 25 or later (the artifact is compiled to Java 25 bytecode)
- Maven 3.9.16 or newer 3.x (the wrapper pins 3.9.16); use a Gradle release that supports JDK 25
- TLS 1.2 or later: the client refuses TLS 1.0 and 1.1

The artifact runs on Java 25 and every later compatible JDK. The included wrapper pins Maven 3.9.16, and CI
compiles, tests, and packages the release artifacts on the current JDK 25 LTS.

Versions available on Maven Central need no repository entry or credentials. If your version is available
only on [GitHub Packages](#github-packages), configure that repository before resolving the dependency.

## Maven

Add the dependency to your `pom.xml`:

```xml
<dependency>
    <groupId>com.assinafy</groupId>
    <artifactId>webforms-java-client-sdk</artifactId>
    <version>2.16.0</version>
</dependency>
```

Then run:

```bash
mvn verify
```

For an application consuming the released package, `mvn verify` or `mvn package` resolves the dependency as
part of the normal build. For SDK development, prefer the checked-in Maven Wrapper so every environment uses
the repository-pinned Maven release: `./mvnw verify`.

## Gradle

```groovy
dependencies {
    implementation 'com.assinafy:webforms-java-client-sdk:2.16.0'
}
```

Or with Kotlin DSL:

```kotlin
dependencies {
    implementation("com.assinafy:webforms-java-client-sdk:2.16.0")
}
```

## GitHub Packages

To install from GitHub Packages, add the repository
to your `pom.xml`:

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/assinafy/webforms-java-client</url>
    </repository>
</repositories>
```

And configure authentication in `~/.m2/settings.xml`:

```xml
<servers>
    <server>
        <id>github</id>
        <username>YOUR_GITHUB_USERNAME</username>
        <password>${env.GITHUB_TOKEN}</password>
    </server>
</servers>
```

For local installs, `GITHUB_TOKEN` must be a GitHub personal access token (classic) with `read:packages` and
access to the repository. `GITHUB_TOKEN` supplied to GitHub Actions is repository-scoped; do not put a token in
`pom.xml` or commit `settings.xml`.

For Gradle, declare the same authenticated repository:

```groovy
repositories {
    maven {
        url = uri("https://maven.pkg.github.com/assinafy/webforms-java-client")
        credentials {
            username = System.getenv("GITHUB_ACTOR") ?: System.getenv("GITHUB_USERNAME")
            password = System.getenv("GITHUB_TOKEN")
        }
    }
}
```

Set `GITHUB_USERNAME` for local Gradle builds; GitHub Actions supplies `GITHUB_ACTOR`. In both environments,
`GITHUB_TOKEN` must have access to the package.

## Environment Variables

Set these variables in your shell or deployment secret manager:

```bash
export ASSINAFY_API_KEY=k_your_api_key
export ASSINAFY_ACCOUNT_ID=your_account_id
```

The SDK does not load `.env` files itself; pass values explicitly through `AssinafyClientOptions`. Do not
commit local environment or Maven settings files containing credentials. In CI, store both variables as
masked secrets and pass them only to jobs that need sandbox access. Production credentials must never be used
by test jobs.

```java
AssinafyClient client = new AssinafyClient(new AssinafyClientOptions()
    .setApiKey(System.getenv("ASSINAFY_API_KEY"))
    .setAccountId(System.getenv("ASSINAFY_ACCOUNT_ID")));
```

## Transitive Dependencies

The SDK pulls in:

| Dependency | Version | Purpose |
|---|---:|---|
| `com.squareup.okhttp3:okhttp-jvm` | 5.5.1 | HTTP client |
| `com.fasterxml.jackson.core:jackson-databind` | 2.21.10 | JSON data binding |
| `com.fasterxml.jackson.core:jackson-core` | 2.21.10 | JSON streaming |
| `com.fasterxml.jackson.core:jackson-annotations` | 2.21 | JSON model annotations |
| `com.squareup.okio:okio-jvm` | 3.18.2 | OkHttp I/O runtime |

Jackson follows the [2.21 LTS line](https://github.com/FasterXML/jackson/wiki/Jackson-Releases).
Patch updates stay within that line; libraries without an LTS channel use supported stable releases.

## Building and sandbox tests

Use Java 25 and Maven 3.9.16–3.x. `./mvnw verify` runs the unit suite; `./mvnw -DskipTests -Prelease package`
builds sources and Javadoc with all doclint checks and warnings treated as errors.

`LiveSmokeTest` runs only when `ASSINAFY_API_KEY` and `ASSINAFY_ACCOUNT_ID` are set to a sandbox workspace.
`ASSINAFY_BASE_URL` defaults to `https://sandbox.assinafy.com.br/v1`; any other host is rejected.
`ASSINAFY_TEST_EMAIL` and `ASSINAFY_SECOND_TEST_EMAIL` supply separately authorized test recipients.
Sending real notifications additionally requires `ASSINAFY_LIVE_EMAILS=true`. The suite creates and deletes
sandbox resources, runs one case every ten seconds, and must run only once per workspace at a time.
Missing plan resources or undeployed router routes skip the affected case; authorization and rate-limit errors fail.

```bash
./mvnw test -Dtest=LiveSmokeTest -DfailIfNoSpecifiedTests=false
```

Certificate ownership, OTP completion and biometric consent/capture require a human. Keep production keys out
of test environments. Local `AGENTS.md` and `CLAUDE.md` are intentionally excluded from version control.
