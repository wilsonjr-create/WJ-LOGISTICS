FROM eclipse-temurin:25-jre-noble@sha256:4d4dcd22a86e89648ddee73ca484ae307df38d26c33a7475fe0b0458d2da2c0e

USER root

RUN set -eux; \
    packages="$(dpkg-query -W -f='${binary:Package} ${source:Package} ${Status}\n' | awk '$2 == "shadow" && $5 == "installed" {print $1}')"; \
    test -n "$packages"; \
    apt-get update; \
    DEBIAN_FRONTEND=noninteractive apt-get install -y \
        --no-install-recommends --only-upgrade $packages; \
    dpkg-query -W -f='${binary:Package} ${source:Version}\n' $packages > /tmp/shadow-versions; \
    while read -r package version; do \
        dpkg --compare-versions "$version" ge '1:4.13+dfsg1-4ubuntu3.4'; \
    done < /tmp/shadow-versions; \
    cat /tmp/shadow-versions; \
    rm /tmp/shadow-versions; \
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
