#!/usr/bin/env bash
# Builds the image of Sammich for another machine and loads it there over SSH. Needed as long as no image
# is published. Works with Bash 3.2.

set -euo pipefail

fail() {
	echo "$1" >&2
	exit 1
}

[[ $# -eq 1 && $1 != -* ]] || {
	echo "Usage: scripts/send-image.sh <user@host>" >&2
	exit 2
}
readonly target=$1

cd "$(dirname "${BASH_SOURCE[0]}")/.."

# "uname -m" can show another processor than the one Docker uses, for example on a 32-bit system.
arch=$(ssh -- "$target" docker version --format "'{{.Server.Arch}}'") \
	|| fail "Docker on $target cannot be used over SSH. Your user there must be in the group \"docker\"."
case $arch in
	amd64 | arm64) ;;
	*) fail "Sammich needs a 64-bit system, but Docker on $target reports \"$arch\"." ;;
esac

# The commit, and the time if there are changes that are not committed.
version=dev-$(git rev-parse --short=10 HEAD)
[[ -z $(git status --porcelain -- backend dashboard Dockerfile .dockerignore) ]] || version+=-$(date -u +%Y%m%d%H%M%S)
readonly image=ghcr.io/hafeezhaidari/sammich:$version
# Another name here, so that an image for a foreign processor never replaces one of this machine.
readonly temporary=sammich-send-$arch:$version

echo "Building $version for $arch ..."
trap 'docker image rm "$temporary" > /dev/null 2>&1 || true' EXIT
docker buildx build --quiet --load --platform "linux/$arch" --provenance=false --tag "$temporary" . > /dev/null
echo "Sending it to $target ..."
docker save "$temporary" | gzip -1 | ssh -- "$target" "gunzip | docker load --quiet \
	&& docker tag '$temporary' '$image' && docker image rm '$temporary'" > /dev/null

echo "Done. On $target, in the folder with sammich.sh:"
echo "- first installation: set SAMMICH_VERSION=$version in .env"
echo "- otherwise: ./sammich.sh update $version"
