#!/bin/bash

APP_NAME="hrms"
# The server keeps the jar's old file name (deploy_script.sh uploads to it).
JAR_PATH="bizweb-lms-0.0.1-SNAPSHOT.jar"
LOG_FILE="app.log"
PID_FILE="app.pid"

start() {
  if [ -f "$PID_FILE" ] && kill -0 $(cat "$PID_FILE") 2>/dev/null; then
    echo "$APP_NAME is already running (PID: $(cat $PID_FILE))"
    exit 1
  fi

  echo "Starting $APP_NAME..."
  nohup java -jar "$JAR_PATH" > "$LOG_FILE" 2>&1 &
  echo $! > "$PID_FILE"
  echo "$APP_NAME started with PID: $(cat $PID_FILE)"
}

stop() {
  if [ ! -f "$PID_FILE" ]; then
    echo "$APP_NAME is not running (no PID file)."
    exit 1
  fi

  PID=$(cat "$PID_FILE")
  if kill -0 $PID 2>/dev/null; then
    echo "Stopping $APP_NAME (PID: $PID)..."
    kill $PID

    # Wait up to 30 seconds for the process to stop
    for i in {1..30}; do
      if kill -0 $PID 2>/dev/null; then
        sleep 1
      else
        break
      fi
    done

    if kill -0 $PID 2>/dev/null; then
      echo "Process did not stop in time, force killing..."
      kill -9 $PID
    fi

    rm "$PID_FILE"
    echo "$APP_NAME stopped."
  else
    echo "Process not found. Cleaning up PID file."
    rm "$PID_FILE"
  fi
}


status() {
  if [ -f "$PID_FILE" ]; then
    PID=$(cat "$PID_FILE")
    if kill -0 $PID 2>/dev/null; then
      echo "$APP_NAME is running (PID: $PID)."
      exit 0
    else
      echo "$APP_NAME PID file exists but process not running."
      exit 1
    fi
  else
    echo "$APP_NAME is not running."
    exit 1
  fi
}

restart() {
  stop
  start
}

case "$1" in
  start) start ;;
  stop) stop ;;
  restart) restart ;;
  status) status ;;
  *)
    echo "Usage: $0 {start|stop|restart|status}"
    exit 1
    ;;
esac
