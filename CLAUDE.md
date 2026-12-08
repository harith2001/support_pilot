# Core-system

Run `mvnw.cmd -DskipTests compile` on Windows.

Run `./mvnw -DskipTests compile` on Linux or macOS.

Run `mvnw.cmd test` on Windows.

Run `./mvnw test` on Linux or macOS.

Run `mvnw.cmd -pl core-system spring-boot:run` on Windows.

Run `./mvnw -pl core-system spring-boot:run` on Linux or macOS.

Add `-Dspring-boot.run.profiles=dev` when you start the dev profile.

The dev API key name is `CORE_API_KEY`.

The dev default key is `dev-core-key` when `CORE_API_KEY` is absent and the profile is `dev`.

Run `docker compose up -d postgres`.

The model must not supply customerId.

Core-system listens on port 8081.

The C-1002 account id is `11111111-1111-1111-1111-111111111002`.
