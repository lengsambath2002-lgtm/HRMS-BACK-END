#!/bin/bash
cd "$(dirname "$0")"
nohup java -jar build/libs/bizweb-lms-0.0.1-SNAPSHOT.jar > app.log 2>&1 &
echo $! > app.pid
echo "App started in background. PID: $(cat app.pid)"

