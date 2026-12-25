# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-17-alpine AS builder
WORKDIR /build
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-alpine
RUN addgroup -S qingmei && adduser -S -G qingmei qingmei && mkdir -p /app/logs && chown -R qingmei:qingmei /app
WORKDIR /app
COPY --from=builder /build/target/henu-youth-platform.jar /app/app.jar
USER qingmei
ENV TZ=Asia/Shanghai \
    PORT=8080 \
    LOG_DIR=/app/logs \
    JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC"
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8080/api/v1/health | grep -q '"UP"' || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
