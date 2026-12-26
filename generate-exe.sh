#!/usr/bin/env bash
#
# Builds a self-contained Windows desktop application of Excel Compare with jpackage.
#
# Steps performed by the script:
#   1. ./mvnw -B -DskipTests clean package          (the browser launcher is part of the application)
#   2. verify the executable jar in target/
#   3. jpackage --type app-image --name CompareTool --input <staged jar> --main-jar ...
#   4. the app image below dist/CompareTool contains CompareTool.exe and a bundled Java runtime
#
# Double-clicking CompareTool.exe starts Spring Boot and opens http://localhost:9181 in the default
# browser: jpackage passes -Dcomparetool.open-browser=true to the bundled launcher, and the
# BrowserLauncher component listens for the ApplicationReadyEvent.
#
# Usage: ./generate-exe.sh [options]
#   -o, --output <dir>        destination directory (default: ./dist)
#       --name <name>         application and executable name (default: CompareTool)
#   -v, --app-version <ver>   jpackage version, digits and dots only (default: pom version without -SNAPSHOT)
#       --type <type>         app-image (default), exe or msi; installer types need the WiX Toolset
#       --icon <file.ico>     icon of the launcher (.ico on Windows)
#       --console             keep a console window that shows the server log
#       --skip-build          reuse the executable jar in target/
#       --run                 start the generated application after packaging
#   -h, --help                show this help
#
# Requirements:
#   - Windows with Git Bash (or MSYS2/Cygwin) - jpackage cannot cross-compile.
#   - JDK 25 in JAVA_HOME (or on PATH) including jpackage and jmods.
#   - WiX Toolset (candle.exe/light.exe on PATH) only for --type exe or --type msi.
#
set -eu

PROJECT_NAME="comparetool"
BOOT4_LAUNCHER="org.springframework.boot.loader.launch.JarLauncher"
BOOT3_LAUNCHER="org.springframework.boot.loader.JarLauncher"

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
OUTPUT_DIR="$SCRIPT_DIR/dist"
APP_NAME="CompareTool"
APP_VERSION=""
TYPE="app-image"
ICON=""
CONSOLE="false"
SKIP_BUILD="false"
RUN_APP="false"
VERSION=""

usage() {
	sed -n '3,/^set -eu/p' "$0" | sed '/^set -eu/d' | sed 's/^# \{0,1\}//'
}

log() {
	printf '[exe] %s\n' "$*"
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
		--name)
			[ $# -ge 2 ] || die "--name needs a value"
			APP_NAME=$2
			shift 2
			;;
		-v|--app-version)
			[ $# -ge 2 ] || die "--app-version needs a value"
			APP_VERSION=$2
			shift 2
			;;
		--type)
			[ $# -ge 2 ] || die "--type needs a value"
			TYPE=$2
			shift 2
			;;
		--icon)
			[ $# -ge 2 ] || die "--icon needs a file"
			ICON=$2
			shift 2
			;;
		--console)
			CONSOLE="true"
			shift
			;;
		--skip-build)
			SKIP_BUILD="true"
			shift
			;;
		--run)
			RUN_APP="true"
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

case "$TYPE" in
	app-image|exe|msi) ;;
	*) die "Unknown --type '$TYPE' (app-image, exe or msi)" ;;
esac

case "$OUTPUT_DIR" in
	[A-Za-z]:[\\/]*)
		if command -v cygpath >/dev/null 2>&1; then
			OUTPUT_DIR=$(cygpath -u "$OUTPUT_DIR")
		fi
		;;
	/*) ;;
	*) OUTPUT_DIR="$SCRIPT_DIR/$OUTPUT_DIR" ;;
esac

# --- platform ----------------------------------------------------------------
case "$(uname -s 2>/dev/null || printf 'unknown')" in
	MINGW*|MSYS*|CYGWIN*) ;;
	*)
		die "This script builds a Windows application and must run on Windows (Git Bash, MSYS2 or Cygwin)."
		;;
esac

# --- JDK / jpackage ----------------------------------------------------------
# JAVA_HOME is usually a Windows path ("D:\..."), which cannot be combined with "/bin/java" in
# Git Bash, so it is converted to the POSIX form first.
JAVA_HOME_POSIX="${JAVA_HOME:-}"
case "$JAVA_HOME_POSIX" in
	[A-Za-z]:[\\/]*)
		if command -v cygpath >/dev/null 2>&1; then
			JAVA_HOME_POSIX=$(cygpath -u "$JAVA_HOME_POSIX")
		fi
		;;
esac

if [ -n "$JAVA_HOME_POSIX" ] && [ -x "$JAVA_HOME_POSIX/bin/java" ]; then
	JAVA_CMD="$JAVA_HOME_POSIX/bin/java"
	JAR_CMD="$JAVA_HOME_POSIX/bin/jar"
else
	JAVA_CMD=$(command -v java || true)
	JAR_CMD=$(command -v jar || true)
fi
[ -n "${JAVA_CMD:-}" ] || die "java not found - set JAVA_HOME or add the JDK to PATH"
[ -n "${JAR_CMD:-}" ] || die "jar tool not found - set JAVA_HOME or add the JDK to PATH"

JPACKAGE=""
if [ -n "$JAVA_HOME_POSIX" ]; then
	for candidate in "$JAVA_HOME_POSIX/bin/jpackage.cmd" "$JAVA_HOME_POSIX/bin/jpackage"; do
		if [ -x "$candidate" ]; then
			JPACKAGE="$candidate"
			break
		fi
	done
fi
if [ -z "$JPACKAGE" ]; then
	JPACKAGE=$(command -v jpackage.cmd || command -v jpackage || true)
fi
[ -n "${JPACKAGE:-}" ] || die "jpackage not found - use a JDK that contains jpackage (JDK 14 or newer)"
JPACKAGE_VERSION=$("$JPACKAGE" --version 2>&1 | head -n 1)
[ -n "$JPACKAGE_VERSION" ] || die "jpackage is not usable: $JPACKAGE"

JAVA_VERSION_LINE=$("$JAVA_CMD" -version 2>&1 | head -n 1)

# --- version -----------------------------------------------------------------
POM_FILE="$SCRIPT_DIR/pom.xml"
[ -f "$POM_FILE" ] || die "pom.xml not found in $SCRIPT_DIR"
if [ -z "$VERSION" ]; then
	VERSION=$(awk '/<artifactId>comparetool<\/artifactId>/{found=1; next}
		found && /<version>/{gsub(/^[ \t]*<version>|<\/version>[ \t]*$/, ""); print; exit}' "$POM_FILE")
fi
[ -n "$VERSION" ] || die "Cannot determine the project version"
if [ -z "$APP_VERSION" ]; then
	APP_VERSION=${VERSION%%-*}
fi
case "$APP_VERSION" in
	''|*[!0-9.]*|.*) die "Invalid application version '$APP_VERSION' - jpackage accepts digits and dots only (pass --app-version)" ;;
esac

# --- Maven -------------------------------------------------------------------
cd "$SCRIPT_DIR"
if [ -x "./mvnw" ]; then
	MVN_CMD="./mvnw"
elif [ -f "./mvnw" ]; then
	MVN_CMD="sh ./mvnw"
elif command -v mvn >/dev/null 2>&1; then
	MVN_CMD="mvn"
else
	die "No Maven build tool found (mvnw/mvn)"
fi

windows_path() {
	if command -v cygpath >/dev/null 2>&1; then
		cygpath -w "$1"
	else
		printf '%s' "$1"
	fi
}

start_app() {
	local exe_path
	exe_path=$(windows_path "$1")
	log "Starting $APP_NAME ..."
	if command -v powershell.exe >/dev/null 2>&1 || command -v powershell >/dev/null 2>&1; then
		powershell.exe -NoProfile -Command "Start-Process -FilePath '$exe_path'" >/dev/null
	else
		cmd.exe //c start "" "$exe_path" >/dev/null
	fi
}

# --- build -------------------------------------------------------------------
if [ "$SKIP_BUILD" = "true" ]; then
	log "Reusing the executable jar in $SCRIPT_DIR/target (--skip-build) ..."
else
	log "Building the executable jar (mvn clean package -DskipTests) ..."
	# shellcheck disable=SC2086
	$MVN_CMD -B -DskipTests clean package
fi

# --- verify the jar ----------------------------------------------------------
JAR_FILE="$SCRIPT_DIR/target/$PROJECT_NAME-$VERSION.jar"
if [ ! -f "$JAR_FILE" ]; then
	JAR_FILE=$(ls -1t "$SCRIPT_DIR"/target/"$PROJECT_NAME"-*.jar 2>/dev/null | grep -v '\.original$' | head -n 1 || true)
fi
[ -n "$JAR_FILE" ] && [ -f "$JAR_FILE" ] || die "Executable jar not found in $SCRIPT_DIR/target"
log "Executable jar: $JAR_FILE"

JAR_ENTRIES=$("$JAR_CMD" tf "$JAR_FILE")
case "$JAR_ENTRIES" in
	*"BOOT-INF/"*) ;;
	*) die "$JAR_FILE is not a Spring Boot executable jar" ;;
esac
MAIN_CLASS="$BOOT4_LAUNCHER"
case "$JAR_ENTRIES" in
	*"org/springframework/boot/loader/launch/JarLauncher.class"*) MAIN_CLASS="$BOOT4_LAUNCHER" ;;
	*"org/springframework/boot/loader/JarLauncher.class"*) MAIN_CLASS="$BOOT3_LAUNCHER" ;;
	*) die "JarLauncher not found in $JAR_FILE - not a Spring Boot executable jar" ;;
esac

# --- jpackage ----------------------------------------------------------------
# Only the application jar is staged, so target/*.exe or log files never end up in the app image.
STAGE_DIR="$SCRIPT_DIR/target/jpackage-input"
rm -rf "$STAGE_DIR"
mkdir -p "$STAGE_DIR"
cp "$JAR_FILE" "$STAGE_DIR/"

mkdir -p "$OUTPUT_DIR"
rm -rf "$OUTPUT_DIR/$APP_NAME"
rm -f "$OUTPUT_DIR/$APP_NAME-$APP_VERSION.exe" "$OUTPUT_DIR/$APP_NAME-$APP_VERSION.msi"

JPACKAGE_ARGS=(--type "$TYPE" --name "$APP_NAME" --app-version "$APP_VERSION"
	--vendor "Mohd" --description "Compare two folders of Excel workbooks"
	--input "$STAGE_DIR" --main-jar "$(basename "$JAR_FILE")" --main-class "$MAIN_CLASS"
	--dest "$OUTPUT_DIR"
	--java-options "-Dcomparetool.open-browser=true"
	--java-options "-Dspring.main.headless=false"
	--java-options "-Djava.awt.headless=false"
	--java-options "-Dfile.encoding=UTF-8")

if [ -n "$ICON" ]; then
	[ -f "$ICON" ] || die "Icon file not found: $ICON"
	JPACKAGE_ARGS+=(--icon "$ICON")
fi
if [ "$CONSOLE" = "true" ]; then
	JPACKAGE_ARGS+=(--win-console)
fi

if [ "$TYPE" != "app-image" ] \
		&& ! command -v candle.exe >/dev/null 2>&1 && ! command -v candle >/dev/null 2>&1; then
	log "WARNING: WiX Toolset (candle.exe/light.exe) not found - '--type $TYPE' requires it."
fi

log "Java:       $JAVA_VERSION_LINE"
log "jpackage:   $JPACKAGE_VERSION"
log "Type:       $TYPE"
log "Main class: $MAIN_CLASS"
log "Running jpackage ..."
"$JPACKAGE" "${JPACKAGE_ARGS[@]}"

# --- result ------------------------------------------------------------------
if [ "$TYPE" = "app-image" ]; then
	APP_DIR="$OUTPUT_DIR/$APP_NAME"
	APP_EXE="$APP_DIR/$APP_NAME.exe"
	[ -f "$APP_EXE" ] || die "jpackage did not create the launcher: $APP_EXE"
	RUNTIME_RELEASE="$APP_DIR/runtime/release"
	if [ -f "$RUNTIME_RELEASE" ]; then
		RUNTIME_VERSION=$(grep '^JAVA_VERSION=' "$RUNTIME_RELEASE" | head -n 1 | cut -d= -f2- | tr -d '"')
	else
		RUNTIME_VERSION="not found"
	fi
	log "Application image: $APP_DIR"
	log "Executable:        $APP_EXE"
	log "Bundled runtime:   $RUNTIME_VERSION"
	log "Start:             double-click $APP_NAME.exe - the browser opens http://localhost:9181"
	if [ "$RUN_APP" = "true" ]; then
		start_app "$APP_EXE"
	fi
else
	INSTALLER=$(ls -1t "$OUTPUT_DIR/$APP_NAME-$APP_VERSION"*.exe "$OUTPUT_DIR/$APP_NAME-$APP_VERSION"*.msi 2>/dev/null | head -n 1 || true)
	[ -n "$INSTALLER" ] || die "jpackage did not create an installer in $OUTPUT_DIR"
	log "Installer: $INSTALLER"
	log "Install it and start $APP_NAME - the browser opens http://localhost:9181"
	if [ "$RUN_APP" = "true" ]; then
		log "Run the installer to start $APP_NAME"
	fi
fi

log "Done: $OUTPUT_DIR"
