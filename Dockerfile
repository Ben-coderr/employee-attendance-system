# Container for the web application (backend + built React UI). Used for the cloud demo (Railway);
# on the company server the jar can also be run directly (docs/15-installation-guide.md).
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY backend/pom.xml backend/pom.xml
RUN mvn -q -f backend/pom.xml dependency:go-offline
COPY backend/src backend/src
RUN mvn -q -f backend/pom.xml -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/backend/target/attendance-system.jar app.jar
COPY data/Attendance_Dataset.xlsx data/Attendance_Dataset.xlsx
ENV APP_INITIAL_DATASET=/app/data/Attendance_Dataset.xlsx \
    APP_SOCKET_ENABLED=false \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
# PORT is set by the hosting platform; 8080 otherwise
CMD ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar app.jar"]
