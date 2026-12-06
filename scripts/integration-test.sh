#!/bin/sh
# Runs the MQTT integration test against a throwaway loopback Mosquitto
# started with Docker Compose. The broker is removed on exit.
set -eu

SCRIPT_DIR=$(dirname "$0")
cd "$SCRIPT_DIR/.."
PROJECT_ROOT=$PWD
PROJECT_NAME="eclipse-publisher-it-$$"
MQTT_TEST_PORT=$((20000 + $$ % 40000))
export MQTT_TEST_PORT
export MQTT_INTEGRATION_URL="tcp://127.0.0.1:$MQTT_TEST_PORT"

cleanup() {
  docker compose --file "$PROJECT_ROOT/docker-compose.yml" --project-name "$PROJECT_NAME" down --volumes --remove-orphans
}
trap cleanup EXIT

docker compose --file "$PROJECT_ROOT/docker-compose.yml" --project-name "$PROJECT_NAME" up --detach --wait
./mvnw -B -ntp verify -Dtest=MqttIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false
