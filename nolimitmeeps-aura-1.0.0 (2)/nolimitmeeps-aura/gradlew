#!/bin/sh
# ---------------------------------------------------------------------------
# NoLimitMeeps Aura — Gradle wrapper launcher (POSIX)
#
# Minimal launcher: locates a JDK, then hands over to the official wrapper
# bootstrap in gradle/wrapper/gradle-wrapper.jar, which downloads and runs the
# Gradle distribution pinned in gradle/wrapper/gradle-wrapper.properties.
#
# Usage:  ./gradlew build
# ---------------------------------------------------------------------------
set -e

APP_HOME=$(cd "$(dirname "$0")" && pwd)

if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVACMD="$JAVA_HOME/bin/java"
else
    JAVACMD=java
fi

if ! command -v "$JAVACMD" >/dev/null 2>&1; then
    echo "ERROR: no Java runtime found. Install JDK 25 and set JAVA_HOME." >&2
    exit 1
fi

exec "$JAVACMD" \
    -Xmx64m \
    -Dorg.gradle.appname=gradlew \
    -classpath "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" \
    org.gradle.wrapper.GradleWrapperMain "$@"
