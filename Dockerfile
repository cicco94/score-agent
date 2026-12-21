# ==========================================
# BUILD STAGE (same as score-manager: Java 27 from Adoptium, Maven wrapper)
# ==========================================
FROM ubuntu:24.04 AS build

ENV DEBIAN_FRONTEND=noninteractive
ENV JAVA_HOME=/opt/java
ENV PATH="${JAVA_HOME}/bin:${PATH}"

# Install build dependencies
RUN apt-get update && \
    apt-get install -y --no-install-recommends \
    ca-certificates \
    curl \
    tar \
    gzip && \
    rm -rf /var/lib/apt/lists/*

# Install Java 27 JDK
RUN mkdir -p /opt/java && \
    curl -fsSL \
    "https://api.adoptium.net/v3/binary/latest/27/ga/linux/x64/jdk/hotspot/normal/eclipse" \
    -o /tmp/jdk.tar.gz && \
    tar -xzf /tmp/jdk.tar.gz -C /opt/java --strip-components=1 && \
    rm /tmp/jdk.tar.gz

WORKDIR /app

# Copy Maven Wrapper
COPY pom.xml .
COPY .mvn .mvn
COPY mvnw .

RUN chmod +x mvnw

# Download Maven dependencies
RUN ./mvnw dependency:go-offline

# Build application
COPY src ./src

RUN ./mvnw clean package -DskipTests


# ==========================================
# RUNTIME STAGE
# ==========================================
FROM ubuntu:24.04

ENV DEBIAN_FRONTEND=noninteractive
ENV JAVA_HOME=/opt/java
ENV PATH="${JAVA_HOME}/bin:${PATH}"
ENV PORT=8080

# Install runtime dependencies
RUN apt-get update && \
    apt-get install -y --no-install-recommends \
    ca-certificates \
    curl \
    tar \
    gzip && \
    rm -rf /var/lib/apt/lists/*

# Install Java 27 JRE
RUN mkdir -p /opt/java && \
    curl -fsSL \
    "https://api.adoptium.net/v3/binary/latest/27/ga/linux/x64/jre/hotspot/normal/eclipse" \
    -o /tmp/jre.tar.gz && \
    tar -xzf /tmp/jre.tar.gz -C /opt/java --strip-components=1 && \
    rm /tmp/jre.tar.gz

WORKDIR /app

# Copy application JAR
COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080

# Start Spring Boot application
ENTRYPOINT ["sh", "-c", "java -Dserver.port=${PORT:-8080} -jar app.jar"]
