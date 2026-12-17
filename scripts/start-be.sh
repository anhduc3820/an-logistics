#!/usr/bin/env bash
# Starts the backend (profile local) in the background. PostGIS, Redis and S3 must already be running.
# shellcheck source=scripts/_common.sh
. "$(dirname "$0")/_common.sh"
[ -f "$ROOT/infra/.env" ] || { echo "Missing infra/.env: copy infra/.env.example and change the passwords."; exit 1; }
start_process backend 8080 "$ROOT/backend" sh ./mvnw spring-boot:run \
  "-Dspring-boot.run.profiles=local" \
  "-Dspring-boot.run.jvmArguments=-Duser.timezone=UTC" \
  "-Dspring-boot.run.arguments=--spring.config.import=file:../infra/.env[.properties]"
wait_port backend 8080 300
