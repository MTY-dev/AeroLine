#!/usr/bin/env bash
# Builds AeroLine and runs the automated tests (JUnit 5).
# Needs: JDK 25, JavaFX SDK jars, MySQL/MariaDB with an account that may recreate AeroLineDB,
#        the MySQL Connector/J jar and junit-platform-console-standalone.
# LIBS (optional) = folder with pdfbox, fontbox, commons-logging and zxing core jars.
# Usage: DB_SCRIPTS=../db/scripts JFX=/path/to/javafx/lib JDBC=/path/to/mysql-connector-j.jar \
#        JUNIT=/path/to/junit-platform-console-standalone.jar \
#        AEROLINE_DB_USER=... AEROLINE_DB_PASSWORD=... ./run-tests.sh
set -euo pipefail
cd "$(dirname "$0")"
: "${DB_SCRIPTS:?folder with Table Creation.sql and Dummy data Inserter.sql}"
: "${JFX:?JavaFX lib folder}" "${JDBC:?JDBC driver jar}" "${JUNIT:?junit console standalone jar}"
MYSQL="${MYSQL:-mysql}"

echo "== Recreating AeroLineDB from the project scripts"
$MYSQL < "$DB_SCRIPTS/Table Creation.sql"
$MYSQL AeroLineDB < "$DB_SCRIPTS/Dummy data Inserter.sql"

echo "== Compiling"
OUT=target/test-build
rm -rf "$OUT" && mkdir -p "$OUT"
LIB_JARS=$( [ -n "${LIBS:-}" ] && ls "$LIBS"/*.jar | tr '\n' ':' )
CP="$JFX/*:$JUNIT:$LIB_JARS"
javac -d "$OUT" -cp "$CP" -encoding UTF-8 $(find src/main/java src/test/java -name '*.java')
cp -r src/main/resources/* "$OUT"/ 2>/dev/null || true

echo "== Running tests (UiFlowIT needs a display; xvfb-run is used when there is none)"
RUN=()
if [ -z "${DISPLAY:-}" ] && command -v xvfb-run >/dev/null; then RUN=(xvfb-run -a -s "-screen 0 1400x900x24"); fi
JFX_JARS=$(ls "$JFX"/*.jar | tr '\n' ':')
"${RUN[@]}" java ${JAVA_OPTS:-} -jar "$JUNIT" execute -cp "$OUT:$JFX_JARS$LIB_JARS$JDBC" --scan-classpath "$OUT" \
     --include-classname '.*(Test|IT)$' --details=tree
