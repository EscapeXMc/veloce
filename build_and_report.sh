#!/bin/bash
set -e
cd "/mnt/Data Drive/(IsolateFiles)/veloce"
./gradlew :fabric-1.21.11:build --console=plain 2>&1 | tail -80
