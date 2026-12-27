# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-17-alpine AS builder
WORKDIR /build
RUN mkdir -p /root/.m2 && printf '<settings><mirrors><mirror><id>aliyun</id><mirrorOf>*</mirrorOf><name>Aliyun</name><url>https://maven.aliyun.com/repository/public</url></mirror></mirrors></settings>\n' > /root/.m2/settings.xml
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-alpine
RUN addgroup -S hdqn && adduser -S -G hdqn hdqn && mkdir -p /app/logs /app/uploads /app/data/backups && chown -R hdqn:hdqn /app
WORKDIR /app
COPY --from=builder /build/target/hdqn-platform.jar /app/app.jar
USER hdqn
ENV TZ=Asia/Shanghai \
    PORT=8080 \
    LOG_DIR=/app/logs \
    JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC"
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8080/api/v1/health | grep -q '"UP"' || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
