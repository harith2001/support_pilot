FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN mvn -pl agent-service -am -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/agent-service/target/agent-service-0.1.0-SNAPSHOT.jar /app/app.jar
COPY kb /app/kb
EXPOSE 8080
ENTRYPOINT ["bash", "-c", "for i in {1..60}; do (echo > /dev/tcp/core-system/8081) >/dev/null 2>&1 && (echo > /dev/tcp/mcp-server/8082) >/dev/null 2>&1 && break; sleep 1; done; exec java -jar /app/app.jar"]
