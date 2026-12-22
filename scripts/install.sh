#!/usr/bin/env bash

# Downloads the latest tarball from https://github.com/SV-DATCORE/datload/releases and unpacks it into ~/.local/.
# Creates a .desktop entry for the app in ~/.local/share/applications based on FreeDesktop specifications.

set -euo pipefail

DEPENDENCIES=(curl tar)
# not in /tmp: the file of another user of this computer would stop the script
LOG_DIR="${XDG_CACHE_HOME:-$HOME/.cache}"
LOG_FILE="$LOG_DIR/datload-installer.log"
mkdir -p "$LOG_DIR"

# --- Custom Logger
logger() {
  timestamp=$(date +"%Y/%m/%d %H:%M:%S")

  if [[ "$1" == "error" ]]; then
    # Red color for errors
    echo -e "${timestamp} -- Datload-Installer [Error]: \033[0;31m$@\033[0m" | tee -a "${LOG_FILE}"
  else
    # Default color for non-error messages
    echo -e "${timestamp} -- Datload-Installer [Info]: $@" | tee -a "${LOG_FILE}"
  fi
}

remove_if_exists() {
    local target="$1"

    if [ -z "$target" ]; then
        logger "No target specified in remove_if_exists function"
        return 1
    fi

    if [ -e "$target" ]; then
        logger "File \"$target\" Removed"
        rm -rf "$target"
    else
        logger "File \"$target\" does not exist"
    fi
}

# --- Detect OS and The Package Manager to use
detect_package_manager() {
    if [ -f /etc/os-release ]; then
        source /etc/os-release
        local OS=${NAME}
    elif type lsb_release >/dev/null 2>&1; then
        local OS=$(lsb_release -si)
    elif [ -f /etc/lsb-release ]; then
        source /etc/lsb-release
        local OS="${DISTRIB_ID}"
    elif [ -f /etc/debian_version ]; then
        local OS=Debian
    else
        logger error "Your Linux Distro is not Supported."
        logger error "Please install ${DEPENDENCIES[@]} Manually."
        exit 1
    fi

    if grep -qE 'Debian|Ubuntu' <<< "$OS"; then
        systemPackage="apt"
    elif grep -qE 'Fedora|CentOS|Red Hat|AlmaLinux' <<< "$OS"; then
        systemPackage="dnf"
    else
        # it only matters when a dependency is missing
        systemPackage=""
    fi
}

detect_package_manager

# --- Install dependencies
install_dependencies() {

    if [ -z "$systemPackage" ]; then
        logger error "Please install $1 with the package manager of your system, then run this script again."
        exit 1
    fi

    local answer
    read -p "Do you want to install $1? [Y/n]: " -r answer
    answer=${answer:-Y}  # Set default to 'Y' if no input is given

    case $answer in
        [Yy]* )
            sudo ${systemPackage} update -y
            logger "installing $1 package ..."
            sudo ${systemPackage} install -y $1
            ;;
        [Nn]* )
            logger "Skipping the installation of $1."
            ;;
        * )
            logger error "Please answer yes or no."
            install_dependencies "$1"  # re-prompt for the same package
            ;;
    esac
}

# Check dependencies and install if missing
check_dependencies() {
    for pkg in "${DEPENDENCIES[@]}"; do
        if ! command -v "$pkg" >/dev/null 2>&1; then
            logger "$pkg is not installed. Installing..."
            install_dependencies "$pkg"
        else
            logger "$pkg is already installed."
        fi
    done
}

get_arch() {
  case "$(uname -m)" in
    x86_64 | amd64)
      echo "x64"
      ;;
    aarch64 | arm64)
      echo "arm64"
      ;;
    *)
      logger error "Unsupported architecture: $(uname -m)"
      return 1
      ;;
  esac
}

APP_NAME="Datload"
DESKTOP_ENTRY_ID="com.svdatcore.datload"
DEEPLINK_SCHEME="datload"
PLATFORM="linux"
ARCH="$(get_arch)" || exit 1
EXT="tar.gz"

RELEASE_URL="https://api.github.com/repos/SV-DATCORE/datload/releases/latest"
GITHUB_RELEASE_DOWNLOAD="https://github.com/SV-DATCORE/datload/releases/download"

APP_PATH="$HOME/.local/$APP_NAME"
BINARY_PATH="$APP_PATH/bin/$APP_NAME"
ICON_PATH="$APP_PATH/lib/$APP_NAME.png"

# --- Find the latest version, and its file for this computer
find_latest_version() {
    local release
    release=$(curl -fSs "${RELEASE_URL}")
    LATEST_VERSION=$(grep '"tag_name":' <<< "$release" | sed -E 's/.*"tag_name": ?"([^"]+)".*/\1/')

    ASSET_NAME="${APP_NAME}_${LATEST_VERSION:1}_${PLATFORM}_${ARCH}.${EXT}"
    DOWNLOAD_URL="$GITHUB_RELEASE_DOWNLOAD/${LATEST_VERSION}/$ASSET_NAME"
    # GitHub gives the name of each file, then its digest. It stays empty when there is none, and the file is refused
    ASSET_SHA256=$(grep -oE '"(name|digest)": ?"[^"]*"' <<< "$release" \
        | grep -F -A1 "\"$ASSET_NAME\"" \
        | sed -nE 's/^"digest": ?"sha256:([0-9a-f]{64})"$/\1/p') || true
}

# --- Delete the old version Application if exists
delete_old_version() {
    # Find the PID(s) of the application
    PIDS=$(pidof "$APP_NAME") || true

    if [ -n "$PIDS" ]; then
        echo "Found $APP_NAME with PID(s): $PIDS. Attempting to kill..."

        # Attempt to terminate the process gracefully
        kill $PIDS 2>/dev/null || echo "Graceful kill failed..."

        # Wait for a short period to allow graceful shutdown
        sleep 2

        # Check if the process is still running
        PIDS=$(pidof "$APP_NAME") || true
        if [ -n "$PIDS" ]; then
            echo "Process still running. Force killing..."
            kill -9 $PIDS 2>/dev/null || echo "Force kill failed..."
        else
            echo "$APP_NAME terminated successfully."
        fi
    else
        echo "$APP_NAME is not running."
    fi

    # Remove old version directories
    # First Remove link to "$HOME/.local/$APP_NAME"
    remove_if_exists "$HOME/.local/bin/$APP_NAME"
    # then Remove the main binary files, a portable installation also has the data of the user in this directory
    remove_if_exists "$APP_PATH/bin"
    remove_if_exists "$APP_PATH/lib"

    # Log the removal action
    logger "Removed old version of $APP_NAME"
}

# --- Generate a .desktop file for the app
generate_desktop_file() {
    cat <<EOF > "$HOME/.local/share/applications/$DESKTOP_ENTRY_ID.desktop"
[Desktop Entry]
Name=Datload
Comment=Manage and organize your download files better than before
GenericName=Downloader
Categories=Utility;Network;
Exec="$BINARY_PATH" %u
Icon=$ICON_PATH
Terminal=false
Type=Application
StartupWMClass=com-svdatcore-datload-desktop-AppKt
MimeType=x-scheme-handler/$DEEPLINK_SCHEME;
EOF
}

# --- Download the latest version of the app
download_zip() {
    # only this user can write in it, and nothing stays there at the end
    DOWNLOAD_DIR=$(mktemp -d)
    trap 'rm -rf "$DOWNLOAD_DIR"' EXIT

    logger "downloading Datload ..."
    # Perform the download with curl
    if curl --progress-bar -fSL -o "$DOWNLOAD_DIR/$ASSET_NAME" "${DOWNLOAD_URL}"; then
        logger "download finished successfully"
    else
        logger error "Download failed! Something Went Wrong"
        logger error "Check Your Internet Connectivity"
        return 1
    fi

    local sha256
    sha256=$(sha256sum < "$DOWNLOAD_DIR/$ASSET_NAME")
    if [ -z "$ASSET_SHA256" ] || [ "${sha256%% *}" != "$ASSET_SHA256" ]; then
        logger error "The downloaded file is not the published one, it is not installed"
        return 1
    fi
}


# --- Install the app
install_app() {

    logger "Installing Datload ..."
    # --- Setup ~/.local directories
    mkdir -p "$HOME/.local/bin" "$HOME/.local/share/applications"
    tar -xzf "$DOWNLOAD_DIR/$ASSET_NAME" -C "$HOME/.local"

    # Link the binary to ~/.local/bin
    ln -sf "$BINARY_PATH" "$HOME/.local/bin/$APP_NAME"

    # Create a .desktop file in ~/.local/share/applications
    generate_desktop_file

    logger "Datload installed successfully"
    logger "it can be found in Applications menu or run '$APP_NAME' in terminal"
    logger "Make sure $HOME/.local/bin exists in PATH"
    logger "installation logs saved in: ${LOG_FILE}"
    
}

# --- Check if the app is installed
check_if_installed() {
    local installed_version
    # the app itself doesn't know this option, and this program answers "DatloadCli version 1.0.0"
    installed_version=$("$APP_PATH/bin/${APP_NAME}Cli" --version 2>/dev/null) || true
    echo "${installed_version##* }"
}

# --- Update the app
update_app() {
    logger "checking update"
    if [ "$1" != "${LATEST_VERSION:1}" ]; then
        logger "new version is available: v${LATEST_VERSION:1}. Updating..."
        download_zip
        delete_old_version
        install_app
    else
        logger "You have the latest version installed."
        exit 0
    fi
}

main() {
    echo "" > "$LOG_FILE"
    local installed_version
    check_dependencies
    find_latest_version
    installed_version=$(check_if_installed)
    if [ -n "$installed_version" ]; then
        logger "Datload v$installed_version is currently installed."
        update_app "$installed_version"
    else
        download_zip
        install_app
    fi
}

main "$@"
