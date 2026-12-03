# syntax=docker/dockerfile:1

# ---------- Этап сборки ----------
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /workspace

# Сначала только pom.xml — слой с зависимостями переиспользуется, пока не менялся pom.
COPY pom.xml ./
COPY src ./src

# Тесты выполняются отдельно (mvn verify / CI), в образ их не запускаем.
# Ограничиваем heap Maven, чтобы сборка переживала окружения с малым объёмом RAM.
ENV MAVEN_OPTS="-Xmx512m -XX:MaxMetaspaceSize=256m"
RUN mvn -B -ntp -Dmaven.test.skip=true package

# ---------- Этап выполнения ----------
FROM eclipse-temurin:21-jre

# curl нужен для HEALTHCHECK и диагностики контейнера.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /workspace/target/user-project-service-*.jar /app/app.jar

# Непривилегированный пользователь (числовой uid, чтобы не зависеть от /etc/passwd).
USER 10001

EXPOSE 8081

ENV JAVA_OPTS="-XX:MaxRAMPercentage=70" \
    SERVER_PORT=8081

# exec + sh -c, чтобы JAVA_OPTS из окружения применялся и сигналы доходили до java.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
