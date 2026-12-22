APP_NAME="Datload"
NATIVE_MESSAGING_HOST_NAME="DatloadNativeMessagingHost"
CLI_NAME="DatloadCli"
# all that belongs to the app in the installation folder, the rest can belong to the user
APP_FILES=("bin" "lib")
# the old version waits here until the new one is copied
OLD_VERSION=".datload-old"

# the Datload of another user of this computer can't be stopped, and it is not the one that is updated
findProcesses(){
  local pid
  for pid in $(pidof "${1:?}"); do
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
    # without quotes: there can be several processes
    kill -9 $pids
    awaitTermination "$processName"
    if [ $? -ne 0 ]; then
      echo "failed to stop $processName"
      return 1
    fi

    echo "process $processName stopped"
  done
}
keepOldVersion(){
  local installationFolder="${1:?}"
  local oldVersion="$installationFolder/$OLD_VERSION"
  local file
  echo "moving the current installation to \"$oldVersion\""
  rm -rf "$oldVersion" && mkdir "$oldVersion" || return 1
  for file in "${APP_FILES[@]}" ; do
      if [ -e "$installationFolder/$file" ]; then
        mv "$installationFolder/$file" "$oldVersion/$file" || return 1
      fi
  done
}
restoreOldVersion(){
  local installationFolder="${1:?}"
  local oldVersion="$installationFolder/$OLD_VERSION"
  local file
  echo "the old version is put back"
  for file in "${APP_FILES[@]}" ; do
      if [ -e "$oldVersion/$file" ]; then
        rm -rf "$installationFolder/$file" && mv "$oldVersion/$file" "$installationFolder/$file"
      fi
  done
  # it is only removed when it is empty
  rmdir "$oldVersion"
}
removeOldVersion(){
  local installationFolder="${1:?}"
  echo "removing the old version"
  rm -rf "$installationFolder/$OLD_VERSION"
}
copyUpdateToInstallationFolder(){
    local updateFile="$1"
    local installationFolder="${2:?"installationFolder not passed"}"
    echo "copying update files to installation folder"
    echo "executing: cp -a \"$updateFile/.\" $installationFolder"
    cp -a "$updateFile/." "$installationFolder"
}

removeUpdateFiles(){
    local updateFile="$1"
    echo "removing update folder"
    echo "executing: rm -rf \"$updateFile\""
    rm -rf "$updateFile"
}
executablePath(){
  local installationFolder="${1:?}"
  echo "$installationFolder/bin/$APP_NAME"
}
executeProgram(){
  local installationFolder=$1
  local path=$(executablePath "$installationFolder")
  if [ "$AFTER_UPDATE" = "closed" ]; then return 0; fi
  echo "starting $APP_NAME..."
  echo "executing: \"$path\""
  if [ "$AFTER_UPDATE" = "background" ]; then
    "$path" --background
  else
    "$path"
  fi
}
main(){
  local updateFile="$1"
  local installationFolder="$2"
  # window, background or closed
  AFTER_UPDATE="${3:-window}"

  # nothing is stopped or moved when there is nothing to install
  if [ ! -f "$(executablePath "$updateFile")" ]; then
      echo "the update does not contain $APP_NAME"
      exit 3
  fi
  stopApp "$installationFolder"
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
