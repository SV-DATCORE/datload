APP_NAME="Datload"
NATIVE_MESSAGING_HOST_NAME="DatloadNativeMessagingHost"
CLI_NAME="DatloadCli"
# all that belongs to the app in Datload.app, a portable installation also has the data of the user there
APP_FILES="Contents"

# the Datload of another user of this computer can't be stopped, and it is not the one that is updated
findProcesses(){
  local pid
  for pid in $(pgrep -x "${1:?}"); do
    if kill -0 "$pid" 2>/dev/null; then
      echo "$pid"
    fi
  done
}

awaitTermination(){
  local processName="${1:?}"
  local count=0
  while true; do
    local pids=$(findProcesses "$processName")
    if [ -z "$pids" ]; then
      break
    fi
    if [ $count -eq 10 ]; then
      echo "timeout waiting for $processName to terminate"
      return 1
    fi
    echo "waiting for $processName to terminate"
    sleep 1
    count=$((count + 1))
  done
}

stopApp(){
  echo "stopping the app"

  for processName in "$NATIVE_MESSAGING_HOST_NAME" "$CLI_NAME" "$APP_NAME"; do
    local pids=$(findProcesses "$processName")
    if [ -z "$pids" ]; then
      echo "no process found with name $processName"
      continue
    fi

    kill -9 $pids
    awaitTermination "$processName"
    if [ $? -ne 0 ]; then
      echo "failed to stop $processName"
      return 1
    fi

    echo "process $processName stopped"
  done
}

# the old version waits there until the new one is copied: next to the app, a folder inside it would break its signature
oldVersionPath(){
  local installationFolder="${1:?}"
  echo "$(dirname "$installationFolder")/.$(basename "$installationFolder").old"
}

keepOldVersion(){
  local installationFolder="${1:?}"
  local oldVersion="$(oldVersionPath "$installationFolder")"
  echo "moving the current installation to \"$oldVersion\""
  rm -rf "$oldVersion" && mkdir "$oldVersion" || return 1
  if [ -e "$installationFolder/$APP_FILES" ]; then
    mv "$installationFolder/$APP_FILES" "$oldVersion/$APP_FILES"
  fi
}

restoreOldVersion(){
  local installationFolder="${1:?}"
  local oldVersion="$(oldVersionPath "$installationFolder")"
  echo "the old version is put back"
  if [ -e "$oldVersion/$APP_FILES" ]; then
    rm -rf "$installationFolder/$APP_FILES" && mv "$oldVersion/$APP_FILES" "$installationFolder/$APP_FILES"
  fi
  # it is only removed when it is empty
  rmdir "$oldVersion"
}

removeOldVersion(){
  local oldVersion="$(oldVersionPath "${1:?}")"
  echo "removing the old version"
  rm -rf "$oldVersion"
}

copyUpdateToInstallationFolder(){
  local updateFile="$1"
  local installationFolder="${2:?}"
  echo "copying update files to installation folder"
  echo "executing: cp -Rp \"$updateFile/$APP_FILES\" \"$installationFolder/$APP_FILES\""
  cp -Rp "$updateFile/$APP_FILES" "$installationFolder/$APP_FILES"
}

removeUpdateFiles(){
  local updateFile="$1"
  echo "removing update folder"
  echo "executing: rm -rf \"$updateFile\""
  rm -rf "$updateFile"
}

executeProgram(){
  local installationFolder=$1
  if [ "$AFTER_UPDATE" = "closed" ]; then return 0; fi
  echo "starting $APP_NAME..."
  echo "executing: open \"$installationFolder\""
  if [ "$AFTER_UPDATE" = "background" ]; then
    open "$installationFolder" --args --background
  else
    open "$installationFolder"
  fi
}

main(){
  local updateFile="$1"
  local installationFolder="$2"
  # window, background or closed
  AFTER_UPDATE="${3:-window}"

  # nothing is stopped or moved when there is nothing to install
  if [ ! -f "$updateFile/Contents/MacOS/$APP_NAME" ]; then
    echo "the update does not contain $APP_NAME"
    exit 3
  fi

  stopApp "$APP_NAME"
  if [ $? -ne 0 ]; then
    echo "returning back to program"
    executeProgram "$installationFolder"
    exit 1
  fi

  if ! keepOldVersion "$installationFolder" || ! copyUpdateToInstallationFolder "$updateFile" "$installationFolder"; then
    echo "the update can't be installed, it is still in \"$updateFile\""
    restoreOldVersion "$installationFolder"
    executeProgram "$installationFolder"
    exit 5
  fi
  removeOldVersion "$installationFolder"
  removeUpdateFiles "$updateFile"
  executeProgram "$installationFolder"
}

main "$@"
