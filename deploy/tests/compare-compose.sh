#!/usr/bin/env bash
# For development: compares "app" and "db" in deploy/compose.yaml with compose.yaml in the root of the
# repository, and create-token.sh with its original. Fails if there is another difference than the intended ones.

set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."

services() {
	docker compose --env-file /dev/null --file "$1" --project-directory . config --no-interpolate | sed "s#$PWD/##; s#$PWD\$#.#" \
		| awk '/^[a-z]/ { inside = /^services:/; next } /^  [a-z]/ { wanted = /^  (app|db):/ } inside && wanted'
}

# "<" is the root, ">" is deploy/.
# shellcheck disable=SC2016 # The variables are part of the text.
readonly intended='<     build:
<       context: .
<       dockerfile: Dockerfile
>     image: ${SAMMICH_IMAGE:-ghcr.io/hafeezhaidari/sammich}:${SAMMICH_VERSION:?Set SAMMICH_VERSION in .env, see .env.example}
<       - ${SAMMICH_HTTP_BIND:-127.0.0.1}:${SAMMICH_HTTP_PORT:-8080}:8080
>       - 127.0.0.1:${SAMMICH_HTTP_PORT:-8080}:8080'

result=0
actual=$(diff <(services compose.yaml) <(services deploy/compose.yaml) | grep '^[<>]' || true)
if [[ $actual == "$intended" ]]; then
	echo "app and db have only the intended differences:"
else
	echo "app and db differ in another way than intended. All differences:"
	result=1
fi
echo "$actual"

if [[ $(sed 's#scripts/create-token.sh#./create-token.sh#' scripts/create-token.sh) == "$(< deploy/create-token.sh)" ]]; then
	echo "create-token.sh is the same as in scripts/."
else
	echo "create-token.sh differs from scripts/create-token.sh."
	result=1
fi
exit "$result"
