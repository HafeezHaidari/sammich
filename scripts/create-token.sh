#!/usr/bin/env bash
# Creates an access token and prints it. Asks for the owner password.
#
# Secrets never appear in arguments, environment variables or files: only builtins of Bash handle
# them, and curl reads them from a pipe. Works with Bash 3.2, which macOS ships.

# No tracing, and no automatic export of variables, even if the caller's shell passes them on.
set +xva
set -euo pipefail
# Bytes instead of characters, so that quoting works for every password.
export LC_ALL=C
# An exported variable with the same name would pass its new value on to curl.
unset password session answer status config quoted rest char

usage() {
	echo "Usage: scripts/create-token.sh <ASSISTANT|SHORTCUT|WIDGET> <label>" >&2
	echo "SAMMICH_URL sets the address, default http://127.0.0.1:8080" >&2
	exit 2
}

fail() {
	echo "$1" >&2
	exit 1
}

# Sets "quoted" to the text as a quoted string, valid in JSON and in curl's configuration.
quote() {
	local rest=$1 char i
	quoted=
	for ((i = 0; i < ${#rest}; i++)); do
		char=${rest:i:1}
		case $char in
			\\ | \") quoted+="\\$char" ;;
			[[:cntrl:]]) fail "Control characters are not allowed." ;;
			*) quoted+=$char ;;
		esac
	done
	quoted="\"$quoted\""
}

# request <path> [JSON body]. Sets "status", and "answer" to the headers and the body.
request() {
	config="url = "
	quote "$url/api/v1$1"
	config+="$quoted"$'\nrequest = "POST"\nheader = "X-Requested-With: sammich"\n'
	if [[ -n ${session:-} ]]; then
		config+="header = \"Cookie: __Host-sammich_session=$session\""$'\n'
	fi
	if [[ -n ${2:-} ]]; then
		quote "$2"
		config+="header = \"Content-Type: application/json\""$'\n'"data-binary = $quoted"$'\n'
	fi
	# -q ignores ~/.curlrc, which could write requests to a file.
	answer=$(printf '%s' "$config" \
		| curl -q --silent --show-error --include --max-time 30 --write-out '\n%{http_code}' --config -) \
		|| fail "Could not reach $url."
	status=${answer##*$'\n'}
}

log_out() {
	if [[ -n ${session:-} ]]; then
		(request /auth/logout && [[ $status == 204 ]]) \
			|| echo "Could not log out. The session \"Dashboard\" stays valid until it is revoked." >&2
	fi
}

[[ $# -eq 2 && -n $2 ]] || usage
kind=$1
label=$2
case $kind in
	ASSISTANT | SHORTCUT | WIDGET) ;;
	*) usage ;;
esac
url=${SAMMICH_URL:-http://127.0.0.1:8080}
url=${url%/}
case $url in
	https://* | http://127.0.0.1 | http://127.0.0.1[:/]* | http://localhost | http://localhost[:/]*) ;;
	http://*) echo "Warning: the password is sent to $url without encryption." >&2 ;;
	*) fail "SAMMICH_URL must start with https:// or http://." ;;
esac

printf 'Owner password: ' >&2
IFS= read -rs password || [[ -n $password ]] || fail "No password given."
echo >&2

quote "$password"
trap log_out EXIT
request /auth/login "{\"password\": $quoted}"
unset password quoted config
case $status in
	200) ;;
	401) fail "The password is wrong." ;;
	*) fail "Login failed with status $status." ;;
esac
[[ $answer =~ __Host-sammich_session=([A-Za-z0-9_-]+) ]] || fail "The answer to the login has no session."
session=${BASH_REMATCH[1]}

quote "$label"
request /tokens "{\"kind\": \"$kind\", \"label\": $quoted}"
case $status in
	201) ;;
	400) fail "The label is not valid. It has 1 to 100 characters." ;;
	*) fail "Creating the token failed with status $status." ;;
esac
[[ $answer =~ \"token\":\"(sammich_[A-Za-z0-9_-]+)\" ]] || fail "The answer has no token."
printf '%s\n' "${BASH_REMATCH[1]}"
