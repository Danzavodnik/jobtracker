# ---- Steg 1: bygg jar-filen ----
FROM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /app

# Beroenden hämtas i ett eget lager, så att de inte laddas ner igen när bara koden ändras
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Testerna körs i CI (de kräver Docker för Testcontainers)
RUN mvn -B -q package -DskipTests

# ---- Steg 2: en liten image med bara Java-runtime och jar-filen ----
FROM eclipse-temurin:21-jre
WORKDIR /app

# Kör inte som root
RUN groupadd --system app && useradd --system --gid app --no-create-home app

COPY --from=build /app/target/*.jar app.jar

USER app
EXPOSE 8080

# MaxRAMPercentage: låt JVM:en använda 75 % av containerns minne
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
