#!/usr/bin/env bash
# Copies new backups from the machine with Sammich to this computer. Needs only this file, Bash and ssh.
#
# Deletes nothing, neither there nor here. Ends with an error if something went wrong or if the newest
# backup is older than 36 hours. Works with Bash 3.2.

set -euo pipefail
umask 077

readonly max_age=36

fail() {
	echo "$1" >&2
	exit 1
}

[[ $# -eq 2 && $1 == ?*:?* && $1 != -* ]] || {
	echo "Usage: pull-backups.sh <user@host:folder> <local folder>" >&2
	exit 2
}
host=${1%%:*}
remote=${1#*:}
# A folder without / at the start is relative to the home folder there.
remote=${remote#\~/}
remote=${remote%/}
local_folder=${2%/}
mkdir -p "$local_folder"

# Never asks, because nobody is there to answer when it runs by itself.
remote_sh() {
	ssh -n -o BatchMode=yes -o ConnectTimeout=15 -o ServerAliveInterval=15 -- "$host" "$1"
}

# For the shell of the other machine.
quote() {
	printf "'%s'" "${1//\'/\'\\\'\'}"
}

# newest_age: hours since the newest local backup, taken from its name, or nothing
newest_age() {
	local file name='' year month day
	for file in "$local_folder"/sammich-*.dump; do
		if [[ $file =~ /sammich-([0-9]{8}T[0-9]{6})Z-[a-z-]+\.dump$ ]]; then name=${BASH_REMATCH[1]}; fi
	done
	[[ -n $name ]] || return 0
	year=$((10#${name:0:4})) month=$((10#${name:4:2})) day=$((10#${name:6:2}))
	if ((month <= 2)); then year=$((year - 1)) month=$((month + 12)); fi
	day=$((365 * year + year / 4 - year / 100 + year / 400 + (153 * (month - 3) + 2) / 5 + day - 719469))
	echo $((($(date +%s) - day * 86400 - 10#${name:9:2} * 3600 - 10#${name:11:2} * 60 - 10#${name:13:2}) / 3600))
}

errors=0
copied=0
partial=$local_folder/.partial
trap 'rm -f "$partial"' EXIT

# Lines with size and name. The .dump comes last for each backup, as on the other side.
list=$(remote_sh "cd $(quote "$remote") && for f in sammich-*.rows sammich-*.dump; do
	if [ -f \"\$f\" ]; then echo \"\$(wc -c < \"\$f\") \$f\"; fi; done") || {
	echo "The backups on $host cannot be read." >&2
	errors=1
	list=
}

while read -r size name; do
	# Checked strictly, because the name comes from another machine.
	[[ $name =~ ^sammich-[0-9]{8}T[0-9]{6}Z-[a-z-]+\.(dump|rows)$ ]] || continue
	[[ ! -e $local_folder/$name ]] || continue
	if remote_sh "cat $(quote "$remote/$name")" > "$partial" \
		&& [[ $(wc -c < "$partial") -eq $size ]] \
		&& { [[ $name == *.rows ]] || [[ $(head -c 5 "$partial") == PGDMP ]]; }; then
		mv "$partial" "$local_folder/$name"
		copied=$((copied + 1))
	else
		echo "$name was not copied completely. The next run tries again." >&2
		errors=1
	fi
done <<< "$list"

echo "$(date '+%Y-%m-%d %H:%M') copied $copied new file(s) to $local_folder"
age=$(newest_age)
[[ -n $age ]] || fail "WARNING: there is no backup in $local_folder."
((age < max_age)) || fail "WARNING: the newest backup is $age hours old. Run ./sammich.sh check on $host."
((errors == 0)) || exit 1
