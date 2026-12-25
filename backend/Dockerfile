# Builds the backend in two steps. Only the second one ends up on the server.
#
# Step 1 needs the whole Java development kit and Maven to turn the source code into a jar.
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src/main src/main
# The cache keeps downloaded libraries between builds, so only the first build is slow.
# The tests are left out here: they start containers of their own. Run them before with "mvnw test".
RUN --mount=type=cache,target=/root/.m2 \
    sh ./mvnw --batch-mode --quiet package -Dmaven.test.skip=true \
 && java -Djarmode=tools -jar target/*.jar extract --destination /app \
 && mv /app/namma-kovai-backend-*.jar /app/app.jar

# Step 2 only needs to run Java: about a third of the size, and no compiler for an intruder to use.
FROM eclipse-temurin:21-jre-alpine
# System packages repaired since the base image was made.
RUN apk upgrade --no-cache
# The app runs as a user without any rights, not as root. It may write to the photo folder only.
RUN adduser -D -H -u 10001 app && mkdir -p /data/uploads && chown app /data/uploads
WORKDIR /app
# The libraries rarely change, our code does. In two steps, an update sends only our small part.
COPY --from=build /app/lib lib
COPY --from=build /app/app.jar app.jar
USER app
ENV SPRING_PROFILES_ACTIVE=prod UPLOAD_DIR=/data/uploads
EXPOSE 8080
# Uses at most 60% of the container's memory for objects; Java itself needs the rest. If memory
# ever runs out, stop: Docker then starts a fresh container.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
