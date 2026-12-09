#!/usr/bin/env bash
# Builds stromtesla.aar (this Go package, the same as the iOS app's) into ../app/libs with gomobile.
# Needs Go, the Android SDK and NDK (ANDROID_HOME, ANDROID_NDK_HOME); run by CI and Release.
set -euo pipefail
cd "$(dirname "$0")"
export PATH="$PATH:$(go env GOPATH)/bin"
go mod tidy
go get golang.org/x/mobile/bind@latest
go install golang.org/x/mobile/cmd/gomobile@latest golang.org/x/mobile/cmd/gobind@latest
gomobile init
mkdir -p ../app/libs
gomobile bind -target=android -androidapi 29 -o ../app/libs/stromtesla.aar .
ls -la ../app/libs
