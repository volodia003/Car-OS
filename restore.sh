#!/bin/bash
set -eu
exec bash "$(dirname "$0")/scripts/restore-headunit.sh" "$@"
