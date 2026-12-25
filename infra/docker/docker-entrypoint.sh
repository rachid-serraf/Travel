#!/bin/bash
set -euo pipefail

# Start Jenkins the same way the official image does
exec /usr/bin/tini -- /usr/local/bin/jenkins.sh "$@"
