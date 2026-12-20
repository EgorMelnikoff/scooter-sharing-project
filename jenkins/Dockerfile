FROM jenkins/jenkins:lts-jdk21

USER root

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl gnupg \
    && install -m 0755 -d /etc/apt/keyrings \
    && curl -fsSL "https://download.docker.com/linux/$(. /etc/os-release && echo "$ID")/gpg" -o /etc/apt/keyrings/docker.asc \
    && chmod a+r /etc/apt/keyrings/docker.asc \
    && echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/$(. /etc/os-release && echo "$ID") $(. /etc/os-release && echo "$VERSION_CODENAME") stable" > /etc/apt/sources.list.d/docker.list \
    && apt-get update \
    && apt-get install -y --no-install-recommends docker-ce-cli docker-buildx-plugin docker-compose-plugin \
    && rm -rf /var/lib/apt/lists/*

COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt

COPY casc.yaml /usr/share/jenkins/ref/casc.yaml
COPY init.groovy.d/ /usr/share/jenkins/ref/init.groovy.d/
COPY docker-entrypoint.sh /usr/local/bin/jenkins-docker-entrypoint.sh
RUN chmod +x /usr/local/bin/jenkins-docker-entrypoint.sh

ENV JAVA_OPTS="-Djenkins.install.runSetupWizard=false -Xmx1024m"
ENV CASC_JENKINS_CONFIG=/usr/share/jenkins/ref/casc.yaml

ENTRYPOINT ["/usr/local/bin/jenkins-docker-entrypoint.sh"]
