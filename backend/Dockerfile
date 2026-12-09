FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /app
ENV MAVEN_OPTS=-Xmx512m
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -ntp dependency:go-offline
COPY src ./src
RUN ./mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN apt-get update && apt-get install -y --no-install-recommends fontconfig fonts-dejavu-core curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 mundi && useradd --uid 10001 --gid mundi --create-home mundi
WORKDIR /app
COPY --from=build --chown=mundi:mundi /app/target/mundi-api-0.0.1-SNAPSHOT.jar app.jar
ENV SERVER_ADDRESS=0.0.0.0 PORT=8080
ENV JAVA_TOOL_OPTIONS="-Xmx512m -XX:+ExitOnOutOfMemoryError -Djava.awt.headless=true -Dcom.sun.security.enableAIAcaIssuers=true -Dcom.sun.security.allowedAIALocations=http://secure.globalsign.com/cacert/rnpicpedugr46ovtlsca2025.crt"
USER mundi
EXPOSE 8080
CMD ["java", "-jar", "app.jar"]
