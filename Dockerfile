# the first stage of our build uses Maven 3.9 with Java 17 (Spring Boot 3 needs Java 17+)
FROM maven:3.9-eclipse-temurin-17 AS MAVEN_BUILD

# copy the pom and src code to the container
COPY ./ ./

# package our application code
RUN mvn clean package

# the second stage of our build will use open jdk
FROM eclipse-temurin:17-jre

# copy only the artifacts we need from the first stage and discard the rest
COPY --from=MAVEN_BUILD /target/currency-conversion-service-0.0.13-SNAPSHOT.jar /app.jar

# set the startup command to execute the jar
CMD ["java", "-jar", "/app.jar"]
