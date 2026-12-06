#!/bin/sh
##############################################################################
# Gradle start up script for POSIX (Sabarimala Yatra Guide V2)
##############################################################################

APP_HOME=$( cd "${APP_HOME:-./}" && pwd -P ) || exit

# If gradle-wrapper.jar is omitted (clean source archive), fall back to system gradle if available
if [ ! -f "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" ]; then
    if command -v gradle >/dev/null 2>&1; then
        exec gradle "$@"
    else
        echo "ERROR: gradle/wrapper/gradle-wrapper.jar is not present and system 'gradle' was not found." >&2
        echo "Run 'gradle wrapper --gradle-version 8.7' or open this project in Android Studio / GitHub Actions." >&2
        exit 1
    fi
fi

if [ -n "$JAVA_HOME" ] ; then
    JAVACMD=$JAVA_HOME/bin/java
else
    JAVACMD=java
fi

CLASSPATH=$APP_HOME/gradle/wrapper/gradle-wrapper.jar
exec "$JAVACMD" -Xmx2048m -Dfile.encoding=UTF-8 -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
