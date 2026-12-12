# Running tests

Run tests without Oracle, MongoDB, or SMTP:

```powershell
.\mvnw.cmd clean verify "-Dproptech.external-tests=false"
```

This activates the `without-external-tests` Maven profile, which excludes JUnit
tests tagged `@Tag("external")`. Tests still compile, and all untagged tests run.

Run the complete suite with external services and required environment variables
configured:

```powershell
.\mvnw.cmd clean verify
```

External tests remain enabled by default (also with
`-Dproptech.external-tests=true`). Tag new tests that require external services
with `org.junit.jupiter.api.Tag` and `@Tag("external")`. Full Spring application
context tests currently require Oracle through Flyway, even when the tested
method does not directly query the database.

The no-external-services build does not validate database integration, full-context
authentication/OTP flows, or SMTP delivery; run the full suite before shipping.
