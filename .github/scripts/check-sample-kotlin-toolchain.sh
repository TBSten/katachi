#!/usr/bin/env bash
#
# Checks sample/kotlin-toolchain, the one sample that is not a Gradle build.
#
# The Kotlin Toolchain has no composite build, so the sample cannot read katachi from this
# repository's sources the way sample/jvm does with includeBuild. Instead this script publishes
# the working tree's katachi to Maven Local under a version no release uses (0.0.0-LOCAL), and
# the sample resolves that. Then it runs the sample through its own `./kotlin` wrapper:
#
#   ./kotlin test                      the architecture test, the app's test, the plugin's tests
#   katachiDocs with mode=check        docs/ matches the definition
#   katachiTemplates                   a built-in processor that only reads the definition
#   katachiProcessors                  processors registered in module.yaml, in one JVM
#
# Usage: .github/scripts/check-sample-kotlin-toolchain.sh [gradle arguments ...]

set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$repo_root"

./gradlew :katachi:publishToMavenLocal \
  -Pkatachi.skipSigning \
  -Pkatachi.publishVersion=0.0.0-LOCAL \
  -x :katachi:dokkaGeneratePublicationJavadoc \
  "$@"

cd sample/kotlin-toolchain
export KOTLIN_CLI_NO_WELCOME_BANNER=1

./kotlin test
KATACHI_ARGS="mode=check" ./kotlin do katachiDocs
./kotlin do katachiTemplates
KATACHI_PROCESSORS=layout,fileConstraint ./kotlin do katachiProcessors
