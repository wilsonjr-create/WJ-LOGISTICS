FROM eclipse-temurin:25-jre

WORKDIR /app

RUN groupadd --gid 10001 wjapp \
    && useradd --uid 10001 --gid 10001 \
       --no-create-home --shell /usr/sbin/nologin wjapp

COPY --chown=10001:10001 target/operations-service-0.0.1-SNAPSHOT.jar /app/application.jar
COPY --chown=10001:10001 target/classes/com/wjlogistics/health/ContainerHealthProbe.class /app/healthcheck/com/wjlogistics/health/ContainerHealthProbe.class

USER 10001:10001

EXPOSE 8082

ENTRYPOINT ["java", "-jar", "/app/application.jar"]
