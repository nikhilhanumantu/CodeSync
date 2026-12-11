FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build/backend
COPY backend/pom.xml ./
COPY backend/src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jdk
RUN apt-get update && apt-get install -y --no-install-recommends python3 gcc g++ && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/backend/target/*.jar /app/backend/app.jar
COPY frontend /app/frontend
ENV PORT=8080
EXPOSE 8080
CMD ["sh", "-c", "java -Dserver.port=${PORT:-8080} -jar /app/backend/app.jar"]
