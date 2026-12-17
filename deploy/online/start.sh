#!/bin/sh
set -eu

export SERVER_PORT="${PORT:-8080}"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:--Xms48m -Xmx224m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -XX:TieredStopAtLevel=1}"

if [ -n "${BOOTSTRAP_ADMIN_EMAIL:-}" ] || [ -n "${BOOTSTRAP_ADMIN_PASSWORD:-}" ]; then
    : "${BOOTSTRAP_ADMIN_EMAIL:?Missing Admin email}"
    : "${BOOTSTRAP_ADMIN_PASSWORD:?Missing Admin password}"
    java -jar /app/backend.jar --spring.profiles.active=online-demo,bootstrap
fi

unset BOOTSTRAP_ADMIN_EMAIL BOOTSTRAP_ADMIN_PASSWORD
exec java -jar /app/backend.jar --spring.profiles.active=online-demo
