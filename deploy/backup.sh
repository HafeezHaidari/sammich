#!/usr/bin/env bash
# Runs in the container "backup". Use ./sammich.sh from the host.
#
# A backup has two files: <name>.dump, made by pg_dump, and <name>.rows with the number of rows of every
# table at the same moment. The .dump gets its name last, so a file with that name is always complete.

set -euo pipefail
umask 077

readonly folder=/backups
readonly marker=$folder/.sammich-backups
readonly failure=/tmp/backup-failed
readonly last_error=/tmp/last-error
readonly received=/tmp/received
readonly keep_days=14 keep_weeks=8 keep_others=10

log() {
	echo "$(date '+%Y-%m-%d %H:%M:%S %Z') $1"
}

fail() {
	log "FAILED: $1" >&2
	echo "$1" > "$last_error"
	exit 1
}

sql() {
	PGOPTIONS='-c client_min_messages=warning' psql --no-psqlrc --quiet --tuples-only --no-align --set ON_ERROR_STOP=1 "$@"
}

# Prints the time of a backup in seconds, taken from its name. File times change when files are copied.
time_of() {
	local name=${1##*/sammich-}
	date -u -d "${name:0:4}-${name:4:2}-${name:6:2} ${name:9:2}:${name:11:2}:${name:13:2}" +%s
}

# Prints one line with name and rows per table. Reads psql's options for the connection from the arguments.
readonly count_query="SELECT format('SELECT %L, count(*) FROM %I.%I', tablename, schemaname, tablename)
	FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename"

count_rows() {
	sql --field-separator ' ' --dbname "$1" <<< "$count_query \\gexec"
}

# Fails if the file cannot be read to its end.
check_readable() {
	pg_restore --file /dev/null "$1"
}

check_folder() {
	if [[ ! -e $marker ]]; then
		echo "the backup folder is not the expected one. If it is on a drive, is that connected?"
	elif [[ ! -w $folder ]]; then
		echo "user $(id -u) must not write to the backup folder."
	fi
}

# take_backup <nightly|manual|before-update|before-restore>. Prints the name of the file.
take_backup() {
	local problem name partial
	problem=$(check_folder)
	[[ -z $problem ]] || fail "$problem"
	rm -f "$folder"/.sammich-*.partial

	while name=sammich-$(date -u +%Y%m%dT%H%M%SZ)-$1; [[ -e $folder/$name.dump ]]; do
		sleep 1
	done
	partial=$folder/.$name
	# Both files show the same moment, because pg_dump uses the snapshot of this transaction.
	DUMP=$partial.dump.partial sql --field-separator ' ' --dbname sammich > "$partial.rows.partial" <<- SQL \
		|| fail "the database could not be saved. Is it running, and is there free space in the folder?"
		BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
		SELECT pg_export_snapshot() AS snapshot \\gset
		\\setenv SNAPSHOT :snapshot
		\\! pg_dump --dbname sammich --format custom --snapshot "\$SNAPSHOT" --file "\$DUMP"
		\\if :SHELL_ERROR
			DO \$\$ BEGIN RAISE EXCEPTION 'pg_dump failed'; END \$\$;
		\\endif
		$count_query \\gexec
		COMMIT;
	SQL
	check_readable "$partial.dump.partial" || fail "the new file is not readable."
	sync "$partial.dump.partial" "$partial.rows.partial" || fail "the files could not be written."
	# "set -e" does not work in here, because the caller checks the result.
	mv "$partial.rows.partial" "$folder/$name.rows" || fail "the files could not be renamed."
	mv "$partial.dump.partial" "$folder/$name.dump" || fail "the files could not be renamed."
	echo "$name.dump"
}

# Keeps the newest nightly backup of the last 14 days and of the last 8 weeks that have one, and the newest 10 others.
rotate() {
	local files=("$folder"/sammich-*.dump) file time day week keep i
	local days=0 weeks=0 others=0 last_day='' last_week=''
	for ((i = ${#files[@]} - 1; i >= 0; i--)); do
		file=${files[i]}
		[[ $file =~ /sammich-[0-9]{8}T[0-9]{6}Z-[a-z-]+\.dump$ ]] || continue
		keep=
		if [[ $file == *-nightly.dump ]]; then
			time=$(time_of "$file")
			day=$(date -d "@$time" +%F)
			week=$(date -d "@$time" +%G-%V)
			if [[ $day != "$last_day" ]] && ((++days <= keep_days)); then keep=1; fi
			if [[ $week != "$last_week" ]] && ((++weeks <= keep_weeks)); then keep=1; fi
			last_day=$day
			last_week=$week
		elif ((++others <= keep_others)); then
			keep=1
		fi
		[[ -n $keep ]] || rm -f "$file" "${file%.dump}.rows"
	done
}

# One backup at a time. The result decides whether the container is healthy.
backup() {
	local name
	if name=$(exec 9> /tmp/lock && flock 9 && take_backup "$1"); then
		rm -f "$failure"
		rotate
		log "Saved $name" >&2
		echo "$name"
	else
		# Partial files would keep a full disk full.
		rm -f "$folder"/.sammich-*.partial
		cp "$last_error" "$failure"
		return 1
	fi
}

# Prints the last moment at which a nightly backup should have started.
last_due() {
	local day due
	for day in "$(date +%F)" "$(date -d 'yesterday 12:00' +%F)"; do
		# On the day the clocks go forward, the time may not exist. Then it counts from midnight.
		due=$(date -d "$day $BACKUP_TIME" +%s 2> /dev/null) \
			|| due=$(($(date -d "$day 00:00" +%s) + 10#${BACKUP_TIME%:*} * 3600 + 10#${BACKUP_TIME#*:} * 60))
		if ((due <= $(date +%s))); then
			echo "$due"
			return
		fi
	done
}

# Prints the time of the newest nightly backup, or 0. Ignores names from the future, left by a wrong clock.
last_nightly() {
	local file time newest=0 now
	now=$(date +%s)
	for file in "$folder"/sammich-*-nightly.dump; do
		[[ -e $file ]] || continue
		time=$(time_of "$file") || continue
		if ((time <= now && time > newest)); then newest=$time; fi
	done
	echo "$newest"
}

# After a start, the database needs a moment, and the app creates the tables only then.
database_ready() {
	[[ $(sql --dbname sammich --command "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL" 2> /dev/null) == t ]]
}

# Also makes up for a night in which the machine was off, and saves right after the first start.
schedule() {
	local retry_at=0 patience=$((SECONDS + 120)) problem
	trap 'exit 0' TERM INT
	if ! [[ $BACKUP_TIME =~ ^([01][0-9]|2[0-3]):[0-5][0-9]$ ]]; then
		echo "SAMMICH_BACKUP_TIME must be a time such as 03:30." > "$failure"
		log "FAILED: $(< "$failure")" >&2
		sleep infinity & wait
	fi
	log "Next backup: every day at $BACKUP_TIME, $TZ"
	while true; do
		problem=$(check_folder)
		if [[ -n $problem ]]; then
			echo "$problem" > "$failure"
			log "FAILED: $problem Trying again in a minute." >&2
			sleep 60 & wait $!
			# Docker starts the container again, which is the only way to see a drive that was connected later.
			exit 1
		fi
		if (($(date +%s) >= retry_at && $(last_nightly) < $(last_due))); then
			if database_ready || ((SECONDS >= patience)); then
				backup nightly > /dev/null || {
					retry_at=$(($(date +%s) + 600))
					log "Trying again in 10 minutes." >&2
				}
			fi
		fi
		sleep 10 & wait $!
	done
}

# load <dump> <rows or ""> <new database>. Fails unless the database is complete.
load() {
	local expected actual
	check_readable "$1" || fail "the file is damaged or incomplete."
	sql --dbname postgres --command "DROP DATABASE IF EXISTS $3 WITH (FORCE)"
	sql --dbname postgres --command "CREATE DATABASE $3 TEMPLATE template0"
	pg_restore --exit-on-error --no-owner --dbname "$3" "$1" || fail "the file could not be restored."
	actual=$(count_rows "$3")
	if [[ -n $2 && -s $2 ]]; then
		expected=$(< "$2")
		if [[ $actual != "$expected" ]]; then
			diff <(echo "$expected") <(echo "$actual") | sed -n 's/^</expected:/p; s/^>/restored:/p' >&2 || true
			fail "the restored tables differ from those at the time of the backup."
		fi
		echo "$actual"
		return
	fi
	# Without the second file, at least no table of the current database may be missing.
	echo "Note: the .rows file is missing, so the number of rows is compared with the current database." >&2
	expected=$(count_rows sammich)
	if [[ $(cut -d ' ' -f 1 <<< "$actual") != $(cut -d ' ' -f 1 <<< "$expected") ]]; then
		fail "tables are missing or do not belong there."
	fi
	diff <(echo "$expected") <(echo "$actual") | sed -n 's/^</now:/p; s/^>/backup:/p' >&2 || true
	echo "$actual"
}

# Restores the newest backup into a temporary database and removes that again.
verify() {
	local files=("$folder"/sammich-*.dump) file
	file=${files[${#files[@]} - 1]}
	[[ -e $file ]] || fail "there is no backup yet."
	trap 'sql --dbname postgres --command "DROP DATABASE IF EXISTS sammich_verify WITH (FORCE)"' EXIT
	echo "Checking ${file##*/}"
	load "$file" "${file%.dump}.rows" sammich_verify
}

# In one transaction, so that there is always a database with the right name.
swap() {
	sql --dbname postgres <<- 'SQL'
		DROP DATABASE IF EXISTS sammich_replaced WITH (FORCE);
		SELECT count(pg_terminate_backend(pid)) AS ended FROM pg_stat_activity WHERE datname = 'sammich' \gset
		BEGIN;
		ALTER DATABASE sammich RENAME TO sammich_replaced;
		ALTER DATABASE sammich_restore RENAME TO sammich;
		COMMIT;
		DROP DATABASE sammich_replaced WITH (FORCE);
	SQL
}

case ${1:-} in
	schedule) schedule ;;
	now) backup "$2" ;;
	verify) verify ;;
	receive) cat > "$received.$2" ;;
	load) load "$received.dump" "$received.rows" sammich_restore ;;
	swap) swap ;;
	clean)
		rm -f "$received".*
		sql --dbname postgres --command "DROP DATABASE IF EXISTS sammich_restore WITH (FORCE)"
		;;
	*) fail "unknown command" ;;
esac
