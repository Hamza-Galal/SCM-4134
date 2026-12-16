FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app app
COPY target/service-b-seat-capacity.jar app.jar
USER app
EXPOSE 9090 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]