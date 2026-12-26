#!/usr/bin/env bash
#
# Builds the Excel Compare release package.
#
# The application jar is produced as a *thin* jar with
#   java -Djarmode=tools -jar <jar> extract --destination ...
# (Spring Boot "tools" jarmode), so the dependencies are shipped next to the jar
# instead of inside it. The generated layout is:
#
#   <output>/                                  (default: ./release)
#   |-- comparetool/                           application folder
#   |   |-- comparetool.jar                    thin application jar
#   |   `-- libs/                              third party dependencies
#   |-- bin/
#   |   |-- start.sh       shutdown.sh         Linux / macOS
#   |   `-- start.bat      shutdown.bat        Windows
#   |-- config/
#   |   `-- application.yaml                   external Spring Boot configuration
#   `-- release_notes.txt
#
# Usage: ./release.sh [options]
#   -o, --output <dir>    target directory (default: ./release)
#   -v, --version <ver>   release version (default: version of pom.xml)
#       --skip-build      reuse the jar in target/ instead of running Maven
#   -h, --help            show this help
#
set -eu

APP_NAME="comparetool"
MAIN_CLASS="com.mohd.comparetool.ComparetoolApplication"

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
OUTPUT_DIR="$SCRIPT_DIR/release"
VERSION=""
SKIP_BUILD="false"

usage() {
	sed -n '3,/^set -eu/p' "$0" | sed '/^set -eu/d' | sed 's/^# \{0,1\}//'
}

log() {
	printf '[release] %s\n' "$*"
}

die() {
	printf 'ERROR: %s\n' "$*" >&2
	exit 1
}

while [ $# -gt 0 ]; do
	case "$1" in
		-o|--output)
			[ $# -ge 2 ] || die "--output needs a directory"
			OUTPUT_DIR=$2
			shift 2
			;;
		-v|--version)
			[ $# -ge 2 ] || die "--version needs a value"
			VERSION=$2
			shift 2
			;;
		--skip-build)
			SKIP_BUILD="true"
			shift
			;;
		-h|--help)
			usage
			exit 0
			;;
		*)
			die "Unknown option '$1' (use --help)"
			;;
	esac
done

case "$OUTPUT_DIR" in
	/*|[A-Za-z]:[\\/]*) ;;
	*) OUTPUT_DIR="$SCRIPT_DIR/$OUTPUT_DIR" ;;
esac

# --- JDK ---------------------------------------------------------------------
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
	JAVA_CMD="$JAVA_HOME/bin/java"
	JAR_CMD="$JAVA_HOME/bin/jar"
else
	JAVA_CMD=$(command -v java || true)
	JAR_CMD=$(command -v jar || true)
fi
[ -n "${JAVA_CMD:-}" ] || die "java not found - set JAVA_HOME or add java to PATH"
[ -n "${JAR_CMD:-}" ] || die "jar tool not found - set JAVA_HOME or add the JDK to PATH"

# --- version -----------------------------------------------------------------
POM_FILE="$SCRIPT_DIR/pom.xml"
[ -f "$POM_FILE" ] || die "pom.xml not found in $SCRIPT_DIR"
if [ -z "$VERSION" ]; then
	VERSION=$(awk '/<artifactId>comparetool<\/artifactId>/{found=1; next}
		found && /<version>/{gsub(/^[ \t]*<version>|<\/version>[ \t]*$/, ""); print; exit}' "$POM_FILE")
fi
[ -n "$VERSION" ] || die "Cannot determine the project version, pass --version"

# --- build -------------------------------------------------------------------
cd "$SCRIPT_DIR"
if [ "$SKIP_BUILD" != "true" ]; then
	if [ -x "./mvnw" ]; then
		MVN_CMD="./mvnw"
	elif [ -f "./mvnw" ]; then
		MVN_CMD="sh ./mvnw"
	elif command -v mvn >/dev/null 2>&1; then
		MVN_CMD="mvn"
	else
		die "No Maven build tool found (mvnw/mvn)"
	fi
	log "Building $APP_NAME $VERSION ..."
	# shellcheck disable=SC2086
	$MVN_CMD -B -DskipTests package
fi

SOURCE_JAR="$SCRIPT_DIR/target/$APP_NAME-$VERSION.jar"
if [ ! -f "$SOURCE_JAR" ]; then
	SOURCE_JAR=$(ls -1t "$SCRIPT_DIR"/target/"$APP_NAME"-*.jar 2>/dev/null | head -n 1 || true)
fi
[ -n "$SOURCE_JAR" ] && [ -f "$SOURCE_JAR" ] || die "Application jar not found in $SCRIPT_DIR/target"

# --- application folder (thin jar + libs) ------------------------------------
RELEASE_ROOT="$OUTPUT_DIR"
APP_DIR="$RELEASE_ROOT/$APP_NAME"
rm -rf "$APP_DIR"
mkdir -p "$APP_DIR"

log "Extracting thin jar and dependencies ..."
"$JAVA_CMD" -Djarmode=tools -jar "$SOURCE_JAR" extract --destination "$APP_DIR" >/dev/null

EXTRACTED_JAR=$(ls -1 "$APP_DIR"/*.jar 2>/dev/null | head -n 1 || true)
[ -n "$EXTRACTED_JAR" ] || die "Extraction did not produce an application jar"
[ -d "$APP_DIR/lib" ] || die "Extraction did not produce a lib folder"
mv "$APP_DIR/lib" "$APP_DIR/libs"
mv "$EXTRACTED_JAR" "$APP_DIR/$APP_NAME.jar"

log "Rewriting the class path of the thin jar (lib -> libs) ..."
WORK_DIR=$(mktemp -d)
trap 'rm -rf "$WORK_DIR"' EXIT

MANIFEST_FILE="$WORK_DIR/MANIFEST.MF"
CLASS_PATH=""
for lib in "$APP_DIR"/libs/*.jar; do
	[ -e "$lib" ] || continue
	ENTRY="libs/$(basename "$lib")"
	if [ -z "$CLASS_PATH" ]; then
		CLASS_PATH=$ENTRY
	else
		CLASS_PATH="$CLASS_PATH $ENTRY"
	fi
done
[ -n "$CLASS_PATH" ] || die "No dependencies were extracted"

# A manifest line must not exceed 72 bytes, so the Class-Path header is folded
# and continued on lines that start with a single space.
FOLDED_CLASS_PATH=$(printf 'Class-Path: %s' "$CLASS_PATH" | fold -w 70 |
	awk 'NR == 1 { text = $0; next } { text = text "\n " $0 } END { print text }')
{
	printf 'Manifest-Version: 1.0\r\n'
	printf 'Main-Class: %s\r\n' "$MAIN_CLASS"
	printf '%s' "$FOLDED_CLASS_PATH" | awk '{ printf "%s\r\n", $0 }'
	printf '\r\n'
} > "$MANIFEST_FILE"

if ! "$JAR_CMD" --update --file "$APP_DIR/$APP_NAME.jar" --manifest "$MANIFEST_FILE" \
		>"$WORK_DIR/manifest.log" 2>&1; then
	cat "$WORK_DIR/manifest.log" >&2
	die "Could not update the class path of $APP_NAME.jar"
fi

# --- bin/start.sh ------------------------------------------------------------
mkdir -p "$RELEASE_ROOT/bin"
cat > "$RELEASE_ROOT/bin/start.sh" <<'START_SH'
#!/usr/bin/env bash
#
# Starts the Excel Compare application in the background.
#
#   ./start.sh                        start with config/application.yaml
#   ./start.sh --server.port=9090     arguments are passed to the application
#   JAVA_OPTS="-Xmx512m" ./start.sh   JVM options
#
set -u

APP_NAME="comparetool"
BIN_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
APP_HOME=$(CDPATH= cd -- "$BIN_DIR/.." && pwd)
JAR_FILE="$APP_HOME/$APP_NAME/$APP_NAME.jar"
PID_FILE="$APP_HOME/logs/$APP_NAME.pid"
LOG_FILE="$APP_HOME/logs/$APP_NAME-console.log"

die() {
	printf 'ERROR: %s\n' "$*" >&2
	exit 1
}

[ -f "$JAR_FILE" ] || die "Application jar not found: $JAR_FILE"

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
	JAVA_CMD="$JAVA_HOME/bin/java"
else
	JAVA_CMD=$(command -v java || true)
	[ -n "$JAVA_CMD" ] || die "Java not found - set JAVA_HOME or add java to PATH"
fi

if [ -f "$PID_FILE" ]; then
	RUNNING_PID=$(cat "$PID_FILE" 2>/dev/null || true)
	if [ -n "$RUNNING_PID" ] && kill -0 "$RUNNING_PID" 2>/dev/null; then
		echo "$APP_NAME is already running (pid $RUNNING_PID)"
		exit 0
	fi
	rm -f "$PID_FILE"
fi

mkdir -p "$APP_HOME/logs"
cd "$APP_HOME" || die "Cannot change to $APP_HOME"

# Java receives a native path, which matters when this script runs in Git Bash.
START_JAR="$JAR_FILE"
if command -v cygpath >/dev/null 2>&1; then
	START_JAR=$(cygpath -w "$JAR_FILE")
fi

# JAVA_OPTS and APP_OPTS are unquoted on purpose so several options can be given.
# shellcheck disable=SC2086
nohup "$JAVA_CMD" ${JAVA_OPTS:-} -jar "$START_JAR" ${APP_OPTS:-} "$@" >> "$LOG_FILE" 2>&1 &
NEW_PID=$!
echo "$NEW_PID" > "$PID_FILE"

sleep 3
if kill -0 "$NEW_PID" 2>/dev/null; then
	echo "$APP_NAME started (pid $NEW_PID)"
	echo "Log file:    $LOG_FILE"
	echo "Application: http://localhost:8080/excel-compare (port from config/application.yaml)"
else
	rm -f "$PID_FILE"
	tail -n 20 "$LOG_FILE" 2>/dev/null || true
	die "$APP_NAME stopped during start-up, see $LOG_FILE"
fi
START_SH
chmod +x "$RELEASE_ROOT/bin/start.sh"

# --- bin/shutdown.sh ---------------------------------------------------------
cat > "$RELEASE_ROOT/bin/shutdown.sh" <<'SHUTDOWN_SH'
#!/usr/bin/env bash
#
# Stops the Excel Compare application that was started with start.sh.
#
set -u

APP_NAME="comparetool"
BIN_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
APP_HOME=$(CDPATH= cd -- "$BIN_DIR/.." && pwd)
PID_FILE="$APP_HOME/logs/$APP_NAME.pid"

if [ ! -f "$PID_FILE" ]; then
	echo "$APP_NAME is not running (no pid file)"
	exit 0
fi

PID=$(cat "$PID_FILE" 2>/dev/null || true)
case "$PID" in
	''|*[!0-9]*)
		rm -f "$PID_FILE"
		echo "$APP_NAME is not running (invalid pid file)"
		exit 0
		;;
esac

if ! kill -0 "$PID" 2>/dev/null; then
	rm -f "$PID_FILE"
	echo "$APP_NAME is not running (stale pid $PID)"
	exit 0
fi

echo "Stopping $APP_NAME (pid $PID) ..."
kill "$PID" 2>/dev/null || true
WAITED=0
while kill -0 "$PID" 2>/dev/null && [ "$WAITED" -lt 30 ]; do
	sleep 1
	WAITED=$((WAITED + 1))
done
if kill -0 "$PID" 2>/dev/null; then
	echo "Graceful shutdown timed out, forcing pid $PID"
	kill -9 "$PID" 2>/dev/null || true
fi
rm -f "$PID_FILE"
echo "$APP_NAME stopped"
SHUTDOWN_SH
chmod +x "$RELEASE_ROOT/bin/shutdown.sh"

# --- bin/start.bat -----------------------------------------------------------
cat > "$RELEASE_ROOT/bin/start.bat" <<'START_BAT'
@echo off
rem Starts the Excel Compare application in the background (Windows).
rem   start.bat                        start with config\application.yaml
rem   start.bat --server.port=9090     arguments are passed to the application
rem   set JAVA_OPTS=-Xmx512m && start.bat
setlocal EnableExtensions

set "APP_NAME=comparetool"
set "APP_HOME=%~dp0.."
for %%I in ("%APP_HOME%") do set "APP_HOME=%%~fI"
set "JAR_FILE=%APP_HOME%\%APP_NAME%\%APP_NAME%.jar"
set "LOG_DIR=%APP_HOME%\logs"
set "LOG_FILE=%LOG_DIR%\%APP_NAME%-console.log"
set "PS_QUERY=Get-CimInstance Win32_Process | Where-Object { ($_.Name -eq 'java.exe' -or $_.Name -eq 'javaw.exe') -and $_.CommandLine -like '*%APP_NAME%.jar*' } | Select-Object -First 1 -ExpandProperty ProcessId"

if not exist "%JAR_FILE%" (
	echo ERROR: Application jar not found: %JAR_FILE%
	exit /b 1
)
if not exist "%LOG_DIR%" mkdir "%LOG_DIR%"

if defined JAVA_HOME (
	if exist "%JAVA_HOME%\bin\javaw.exe" (
		set "JAVA_EXE=%JAVA_HOME%\bin\javaw.exe"
	) else (
		set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
	)
) else (
	set "JAVA_EXE=javaw"
)

set "RUNNING_PID="
for /f "usebackq delims=" %%P in (`powershell -NoProfile -ExecutionPolicy Bypass -Command "%PS_QUERY%"`) do set "RUNNING_PID=%%P"
if defined RUNNING_PID (
	echo %APP_NAME% is already running ^(pid %RUNNING_PID%^)
	exit /b 0
)

echo Starting %APP_NAME% ...
pushd "%APP_HOME%"
start "%APP_NAME%" "%JAVA_EXE%" %JAVA_OPTS% -jar "%JAR_FILE%" %APP_OPTS% %* >> "%LOG_FILE%" 2>&1
popd

timeout /t 5 /nobreak >nul

set "NEW_PID="
for /f "usebackq delims=" %%P in (`powershell -NoProfile -ExecutionPolicy Bypass -Command "%PS_QUERY%"`) do set "NEW_PID=%%P"
if defined NEW_PID (
	echo %APP_NAME% started ^(pid %NEW_PID%^)
	echo Log file:    %LOG_FILE%
	echo Application: http://localhost:8080/excel-compare ^(port from config\application.yaml^)
	exit /b 0
)

echo ERROR: %APP_NAME% did not start, see %LOG_FILE%
exit /b 1
START_BAT

# --- bin/shutdown.bat --------------------------------------------------------
cat > "$RELEASE_ROOT/bin/shutdown.bat" <<'SHUTDOWN_BAT'
@echo off
rem Stops the Excel Compare application that was started with start.bat.
setlocal EnableExtensions

set "APP_NAME=comparetool"
set "PS_QUERY=Get-CimInstance Win32_Process | Where-Object { ($_.Name -eq 'java.exe' -or $_.Name -eq 'javaw.exe') -and $_.CommandLine -like '*%APP_NAME%.jar*' } | Select-Object -ExpandProperty ProcessId"

set "FOUND="
for /f "usebackq delims=" %%P in (`powershell -NoProfile -ExecutionPolicy Bypass -Command "%PS_QUERY%"`) do (
	set "FOUND=1"
	echo Stopping %APP_NAME% ^(pid %%P^) ...
	taskkill /PID %%P /T /F >nul 2>&1
)

if not defined FOUND (
	echo %APP_NAME% is not running
	exit /b 0
)

echo %APP_NAME% stopped
exit /b 0
SHUTDOWN_BAT

# --- config/application.yaml -------------------------------------------------
mkdir -p "$RELEASE_ROOT/config"
cat > "$RELEASE_ROOT/config/application.yaml" <<'APP_YAML'
spring:
  application:
    name: comparetool
  datasource:
    url: jdbc:h2:file:./data/appdb
    driver-class-name: org.h2.Driver
    username: sa
    password: ""
  sql:
    init:
      mode: always
  h2:
    console:
      enabled: true
      path: /h2-console
management:
  # The shutdown endpoint runs on its own server that is bound to loopback, so it cannot be reached from the network.
  server:
    port: 8081
    address: 127.0.0.1
  endpoints:
    web:
      exposure:
        include: health,shutdown
  endpoint:
    shutdown:
      access: unrestricted
server:
  port: 8080
  shutdown: graceful
logging:
  file:
    name: logs/comparetool.log
  logback:
    rollingpolicy:
      max-file-size: 10MB
      max-history: 14
APP_YAML

# --- release_notes.txt -------------------------------------------------------
BUILD_DATE=$(date '+%Y-%m-%d %H:%M:%S %Z')
JAVA_VERSION_LINE=$("$JAVA_CMD" -version 2>&1 | head -n 1)
cat > "$RELEASE_ROOT/release_notes.txt" <<RELEASE_NOTES
Excel Compare - Release notes
=============================

Version:  $VERSION
Built:    $BUILD_DATE
Java:     $JAVA_VERSION_LINE
Package:  thin jar, the dependencies are shipped in $APP_NAME/libs

Layout
------
$APP_NAME/$APP_NAME.jar        thin application jar
$APP_NAME/libs/                third party dependencies
bin/start.sh, shutdown.sh      start / stop on Linux and macOS
bin/start.bat, shutdown.bat    start / stop on Windows
config/application.yaml        external Spring Boot configuration
release_notes.txt              this file

Start and stop
--------------
Linux / macOS:
  ./bin/start.sh
  ./bin/shutdown.sh

Windows:
  bin\\start.bat
  bin\\shutdown.bat

The start scripts change into this folder, so config/application.yaml, logs/
and data/ are resolved relative to it.
Application URL: http://localhost:8080/excel-compare

Options
-------
  JAVA_OPTS   JVM options, for example JAVA_OPTS="-Xmx512m"
  APP_OPTS    application arguments, for example APP_OPTS="--server.port=9090"
  start.sh / start.bat also forward their own arguments to the application

Data and logs
-------------
data/appdb.mv.db               H2 database with the saved configurations
logs/$APP_NAME.log         application log (rolling, configured in config)
logs/$APP_NAME-console.log console output captured by the start scripts

The data and logs folders are created on the first start.
RELEASE_NOTES

# --- done --------------------------------------------------------------------
chmod +x "$RELEASE_ROOT/bin/start.sh" "$RELEASE_ROOT/bin/shutdown.sh" 2>/dev/null || true

log "Release $APP_NAME $VERSION created"
printf '\nLayout of %s\n' "$RELEASE_ROOT"
find "$RELEASE_ROOT" -mindepth 1 -maxdepth 2 | sort | sed "s|$RELEASE_ROOT|.|"
printf '\nStart: ./bin/start.sh (Linux/macOS) or bin\\start.bat (Windows)\n'




log "Release package ready: $OUTPUT_DIR"
