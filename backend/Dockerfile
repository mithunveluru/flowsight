# not the alpine tag: it has no ARM build
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /build
COPY pom.xml .
RUN mvn dependency:go-offline -q
COPY src ./src
RUN mvn package -DskipTests -q
# Unpacked jars load faster than one nested jar, which matters on a small CPU share.
RUN mv target/*.jar app.jar && java -Djarmode=tools -jar app.jar extract --destination /build/out

# Switch from Alpine to Debian-based JRE so Tesseract OCR can be installed reliably.
# Alpine's tesseract packaging has been inconsistent across minor versions.
FROM eclipse-temurin:17-jre AS runner
RUN apt-get update && apt-get install -y --no-install-recommends \
        tesseract-ocr \
        tesseract-ocr-eng \
    && rm -rf /var/lib/apt/lists/*
RUN groupadd -g 1001 appgroup && useradd -u 1001 -g appgroup -s /bin/sh -m appuser \
    && install -d -o appuser -g appgroup /var/lib/flowsight
# "Today" and "this month" are read from the server clock. In UTC, a user in India could not enter
# today's transaction before 05:30.
ENV TZ=Asia/Kolkata
WORKDIR /app
COPY --from=builder --chown=appuser:appgroup /build/out/lib ./lib
COPY --from=builder --chown=appuser:appgroup /build/out/app.jar app.jar
USER appuser
EXPOSE 8080
# Sized for a 512 MB instance: half for the heap, the rest for the JVM itself and tesseract.
# Quick compiler and serial GC because a free Render instance took 3 minutes to boot.
ENTRYPOINT ["java", \
    "-XX:+UseContainerSupport", \
    "-XX:MaxRAMPercentage=50.0", \
    "-XX:TieredStopAtLevel=1", \
    "-XX:+UseSerialGC", \
    "-Djava.security.egd=file:/dev/./urandom", \
    "-jar", "app.jar"]
