#!/usr/bin/env bash
set -euo pipefail

if [ "$(id -u)" = "0" ]; then
    if [ -S /var/run/docker.sock ]; then
        docker_gid="$(stat -c '%g' /var/run/docker.sock)"
        if ! getent group "$docker_gid" >/dev/null; then
            groupadd -g "$docker_gid" docker-host
        fi
        usermod -aG "$docker_gid" jenkins
    fi
    mkdir -p /var/jenkins_home/init.groovy.d
    if [ -d /usr/share/jenkins/ref/init.groovy.d ]; then
        cp -f /usr/share/jenkins/ref/init.groovy.d/*.groovy /var/jenkins_home/init.groovy.d/
    fi
    chown -R jenkins:jenkins /var/jenkins_home/init.groovy.d
    chown jenkins:jenkins /var/jenkins_home
    if command -v gosu >/dev/null 2>&1; then
        exec gosu jenkins /usr/local/bin/jenkins.sh "$@"
    fi
    exec runuser -u jenkins -- /usr/local/bin/jenkins.sh "$@"
fi

exec /usr/local/bin/jenkins.sh "$@"
