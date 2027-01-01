FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B package -Dmaven.test.skip=true
FROM eclipse-temurin:21-jre
ADD --checksum=sha256:ca4a9dc14e06c3f84274eff3ffed0e5d4d3463141593e1159eb4a0904df6cd74 https://truststore.pki.rds.amazonaws.com/ap-south-1/ap-south-1-bundle.pem /etc/ssl/certs/rds.pem
RUN chmod 444 /etc/ssl/certs/rds.pem
COPY --from=build /src/target/*.jar /app.jar
USER 10001:10001
ENTRYPOINT ["java","-XX:ActiveProcessorCount=2","-jar","/app.jar"]
