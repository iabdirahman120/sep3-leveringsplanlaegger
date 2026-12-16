# Domæneserveren (Java). Bygges med repo-roden som kontekst, fordi
# proto/delivery.proto skal med: Maven genererer gRPC-koden ud fra den.

# Trin 1: byg jar-filen med Maven.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY proto ./proto
COPY domain/pom.xml ./domain/pom.xml
COPY domain/src ./domain/src
RUN mvn -q -f domain/pom.xml -DskipTests package

# Trin 2: kør jar-filen på et lille billede uden Maven og kildekode.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/domain/target/delivery-domain-0.1.0.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
