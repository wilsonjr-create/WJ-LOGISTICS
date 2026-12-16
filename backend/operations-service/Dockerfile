FROM eclipse-temurin:25-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a

# Apply the audited Ubuntu glibc security updates.
# Re-evaluate the package versions and base digest together.
RUN set -eux; \
    apt-get update; \
    DEBIAN_FRONTEND=noninteractive apt-get install -y \
        --no-install-recommends \
        --only-upgrade \
        libc6=2.43-2ubuntu2.8 \
        libc-bin=2.43-2ubuntu2.8 \
        libc-gconv-modules-extra=2.43-2ubuntu2.8 \
        locales=2.43-2ubuntu2.8; \
    test "$(dpkg-query -W -f='${Version}' libc6)" = "2.43-2ubuntu2.8"; \
    test "$(dpkg-query -W -f='${Version}' libc-bin)" = "2.43-2ubuntu2.8"; \
    test "$(dpkg-query -W -f='${Version}' libc-gconv-modules-extra)" = "2.43-2ubuntu2.8"; \
    test "$(dpkg-query -W -f='${Version}' locales)" = "2.43-2ubuntu2.8"; \
    apt-get clean; \
    rm -rf /var/lib/apt/lists/*

WORKDIR /app

RUN groupadd --gid 10001 wjapp \
    && useradd --uid 10001 --gid 10001 \
       --no-create-home --shell /usr/sbin/nologin wjapp

COPY --chown=10001:10001 target/operations-service-0.0.1-SNAPSHOT.jar /app/application.jar
COPY --chown=10001:10001 target/classes/com/wjlogistics/health/ContainerHealthProbe.class /app/healthcheck/com/wjlogistics/health/ContainerHealthProbe.class

USER 10001:10001

EXPOSE 8082

ENTRYPOINT ["java", "-jar", "/app/application.jar"]
