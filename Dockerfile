# The service and its built screens in one image (docs/install.md). Settings come from the environment; nothing secret is in here.
FROM node:22-alpine AS screens
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 npm ci
COPY web/index.html web/vite.config.ts web/tsconfig.json ./
COPY web/public public
COPY web/src src
# FlowMat's screens have / on the origin the two share (docs/adr/ADR-002 decision 3).
RUN CRM_WEB_BASE=/crm/ npm run build

FROM eclipse-temurin:21-jdk AS service
WORKDIR /build
COPY gradlew build.gradle settings.gradle ./
COPY gradle gradle
COPY src/main src/main
RUN ./gradlew --no-daemon -q bootJar && mv build/libs/flowmat-crm-*-SNAPSHOT.jar app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S crm && adduser -S -G crm -H crm
WORKDIR /app
COPY --from=service /build/app.jar app.jar
COPY --from=screens /web/dist screens
USER crm
ENV CRM_PORT=8081 CRM_SCREENS=/app/screens
EXPOSE 8081
# Up means the service answers and reaches its database. FlowMat being down does not make this unhealthy: a restart would not help.
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=3 CMD wget -q -O /dev/null "http://127.0.0.1:${CRM_PORT}/actuator/health" || exit 1
# exec, so that a stop reaches the service and it finishes what it is doing.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
