FROM maven:3.10.2-eclipse-temurin-25-noble@sha256:db9554e1ea4a75d085d4bd2b66ea3d637cdf71c964823a1302d18b21bd60a558 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B -q
COPY src ./src
RUN mvn test-compile -B -q

FROM build AS test
CMD ["mvn", "--batch-mode", "--no-transfer-progress", "verify"]
