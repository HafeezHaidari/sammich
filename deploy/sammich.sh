#!/usr/bin/env bash
# Daily use of Sammich: ./sammich.sh help
#
# Secrets never appear in arguments or output. Works with Bash 3.2, which macOS ships.

# No tracing, and no automatic export of variables, even if the caller's shell passes them on.
set +xva
set -euo pipefail

# Only .env counts, so that the result does not depend on the shell.
for variable in "${!SAMMICH_@}" "${!COMPOSE_@}"; do
	unset "$variable"
done

cd "$(dirname "${BASH_SOURCE[0]}")"

readonly env_file=.env
# Remembers which folder was prepared for backups.
readonly folder_file=.backup-folder
readonly min_docker=25.0 min_compose=2.24

usage() {
	cat <<- 'TEXT'
		Usage: ./sammich.sh <command>

		  setup [--funnel]     create .env with random passwords. --funnel adds the public address with Tailscale.
		  check [--address]    look for problems. --address also tests which client address the app sees.
		  start, stop          start or stop everything. Data and settings stay.
		  status, logs [name]  show the state or the log of app, db, backup or tailscale
		  update <version>     save the database, then switch to another version
		  backup               save the database now
		  verify-backup        test whether the newest backup can be restored
		  restore <file>       replace the database with a backup
		  token <kind> <label> create an access token. Kinds: ASSISTANT, SHORTCUT, WIDGET
	TEXT
}

fail() {
	echo "$1" >&2
	exit 1
}

confirm() {
	local answer=
	printf '%s Type "yes" to continue: ' "$1"
	read -r answer || echo
	[[ $answer == yes ]]
}

# Prints a value from .env, or the default. Not for passwords with special quoting.
setting() {
	local value=
	if [[ -r $env_file ]]; then
		value=$(sed -n "s/^[[:space:]]*$1=//p" "$env_file" | tail -n 1)
	fi
	value=${value%$'\r'}
	case $value in
		\'*) value=${value#\'}; value=${value%%\'*} ;;
		\"*) value=${value#\"}; value=${value%%\"*} ;;
		*) value=${value%%[[:space:]]#*}; value=${value%"${value##*[![:space:]]}"} ;;
	esac
	echo "${value:-${2:-}}"
}

compose() {
	docker compose --progress quiet "$@"
}

# Prints the ID of a service's container, also of a stopped one, or nothing.
container() {
	docker ps --all --quiet --filter "label=com.docker.compose.project=$(setting COMPOSE_PROJECT_NAME sammich-server)" \
		--filter "label=com.docker.compose.oneoff=False" --filter "label=com.docker.compose.service=$1" | head -n 1
}

# Prints "healthy", "starting", "unhealthy", "exited", "missing" or similar.
state() {
	local id
	id=$(container "$1")
	if [[ -z $id ]]; then
		echo missing
		return
	fi
	docker inspect --format \
		'{{if and .State.Running (not .State.Restarting) .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$id"
}

in_backup() {
	compose exec -T backup bash /backup.sh "$@"
}

has_funnel() {
	[[ $(setting COMPOSE_FILE) == *compose.funnel.yaml* ]]
}

need_env() {
	[[ -e $env_file ]] || fail "There is no $env_file yet. Run: ./sammich.sh setup"
}

need_running() {
	local service
	need_env
	for service in "$@"; do
		case $(state "$service") in
			healthy | unhealthy | starting) ;;
			*) fail "\"$service\" is not running. Run: ./sammich.sh start" ;;
		esac
	done
}

# Waits up to 3 minutes, but not for an app that keeps crashing.
wait_for_app() {
	local end=$((SECONDS + 180)) crashes now
	crashes=$(docker inspect --format '{{.RestartCount}}' "$(container app)")
	while [[ $(state app) != healthy ]]; do
		now=$(docker inspect --format '{{.RestartCount}}' "$(container app)")
		((SECONDS < end && now < crashes + 3)) || return 1
		sleep 2
	done
}

# --- Checks ---

problems=0

good() {
	echo "ok       $1"
}

note() {
	echo "note     $1"
}

# problem <what is wrong> <what to do>
problem() {
	problems=$((problems + 1))
	echo "PROBLEM  $1"
	echo "         -> $2"
}

# at_least <version> <minimum>, compares the first two numbers
at_least() {
	local version=${1#v} major minor
	major=${version%%.*}
	minor=${version#*.}
	minor=${minor%%[!0-9]*}
	[[ $major =~ ^[0-9]+$ && $minor =~ ^[0-9]+$ ]] || return 1
	((major > ${2%.*} || (major == ${2%.*} && 10#$minor >= ${2#*.})))
}

# Prints the time of the newest backup in seconds, taken from its name, or nothing.
newest_backup() {
	local file name='' year month day
	for file in "$1"/sammich-*.dump; do
		if [[ $file =~ /sammich-([0-9]{8}T[0-9]{6})Z-[a-z-]+\.dump$ ]]; then name=${BASH_REMATCH[1]}; fi
	done
	[[ -n $name ]] || return 0
	year=$((10#${name:0:4})) month=$((10#${name:4:2})) day=$((10#${name:6:2}))
	# Days since 1970. "date" cannot read a time in the same way on Linux and macOS.
	if ((month <= 2)); then year=$((year - 1)) month=$((month + 12)); fi
	day=$((365 * year + year / 4 - year / 100 + year / 400 + (153 * (month - 3) + 2) / 5 + day - 719469))
	echo $((day * 86400 + 10#${name:9:2} * 3600 + 10#${name:11:2} * 60 + 10#${name:13:2}))
}

to_number() {
	local a b c d
	IFS=. read -r a b c d <<< "$1"
	echo $(((a << 24) + (b << 16) + (c << 8) + d))
}

# overlap <address/bits> <address/bits>
overlap() {
	local bits=${1#*/} mask
	if ((${2#*/} < bits)); then bits=${2#*/}; fi
	mask=$(((0xFFFFFFFF << (32 - bits)) & 0xFFFFFFFF))
	((($(to_number "${1%/*}") & mask) == ($(to_number "${2%/*}") & mask)))
}

# Prints the networks of this machine: "<address/bits> <name>". Skips our own and very large ones such as a VPN
# for all of 10.0.0.0/8, because the smaller network wins there.
used_networks() {
	local own name subnet bridge interface target mask bits value
	own=$(setting COMPOSE_PROJECT_NAME sammich-server)_default
	bridge=br-$(docker network inspect --format '{{.Id}}' "$own" 2> /dev/null | cut -c 1-12 || true)
	docker network ls --format '{{.Name}}' | while read -r name; do
		[[ $name != "$own" ]] || continue
		docker network inspect --format '{{range .IPAM.Config}}{{.Subnet}} {{end}}' "$name" 2> /dev/null \
			| tr ' ' '\n' | while read -r subnet; do
				if [[ $subnet == *.*/* ]]; then echo "$subnet the Docker network \"$name\""; fi
			done
	done
	[[ -r /proc/net/route ]] || return 0
	while read -r interface target _ _ _ _ _ mask _; do
		[[ $target =~ ^[0-9A-F]{8}$ && $interface != "$bridge" ]] || continue
		value=$((16#$mask)) bits=0
		while ((value)); do bits=$((bits + (value & 1))) value=$((value >> 1)); done
		((bits >= 16)) || continue
		# The bytes are in reverse order.
		echo "$((16#${target:6:2})).$((16#${target:4:2})).$((16#${target:2:2})).$((16#${target:0:2}))/$bits the network at \"$interface\""
	done < /proc/net/route
}

check_docker() {
	local version arch boot
	command -v docker > /dev/null || {
		problem "Docker is not installed." "Install it, see https://docs.docker.com/engine/install/"
		return 1
	}
	version=$(docker version --format '{{.Server.Version}}' 2> /dev/null) || {
		problem "Docker does not answer." \
			"Start it. If it runs, your user may not use it: sudo usermod -aG docker \"\$USER\", then log in again."
		return 1
	}
	if at_least "$version" "$min_docker"; then
		good "Docker $version"
	else
		problem "Docker $version is too old." "Install $min_docker or newer, see https://docs.docker.com/engine/install/"
	fi
	version=$(docker compose version --short 2> /dev/null) || version=
	if [[ -n $version ]] && at_least "$version" "$min_compose"; then
		good "Docker Compose $version"
	else
		problem "Docker Compose ${version:-is missing or} is too old." \
			"Install $min_compose or newer, see https://docs.docker.com/compose/install/linux/"
	fi

	arch=$(docker version --format '{{.Server.Arch}}')
	case $arch in
		amd64 | arm64) good "64-bit processor ($arch)" ;;
		*) problem "Sammich does not run on \"$arch\"." "Use a 64-bit system. A Raspberry Pi needs the 64-bit image." ;;
	esac

	if [[ $(uname) != Linux ]]; then
		note "Start at boot was not checked. In Docker Desktop, turn on \"Start Docker Desktop when you sign in\"."
	elif ! command -v systemctl > /dev/null || [[ ! -d /run/systemd/system ]]; then
		note "Start at boot was not checked, because this system does not use systemd. Make sure that Docker starts at boot."
	else
		boot=$(systemctl is-enabled docker.service 2> /dev/null || systemctl --user is-enabled docker.service 2> /dev/null) \
			|| true
		if [[ $boot == enabled ]]; then
			good "Docker starts at boot"
		elif [[ -z $boot ]]; then
			note "Start at boot was not checked, because systemd does not answer. Make sure that Docker starts at boot."
		else
			problem "Docker does not start at boot." "Run: sudo systemctl enable docker"
		fi
	fi
}

check_resources() {
	local total app needed root free
	total=$(($(docker info --format '{{.MemTotal}}') / 1048576))
	app=$(setting SAMMICH_APP_MEMORY 512m)
	case $app in
		*[gG]) app=$((${app%?} * 1024)) ;;
		*[mM]) app=${app%?} ;;
		*)
			problem "SAMMICH_APP_MEMORY is not valid." "Use a value such as 512m."
			app=512
			;;
	esac
	((app >= 320)) || problem "SAMMICH_APP_MEMORY is too small." "Use at least 320m, better 512m."
	# The database has a limit of 256 MB. The rest is for the system.
	needed=$((app + 256 + 100))
	if ((total >= needed)); then
		good "memory: $total MB"
	else
		problem "Too little memory: $total MB, and Sammich needs about $needed MB." \
			"Use a machine with 1 GB or more. If SAMMICH_APP_MEMORY in .env is larger than 512m, lower it."
	fi
	if [[ $(docker info --format '{{.MemoryLimit}}' 2> /dev/null) != true ]]; then
		problem "Docker cannot limit memory on this system." \
			"On a Raspberry Pi, add \"cgroup_enable=memory cgroup_memory=1\" to the line in /boot/firmware/cmdline.txt and reboot."
	fi

	root=$(docker info --format '{{.DockerRootDir}}')
	free=$(df -Pk "$root" 2> /dev/null | awk 'NR == 2 { print int($4 / 1024) }') || free=
	if [[ -z $free ]]; then
		note "The free space for Docker was not checked. It should be at least 3 GB."
	elif ((free >= $1)); then
		good "free space for Docker: $free MB"
	else
		problem "Only $free MB are free for Docker in $root." "Free up space until there are $1 MB. This may help: docker image prune"
	fi
}

check_settings() {
	local name length network prefix_ok=1 user dir free
	if [[ ! -e $env_file ]]; then
		problem "There is no $env_file." "Run: ./sammich.sh setup"
		return 1
	fi
	if [[ -n $(find "$env_file" -perm -040 -o -perm -004) ]]; then
		problem "Others can read the passwords in $env_file." "Run: chmod 600 $env_file"
	fi
	for name in SAMMICH_VERSION SAMMICH_DB_PASSWORD SAMMICH_OWNER_PASSWORD SAMMICH_BACKUP_USER; do
		[[ -n $(setting $name) ]] || problem "$name is missing." "Set it in $env_file, see .env.example."
	done
	length=$(setting SAMMICH_OWNER_PASSWORD)
	length=${#length}
	if ((length > 0 && length < 12)); then
		problem "SAMMICH_OWNER_PASSWORD is too short." "Use at least 12 characters."
	fi

	network=$(setting SAMMICH_NETWORK 10.213.47)
	if ! [[ $network =~ ^[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}$ ]]; then
		problem "SAMMICH_NETWORK is not valid." "Use the first three parts of a private network, for example 10.213.47."
		prefix_ok=
	fi

	dir=$(setting SAMMICH_BACKUP_DIR ./backups)
	user=$(setting SAMMICH_BACKUP_USER)
	if [[ ! -d $dir ]]; then
		problem "The backup folder $dir does not exist." "Create it, or connect the drive it is on."
	elif [[ -e $dir/.sammich-backups || ! -e $folder_file || $(cat "$folder_file") != "$dir" ]]; then
		if [[ ${user%%:*} != "$(id -u)" ]]; then
			note "Whether user $user may write to $dir was not checked, because you are user $(id -u)."
		elif [[ -w $dir ]]; then
			good "backup folder: $dir"
		else
			problem "You may not write to the backup folder $dir." "Run: sudo chown $user \"$dir\""
		fi
		free=$(df -Pk "$dir" | awk 'NR == 2 { print int($4 / 1024) }')
		((free >= 100)) || problem "Only $free MB are free in the backup folder." "Free up space, or choose another folder."
	else
		problem "The backup folder $dir is not the one that was prepared." \
			"Connect the drive it is on. If you want to use this folder anyway: rm $folder_file"
	fi
	name=$(setting SAMMICH_TAILSCALE_KEY_FILE)
	if has_funnel && [[ -n $name && ! -f $name ]]; then
		problem "The file $name with the auth key does not exist." "Create it, or remove SAMMICH_TAILSCALE_KEY_FILE from $env_file."
	fi
	if [[ -n $(setting SAMMICH_PUBLIC_URL) ]] && ! has_funnel && [[ -z $(setting SAMMICH_TRUSTED_PROXIES) ]]; then
		problem "SAMMICH_TRUSTED_PROXIES is not set, so strangers can block your login." \
			"Set it to the address of the proxy. For one on this machine: ${network}.1"
	fi
	[[ -z $prefix_ok ]] || check_network "$network.0/24"
}

check_network() {
	local subnet name found=
	while read -r subnet name; do
		if overlap "$subnet" "$1"; then
			problem "The network $1 is already used by $name ($subnet)." \
				"Set SAMMICH_NETWORK in $env_file to another one, for example 10.87.${RANDOM:0:2}."
			found=1
			break
		fi
	done < <(used_networks)
	[[ -n $found ]] || good "network $1 is free"
}

check_port() {
	local port
	port=$(setting SAMMICH_HTTP_PORT 8080)
	if (exec 3<> "/dev/tcp/127.0.0.1/$port") 2> /dev/null; then
		problem "Port $port is already in use." "Stop the other program, or set SAMMICH_HTTP_PORT in $env_file to another port."
	else
		good "port $port is free"
	fi
}

check_running() {
	local service now age newest dir services="db app backup"
	for service in $services; do
		now=$(state "$service")
		case $now in
			healthy) good "$service is healthy" ;;
			starting) note "$service is starting. Check again in a minute." ;;
			*)
				problem "$service is not working: $now." "Run: ./sammich.sh start. The reason is in: ./sammich.sh logs $service"
				if [[ $service == backup && $now == unhealthy ]]; then
					echo "         Reason: $(docker exec "$(container backup)" cat /tmp/backup-failed 2> /dev/null || true)"
				fi
				;;
		esac
	done

	dir=$(setting SAMMICH_BACKUP_DIR ./backups)
	newest=$(newest_backup "$dir")
	age=$((($(date +%s) - ${newest:-0}) / 3600))
	if [[ -z $newest ]]; then
		problem "There is no backup yet." "Run: ./sammich.sh backup"
	elif ((age >= 36)); then
		problem "The newest backup is $age hours old." "Run: ./sammich.sh backup. The reason is in: ./sammich.sh logs backup"
	else
		good "newest backup: $age hours old"
	fi
}

# Prints the first value of a field in the status of Tailscale.
tailscale_field() {
	sed -n "s/^ *\"$1\": \"\{0,1\}\([^\",]*\)\"\{0,1\},\{0,1\}$/\1/p" <<< "$tailscale_status" | head -n 1
}

# Without the other devices of the network, so every field belongs to this one.
read_tailscale() {
	tailscale_status=$(compose exec -T tailscale tailscale status --json --peers=false 2> /dev/null) || tailscale_status=
}

check_tailscale() {
	local expiry limit name days url
	if [[ $(state tailscale) != running ]]; then
		problem "tailscale is not working: $(state tailscale)." "The reason is in: ./sammich.sh logs tailscale"
		return
	fi
	read_tailscale
	case $(tailscale_field BackendState) in
		Running) good "tailscale is connected" ;;
		NeedsLogin)
			problem "Tailscale is not logged in." "Open this link: $(tailscale_field AuthURL)"
			return
			;;
		NeedsMachineAuth)
			problem "Tailscale waits for your approval." "Approve the device at https://login.tailscale.com/admin/machines"
			return
			;;
		*)
			problem "Tailscale is not connected." "Wait a minute. Then look at: ./sammich.sh logs tailscale"
			return
			;;
	esac
	expiry=$(tailscale_field KeyExpiry)
	if [[ -z $expiry ]]; then
		good "the Tailscale login does not expire"
	else
		# Compared as text, which works for this format.
		days="the Tailscale login expires on ${expiry%%T*}"
		limit=$(($(date +%s) + 30 * 86400))
		limit=$(date -u -d "@$limit" +%Y-%m-%dT%H:%M:%S 2> /dev/null || date -u -r "$limit" +%Y-%m-%dT%H:%M:%S)
		if [[ $expiry < $limit ]]; then
			problem "$days." "Turn off the expiry: https://login.tailscale.com/admin/machines, menu \"...\" of the device, \"Disable key expiry\""
		else
			note "$days. Then the public address stops working. To prevent it: https://login.tailscale.com/admin/machines, menu \"...\" of the device, \"Disable key expiry\""
		fi
	fi
	name=$(tailscale_field DNSName)
	name=https://${name%.}
	url=$(setting SAMMICH_PUBLIC_URL)
	if [[ $url != "$name" ]]; then
		problem "SAMMICH_PUBLIC_URL is not the address of this device." \
			"Set SAMMICH_PUBLIC_URL=$name in $env_file, then run: ./sammich.sh start"
	fi
	if ! grep -q '"CertDomains": \[' <<< "$tailscale_status"; then
		problem "HTTPS is turned off in your Tailscale network." \
			"Open https://login.tailscale.com/admin/dns and choose \"Enable HTTPS\"."
	fi
}

check_public() {
	local url status
	url=$(setting SAMMICH_PUBLIC_URL)
	if [[ -z $url ]]; then
		note "No public address is set, so only this machine can reach Sammich."
		return
	fi
	command -v curl > /dev/null || {
		problem "curl is missing, so the public address was not checked." "Install it, for example: sudo apt install curl"
		return
	}
	status=$(curl -q --silent --max-time 20 --output /dev/null --write-out '%{http_code}' "$url/mcp") || true
	if [[ $status == 401 ]]; then
		good "$url/mcp answers and asks for a token"
	elif [[ $status == 000 ]]; then
		problem "$url cannot be reached." \
			"A new address can take 10 minutes. With Tailscale, check that Funnel is allowed: https://login.tailscale.com/admin/acls"
	else
		problem "$url/mcp answers with status $status instead of 401." "Check that the proxy passes requests on to the app."
	fi
}

# The app writes an address to its log only when it blocks it, so the test has to cause that.
check_address() {
	local url address i status forged=192.0.2.123
	url=$(setting SAMMICH_PUBLIC_URL)
	[[ -n $url && $(state app) == healthy ]] || fail "This needs a running app and SAMMICH_PUBLIC_URL."
	echo "This sends wrong tokens to $url until the app blocks this address."
	echo "New logins from your internet connection are then refused for 15 minutes. Existing tokens and sessions still work."
	confirm "Test it?" || fail "Nothing was sent."
	for ((i = 0; i < 11; i++)); do
		status=$(curl -q --silent --max-time 20 --output /dev/null --write-out '%{http_code}' \
			--header "X-Forwarded-For: $forged" --header "Authorization: Bearer invalid" "$url/mcp") || true
	done
	[[ $status == 429 ]] || {
		problem "The app did not block the address, the last status was $status." "Run ./sammich.sh check first."
		return
	}
	address=$(docker logs --since 20m "$(container app)" 2>&1 | sed -n 's/.*Blocked \([^ ]*\) after.*/\1/p' | tail -n 1)
	case $address in
		"$forged")
			problem "Clients can choose the address that the app sees." \
				"The proxy must replace X-Forwarded-For or append to it, see the guide."
			;;
		"$(setting SAMMICH_NETWORK 10.213.47)".* | 127.* | '')
			problem "The app sees the proxy (${address:-unknown}) instead of the client, so strangers can block your login." \
				"Set SAMMICH_TRUSTED_PROXIES to $address in $env_file, then run: ./sammich.sh start"
			;;
		*) good "the app sees the client address $address. It must be the public address of your internet connection." ;;
	esac
}

# check <before|after>
run_checks() {
	problems=0
	check_docker || return 0
	# Before the start, there must be room for the images.
	if [[ $1 == before ]]; then check_resources 3000; else check_resources 500; fi
	check_settings || return 0
	if [[ $1 == before ]]; then
		check_port
		return
	fi
	check_running
	if has_funnel; then check_tailscale; fi
	check_public
}

check() {
	local moment=before
	if command -v docker > /dev/null && [[ -n $(container db 2> /dev/null)$(container app 2> /dev/null) ]]; then
		moment=after
	fi
	run_checks "$moment"
	if [[ ${1:-} == --address ]]; then check_address; fi
	echo
	if ((problems)); then
		echo "$problems problem(s) found."
		exit 1
	fi
	if [[ $moment == before ]]; then echo "No problems. Next: ./sammich.sh start"; else echo "No problems."; fi
}

# --- Commands ---

setup() {
	local db owner
	[[ ! -e $env_file ]] || fail "$env_file already exists and was not changed."
	command -v openssl > /dev/null || fail "openssl is missing. Install it, for example: sudo apt install openssl"
	if docker volume inspect sammich-server_db-data > /dev/null 2>&1; then
		fail "There is already a database, but its $env_file is missing. Put the old one back, or remove the data as described in the guide."
	fi
	db=$(openssl rand -hex 32)
	owner=$(openssl rand -hex 32)
	# The passwords go through a pipe and never into arguments.
	(
		umask 077
		printf '%s\n' "$db" "$owner" "$(id -u):$(id -g)" "${1:-}" | awk '
			NR == FNR { value[NR] = $0; next }
			/^SAMMICH_DB_PASSWORD=/ { $0 = $0 value[1] }
			/^SAMMICH_OWNER_PASSWORD=/ { $0 = $0 value[2] }
			/^SAMMICH_BACKUP_USER=/ { $0 = $0 value[3] }
			/^COMPOSE_FILE=/ && value[4] == "--funnel" { $0 = "COMPOSE_FILE=compose.yaml:compose.funnel.yaml" }
			{ print }' - .env.example > "$env_file.new"
		mkdir -p backups
	)
	mv "$env_file.new" "$env_file"
	echo "Created $env_file with random passwords. Only you can read it."
	echo "Next: set SAMMICH_VERSION and SAMMICH_TIMEZONE in $env_file, then run: ./sammich.sh check"
}

# The backup container writes only to a folder with this mark. If a drive is not connected, its folder is
# empty, and backups would otherwise land on the wrong disk without anybody noticing.
prepare_backup_folder() {
	local dir
	dir=$(setting SAMMICH_BACKUP_DIR ./backups)
	[[ ! -e $dir/.sammich-backups ]] || { echo "$dir" > "$folder_file"; return; }
	[[ ! -e $folder_file || $(cat "$folder_file") != "$dir" ]] \
		|| fail "The backup folder $dir is not the one that was prepared. Is the drive connected? See ./sammich.sh check"
	touch "$dir/.sammich-backups" || fail "The backup folder $dir is not writable."
	echo "$dir" > "$folder_file"
}

start() {
	need_env
	if [[ -z $(container db)$(container app) ]]; then
		run_checks before
		((problems == 0)) || fail "Nothing was started. Solve the problems first."
	fi
	prepare_backup_folder
	echo "Starting. The first time takes a few minutes ..."
	compose up --detach --remove-orphans || fail "The start failed. The reason is above, or in: ./sammich.sh logs"
	wait_for_app || fail "The app does not become healthy. The reason is in: ./sammich.sh logs app"
	echo "Sammich is running at http://127.0.0.1:$(setting SAMMICH_HTTP_PORT 8080)"
	if has_funnel; then show_login; fi
	echo "Next: ./sammich.sh check"
}

# Tailscale needs a few seconds until it has a link.
show_login() {
	local i link
	for ((i = 0; i < 15; i++)); do
		read_tailscale
		link=$(tailscale_field AuthURL)
		if [[ -n $link ]]; then
			echo "Log in to Tailscale with this link: $link"
			return
		fi
		[[ $(tailscale_field BackendState) != Running ]] || return 0
		sleep 2
	done
	echo "Tailscale is not connected yet. See: ./sammich.sh logs tailscale"
}

status() {
	local service newest services="app db backup"
	need_env
	if has_funnel; then services+=" tailscale"; fi
	echo "version: $(setting SAMMICH_VERSION)"
	for service in $services; do
		echo "$service: $(state "$service")"
	done
	newest=$(newest_backup "$(setting SAMMICH_BACKUP_DIR ./backups)")
	if [[ -n $newest ]]; then
		echo "newest backup: $((($(date +%s) - newest) / 3600)) hours old"
	else
		echo "newest backup: none"
	fi
}

set_version() {
	(umask 077 && sed "s/^SAMMICH_VERSION=.*/SAMMICH_VERSION=$1/" "$env_file" > "$env_file.new")
	mv "$env_file.new" "$env_file"
}

update() {
	local version=$1 old image file
	need_running db backup
	[[ $version =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]*$ ]] || fail "\"$version\" is not a version."
	old=$(setting SAMMICH_VERSION)
	image=$(setting SAMMICH_IMAGE ghcr.io/hafeezhaidari/sammich):$version
	if ! docker image inspect "$image" > /dev/null 2>&1; then
		echo "Downloading version $version ..."
		docker pull --quiet "$image" > /dev/null || fail "Version $version cannot be downloaded. Nothing was changed."
	fi
	echo "Stopping the app and saving the database ..."
	compose stop app
	file=$(in_backup now before-update < /dev/null) || {
		compose up --detach app
		fail "The backup failed, so the update was cancelled. Version $old is running again."
	}
	file=$(setting SAMMICH_BACKUP_DIR ./backups)/$file
	set_version "$version"
	echo "Starting version $version ..."
	if compose up --detach && wait_for_app; then
		echo "Version $version is running. The backup from before is $file"
		return
	fi
	echo "The last lines of its log:" >&2
	docker logs --tail 15 "$(container app)" >&2 2>&1 || true
	compose stop app || true
	set_version "$old"
	cat >&2 <<- TEXT

		Version $version does not work and was stopped. $env_file names version $old again.
		The new version may have changed the database. Go back with this command, which restores both:

		  ./sammich.sh restore "$file"
	TEXT
	exit 1
}

backup() {
	need_running db backup
	in_backup now manual < /dev/null || fail "The backup failed. Older ones were not changed."
}

verify_backup() {
	need_running db backup
	in_backup verify < /dev/null || fail "This backup cannot be used. Older ones are in $(setting SAMMICH_BACKUP_DIR ./backups)"
	echo "The backup is complete. The real database was not touched."
}

restore() {
	local file=$1 rows saved
	need_running db backup
	[[ -f $file && -r $file ]] || fail "The file $file does not exist or cannot be read."
	rows=${file%.dump}.rows
	echo "This replaces all meals, products, targets and tokens with those from ${file##*/}."
	echo "The current state is saved first."
	confirm "Restore?" || fail "Nothing was changed."

	trap 'in_backup clean < /dev/null > /dev/null 2>&1 || true' EXIT
	in_backup clean < /dev/null
	in_backup receive dump < "$file"
	if [[ -r $rows && $rows != "$file" ]]; then in_backup receive rows < "$rows"; fi
	echo "Loading and checking the backup ..."
	in_backup load < /dev/null || fail "The backup cannot be used. Nothing was changed."

	compose stop app
	if ! saved=$(in_backup now before-restore < /dev/null); then
		compose up --detach app || true
		fail "The current state could not be saved. Nothing was changed."
	fi
	if ! in_backup swap < /dev/null; then
		compose up --detach app || true
		fail "The database could not be replaced. The state from before is in $saved"
	fi
	compose up --detach
	wait_for_app || fail "The database was restored, but the app is not healthy. The reason is in: ./sammich.sh logs app"
	echo "Restored. The state from before is in $(setting SAMMICH_BACKUP_DIR ./backups)/$saved"
}

case "${1:-}:$#" in
	setup:1) setup ;;
	setup:2) [[ $2 == --funnel ]] || { usage >&2; exit 2; }; setup "$2" ;;
	check:1) check ;;
	check:2) [[ $2 == --address ]] || { usage >&2; exit 2; }; check "$2" ;;
	start:1) start ;;
	stop:1)
		need_env
		compose down --remove-orphans
		echo "Stopped. Data and settings are kept."
		;;
	status:1) status ;;
	logs:1 | logs:2)
		need_env
		shift
		compose logs --follow --tail 100 "$@"
		;;
	update:2) update "$2" ;;
	backup:1) backup ;;
	verify-backup:1) verify_backup ;;
	restore:2) restore "$2" ;;
	token:3)
		need_running app
		SAMMICH_URL=http://127.0.0.1:$(setting SAMMICH_HTTP_PORT 8080) ./create-token.sh "$2" "$3"
		;;
	help:1 | --help:1 | -h:1) usage ;;
	*)
		usage >&2
		exit 2
		;;
esac
