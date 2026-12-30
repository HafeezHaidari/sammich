#!/usr/bin/env bash
# Runs a separate stack for the test with Claude, with its own passwords, volume and port.
#
# "start" opens a Cloudflare Quick Tunnel, so the app is reachable from the internet until "stop".
# Secrets never appear in arguments, output or environment variables. Works with Bash 3.2.

# No tracing, and no automatic export of variables, even if the caller's shell passes them on.
set +xva
set -euo pipefail

# The caller's settings are for the normal stack, or could start more than the services named here.
for variable in "${!SAMMICH_@}" "${!COMPOSE_@}"; do
	unset "$variable"
done
unset password token

cd "$(dirname "${BASH_SOURCE[0]}")/.."

readonly project=sammich-claude-test
readonly env_file=.env.claude-test
# What Compose reads instead of .env, which belongs to the normal stack.
compose_env=$env_file
readonly local_url=http://127.0.0.1:18080

usage() {
	echo "Usage: scripts/claude-test.sh start [--local] | status | stop" >&2
	echo "--local starts everything except the tunnel." >&2
	exit 2
}

fail() {
	echo "$1" >&2
	exit 1
}

compose() {
	docker compose --progress quiet --project-name "$project" --env-file "$compose_env" \
		--file compose.yaml --file compose.claude-test.yaml --profile tunnel "$@"
}

# Prints the ID of a service's running container, or nothing.
container() {
	docker ps --quiet --filter "label=com.docker.compose.project=$project" \
		--filter "label=com.docker.compose.service=$1"
}

volume_exists() {
	[[ -n $(docker volume ls --quiet --filter "label=com.docker.compose.project=$project") ]]
}

confirm() {
	local answer=
	printf '%s Type "yes" to continue: ' "$1"
	read -r answer || echo
	[[ $answer == yes ]]
}

create_env_file() {
	if [[ -e $env_file ]]; then
		chmod 600 "$env_file"
		return
	fi
	if volume_exists; then
		fail "$env_file is missing, but its database still exists. Run \"scripts/claude-test.sh stop\" first."
	fi
	local db owner
	db=$(openssl rand -hex 32)
	owner=$(openssl rand -hex 32)
	(umask 077 && printf 'SAMMICH_DB_PASSWORD=%s\nSAMMICH_OWNER_PASSWORD=%s\n' "$db" "$owner" > "$env_file")
	echo "Created $env_file with random passwords."
}

# Only the log of the current run counts, because every start gets a new address.
tunnel_log() {
	docker logs --since "$(docker inspect --format '{{.State.StartedAt}}' "$1")" "$1" 2>&1
}

# Prints the public address of a running tunnel, or nothing.
tunnel_address() {
	tunnel_log "$1" | grep -Eo 'https://[a-z0-9-]+\.trycloudflare\.com' | grep -v '^https://api\.' | tail -n 1 || true
}

close_tunnel() {
	echo "Closing the tunnel, because the start did not finish." >&2
	docker ps --all --quiet --filter "label=com.docker.compose.project=$project" \
		--filter "label=com.docker.compose.service=tunnel" | xargs docker rm --force > /dev/null \
		|| echo "This failed. Run \"scripts/claude-test.sh stop\"." >&2
}

# Sets "address" once the app answers through the tunnel.
wait_for_tunnel() {
	local id status end=$((SECONDS + 120))
	echo "Waiting for the public address ..."
	while ((SECONDS < end)); do
		sleep 2
		id=$(container tunnel)
		[[ -n $id ]] || fail "The tunnel has stopped. Quick Tunnels may be unavailable, so try again later."
		# Asking for the name before the tunnel is connected could store "unknown" in the DNS cache.
		tunnel_log "$id" | grep -q 'Registered tunnel connection' || continue
		address=$(tunnel_address "$id")
		[[ -n $address ]] || continue
		status=$(curl -q --silent --output /dev/null --write-out '%{http_code}' --max-time 10 \
			--request POST "$address/mcp" || true)
		[[ $status != 401 ]] || return 0
	done
	fail "The app did not answer at the public address within 2 minutes."
}

# Sets "password" to the owner password.
read_password() {
	local name value
	password=
	while IFS='=' read -r name value; do
		[[ $name != SAMMICH_OWNER_PASSWORD ]] || password=$value
	done < "$env_file"
	[[ -n $password ]] || fail "$env_file has no SAMMICH_OWNER_PASSWORD."
}

create_token() {
	read_password
	# Hides the prompt for the password, but no errors.
	token=$(printf '%s\n' "$password" \
		| SAMMICH_URL=$local_url scripts/create-token.sh CLAUDE "Test with Claude" \
			2> >(grep -v '^Owner password: $' >&2)) || fail "Could not create the token."
	unset password
	if [[ $(uname) == Darwin ]]; then
		printf '%s' "$token" | pbcopy || fail "Could not copy the token to the clipboard."
		echo "Token: copied to the clipboard. It is not shown, and a new start creates another one."
	else
		echo "Token: $token"
	fi
	unset token
}

start() {
	local id address=
	id=$(container tunnel)
	if [[ $1 == public && -z $id ]]; then
		echo "This makes the app reachable from the internet until you run \"scripts/claude-test.sh stop\"."
		echo "Everybody with the address can send requests. Only the token and the password protect the data."
		confirm "Start the tunnel?" || fail "Nothing was started."
	fi

	create_env_file
	echo "Building and starting the stack. The first time takes a few minutes ..."
	compose up --build --detach --wait app db

	if [[ $1 == public ]]; then
		if [[ -z $id ]]; then
			trap close_tunnel EXIT
			compose up --detach --no-deps tunnel
		fi
		wait_for_tunnel
	fi
	create_token
	trap - EXIT

	if [[ $1 == public ]]; then
		echo "Address for the connector: $address/mcp"
	else
		echo "Local address: $local_url/mcp"
		[[ -z $id ]] || echo "The tunnel of an earlier start is still open. \"stop\" closes it."
	fi
	echo "Remove everything after the test: scripts/claude-test.sh stop"
}

status() {
	local service id health tunnel address
	for service in app db; do
		id=$(container "$service")
		health="not running"
		[[ -z $id ]] || health=$(docker inspect --format '{{.State.Health.Status}}' "$id")
		echo "$service: $health"
	done
	tunnel=$(container tunnel)
	address=
	[[ -z $tunnel ]] || address=$(tunnel_address "$tunnel")
	echo "tunnel: ${address:-$([[ -n $tunnel ]] && echo "no address yet" || echo "not running")}"

	id=$(container db)
	[[ -n $id ]] || fail "The stack is not running."
	# Numbers and times only. The app stores the last use at most every 5 minutes.
	docker exec "$id" psql --username sammich --dbname sammich --no-psqlrc --quiet --tuples-only --no-align --command "
		SELECT 'token last used: ' || coalesce(to_char(max(last_used_at) AT TIME ZONE 'UTC',
		       'YYYY-MM-DD HH24:MI \"UTC, up to 5 minutes later\"'), 'never')
		FROM access_token WHERE kind = 'CLAUDE'
		UNION ALL SELECT 'products: ' || count(*) FROM product
		UNION ALL SELECT 'entries: ' || count(*) FROM meal_entry
		UNION ALL SELECT 'targets: ' || count(*) FROM targets"

	id=$(container app)
	[[ -n $id ]] || fail "The app is not running."
	echo "last requests:"
	docker logs "$id" 2> /dev/null | grep '^access ' | tail -n 20 || echo "none"
}

stop() {
	if [[ ! -e $env_file ]]; then
		# Compose demands both passwords, even for removing.
		compose_env=/dev/null
		export SAMMICH_DB_PASSWORD=unused SAMMICH_OWNER_PASSWORD=unused
	fi
	compose down
	echo "The tunnel and the stack are stopped."
	if [[ ! -e $env_file ]] && ! volume_exists; then
		return
	fi
	if ! confirm "Delete all data of the test and $env_file?"; then
		echo "Kept. The next start uses them again."
		return
	fi
	compose down --volumes --rmi local
	rm -f "$env_file"
	echo "Deleted."
}

case "$#:${1:-}:${2:-}" in
	1:start:) start public ;;
	2:start:--local) start local ;;
	1:status:) status ;;
	1:stop:) stop ;;
	*) usage ;;
esac
