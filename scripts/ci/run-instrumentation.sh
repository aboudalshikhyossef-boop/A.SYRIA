#!/bin/sh
# Run the full connected instrumentation flow in one shell so status variables
# and shell options survive the Android emulator runner's script invocation.
set -eu

api_level="${1:-}"
case "$api_level" in
  33|36|37.0) ;;
  *)
    echo "::error::Unsupported Android API level: $api_level"
    exit 2
    ;;
esac

artifact_dir="artifacts/pin-api-$api_level"
additional_output_dir="app/build/outputs/connected_android_test_additional_output/debug/connected"
required_images="
pin-cobalt-ar.png
pin-cobalt-en.png
pin-amber-ar.png
pin-amber-en.png
"

rm -rf "$artifact_dir"
mkdir -p "$artifact_dir/pin-comparison"

echo "Running Android instrumentation tests on API $api_level."
set +e
sh scripts/ci/wait-for-android-package-manager.sh ./gradlew connectedDebugAndroidTest --no-configuration-cache --stacktrace --build-cache
test_status=$?
set -e

# AGP collects PlatformTestStorageRegistry output here after the test process
# finishes. Copy each named image out explicitly so the artifact layout is stable.
missing_images=0
if [ ! -d "$additional_output_dir" ]; then
  echo "::error::AGP additional test output directory is missing: $additional_output_dir"
  missing_images=1
else
  for image_name in $required_images; do
    source_file="$(find "$additional_output_dir" -type f -name "$image_name" -print -quit 2>/dev/null || true)"
    if [ -z "$source_file" ] || [ ! -s "$source_file" ]; then
      echo "::error::Required PIN comparison image is missing: $image_name"
      missing_images=1
    elif ! cp "$source_file" "$artifact_dir/pin-comparison/$image_name"; then
      echo "::error::Could not copy required PIN comparison image: $image_name"
      missing_images=1
    fi
  done
fi

# Capture temporary measurements once before their instrumentation is removed.
timing_output="$(adb logcat -d -s ASYRIA_PIN_TIMING:I 2>/dev/null || true)"
if [ -n "$timing_output" ]; then
  printf '%s\n' "$timing_output" | tee "$artifact_dir/pin-timing.log"
else
  echo "::notice::No ASYRIA_PIN_TIMING measurements were emitted by this emulator run."
fi

# Never replace a real Gradle test failure with an artifact-validation status.
if [ "$test_status" -ne 0 ]; then
  echo "::error::Instrumentation tests failed with exit code $test_status."
  exit "$test_status"
fi

if [ "$missing_images" -ne 0 ]; then
  echo "::error::Instrumentation tests passed but the four required comparison images were not all collected."
  exit 1
fi

echo "All four PIN comparison images were collected for Android API $api_level."
exit 0
