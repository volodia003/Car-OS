#!/bin/bash
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
exec bash "$(dirname "$0")/start-k2001.sh"
