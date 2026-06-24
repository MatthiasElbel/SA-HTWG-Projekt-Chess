# ── Stage 1: Build fat JAR ────────────────────────────────────────────────────
FROM eclipse-temurin:17-jammy AS build

# Install sbt from the official sbt apt repository
RUN apt-get update && \
    apt-get install -y curl gnupg && \
    echo "deb https://repo.scala-sbt.org/scalasbt/debian all main" \
      | tee /etc/apt/sources.list.d/sbt.list && \
    curl -sL "https://keyserver.ubuntu.com/pks/lookup?op=get&search=0x2EE0EA64E40A89B84B2DF73499E82A75642AC823" \
      | apt-key add - && \
    apt-get update && \
    apt-get install -y sbt && \
    rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Cache dependency resolution separately from source compilation
COPY project/ project/
COPY build.sbt .
RUN sbt update

COPY src/ src/
RUN sbt assembly

# ── Stage 2: Minimal JRE runtime ─────────────────────────────────────────────
FROM eclipse-temurin:17-jre-jammy

WORKDIR /app
COPY --from=build /app/target/scala-3.3.3/chess-game.jar app.jar

EXPOSE 8080
EXPOSE 8079
ENTRYPOINT ["java", "-jar", "app.jar"]
