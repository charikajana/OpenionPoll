# Stage 1: Build WAR with Maven & OpenJDK 21
FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests -B

# Stage 2: Open-Source Apache Tomcat 10.1 (Jakarta EE 10 / Java 21)
FROM tomcat:10.1-jdk21-temurin-alpine
RUN rm -rf /usr/local/tomcat/webapps/*
COPY --from=builder /app/target/opinion-poll-*.war /usr/local/tomcat/webapps/ROOT.war
EXPOSE 8080
CMD ["catalina.sh", "run"]
