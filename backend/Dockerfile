FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests package

FROM build AS evaluation
COPY src/test/java/com/swaploop/agent src/test/java/com/swaploop/agent
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp test
ENTRYPOINT ["java","-Xmx512m","-cp","target/classes:target/test-classes","com.swaploop.agent.MatchEvaluation"]

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir -p /app/uploads && chown 10001:10001 /app/uploads
COPY --from=build /src/target/backend-*.jar /app/server.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/server.jar"]
