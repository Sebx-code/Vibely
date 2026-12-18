FROM eclipse-temurin:25.0.5.1_2-jdk-noble@sha256:0538ad255ad3893e3598b0b46f0314ae258481d483428c28f0ec3743602ac210 AS build

# The Kotlin wrapper downloads and verifies its toolchain on a clean builder.
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl unzip \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /workspace
COPY --chmod=0755 kotlin ./kotlin
COPY libs.versions.toml ./
COPY core/ ./core/
COPY server/ ./server/
# Only the shared JVM code and the API are needed for packaging on Linux.
RUN printf 'modules:\n  - core\n  - server\n' > project.yaml \
    && ./kotlin package -m server -p jvm -f executable-jar

FROM eclipse-temurin:25.0.5.1_2-jre-noble@sha256:4d4dcd22a86e89648ddee73ca484ae307df38d26c33a7475fe0b0458d2da2c0e

WORKDIR /app
COPY --from=build --chmod=0444 /workspace/build/tasks/_server_executableJarJvm/server-jvm-executable.jar /app/vibely.jar
ENV VIBELY_BACKEND=supabase
USER 10001:10001
EXPOSE 10000
CMD ["java", "-Djava.awt.headless=true", "-XX:MaxRAMPercentage=50.0", "-jar", "/app/vibely.jar"]
