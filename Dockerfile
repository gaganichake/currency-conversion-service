# the first stage of our build will use a maven 3.6.1 parent image
FROM maven:3.6.1-jdk-8-alpine AS MAVEN_BUILD

# copy the pom and src code to the container
COPY ./ ./

# package our application code
RUN mvn clean package

# the second stage of our build will use open jdk
FROM eclipse-temurin:17-jre

# copy only the artifacts we need from the first stage and discard the rest
COPY --from=MAVEN_BUILD /target/currency-conversion-service-0.0.12-SNAPSHOT.jar /app.jar

# set the startup command to execute the jar
CMD ["java", "-jar", "/app.jar"]
