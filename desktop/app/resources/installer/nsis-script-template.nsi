Unicode True
RequestExecutionLevel user
SetCompressor /SOLID lzma
!include "LogicLib.nsh"
!include "MUI2.nsh"
!include "FileFunc.nsh"


{{#if sign_command}}
; %1 is the file that NSIS has just made, "= 0" stops everything when it can't be signed
!uninstfinalize '{{ sign_command }} "%1"' = 0
!finalize '{{ sign_command }} "%1"' = 0
{{/if}}
!define APP_PUBLISHER "{{ app_publisher }}"
!define APP_PACKAGE_NAME "{{ app_package_name }}"
!define APP_NAME "{{ app_name }}"
!define APP_DISPLAY_NAME "{{ app_display_name }}"
!define APP_DATA_DIR_NAME "{{ app_data_dir_name }}"
!define APP_VERSION "{{ app_version }}"
!define APP_VERSION_WITH_BUILD "{{ app_version_with_build }}"
!define APP_DISPLAY_VERSION "{{ app_display_version }}"
!define SOURCE_CODE_URL "{{ source_code_url }}"
!define PROJECT_WEBSITE "{{ project_website }}"
!define COPYRIGHT "{{ copyright }}"

!define INPUT_DIR "{{ input_dir }}"
!define LICENSE_FILE "{{ license_file }}"
!define MAIN_BINARY_NAME "${APP_NAME}"
!define NATIVE_MESSAGING_HOST_BINARY_NAME "{{ native_messaging_host_binary_name }}"
!define CLI_BINARY_NAME "{{ cli_binary_name }}"

!define SIDEBAR_IMAGE "{{ sidebar_image_file }}"
!define HEADER_IMAGE "{{ header_image_file }}"
!define ICON_FILE "{{ icon_file }}"

!define REG_UNINSTALL_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP_NAME}"
!define REG_RUN_KEY "Software\Microsoft\Windows\CurrentVersion\Run"
!define REG_CHROME_HOST_KEY "Software\Google\Chrome\NativeMessagingHosts\${APP_PACKAGE_NAME}"
!define REG_FIREFOX_HOST_KEY "Software\Mozilla\NativeMessagingHosts\${APP_PACKAGE_NAME}"
!define REG_APP_KEY "Software\${APP_NAME}"
; browsers offer the extensions listed here to the user, only when they come from a store
!define CHROME_STORE_ID "{{ chrome_store_id }}"
!define EDGE_STORE_ID "{{ edge_store_id }}"
!define CHROME_STORE_UPDATE_URL "https://clients2.google.com/service/update2/crx"
!define EDGE_STORE_UPDATE_URL "https://edge.microsoft.com/extensionwebstorebase/v1/crx"
!define REG_CHROME_EXTENSIONS_KEY "Software\Google\Chrome\Extensions"
!define REG_EDGE_EXTENSIONS_KEY "Software\Microsoft\Edge\Extensions"
!define BROWSER_EXTENSION_DIR_NAME "browser-extension"
!define REG_BROWSER_EXTENSION_VALUE "BrowserExtension"
!define REG_TORRENTS_VALUE "Torrents"
!define DEEPLINK_SCHEME "{{ deeplink_scheme }}"
; the app writes the same keys in its settings page (WindowsTorrentAssociation.kt)
!define TORRENT_FILE_TYPE "Datload.Torrent"
!define REG_MAGNET_KEY "Software\Classes\magnet"
!define REG_TORRENT_EXTENSION_KEY "Software\Classes\.torrent"

; icon for this installer!

Icon "${ICON_FILE}"
!define MUI_ICON "${ICON_FILE}"
!define MUI_UNICON "${ICON_FILE}"

!if "${SIDEBAR_IMAGE}" != ""
  !define MUI_WELCOMEFINISHPAGE_BITMAP "${SIDEBAR_IMAGE}"

  !define MUI_UNWELCOMEFINISHPAGE_BITMAP "${SIDEBAR_IMAGE}"
!endif

!if "${HEADER_IMAGE}" != ""
  !define MUI_HEADERIMAGE
  !define MUI_HEADERIMAGE_BITMAP  "${HEADER_IMAGE}"

  !define MUI_UNHEADERIMAGE
  !define MUI_UNHEADERIMAGE_BITMAP "${HEADER_IMAGE}"
!endif

Name "${APP_DISPLAY_NAME}"
OutFile "{{ output_file }}"

InstallDir "$LOCALAPPDATA\${APP_NAME}"



!define INSTALL_DIR `$INSTDIR`
; the new version waits there until it is complete, and the old one until the new one is in place
!define NEW_FILES_DIR "${INSTALL_DIR}\.datload-new"
!define OLD_FILES_DIR "${INSTALL_DIR}\.datload-old"
!define START_MENU_SHORTCUT "$SMPROGRAMS\${APP_DISPLAY_NAME}\${APP_DISPLAY_NAME}.lnk"
!define DESKTOP_SHORTCUT "$DESKTOP\${APP_DISPLAY_NAME}.lnk"
!define OPEN_LINK_COMMAND `"${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe" "%1"`
; the folder of the version that is already installed, empty for a first installation
Var previousInstallPath
; what the app does after a silent update, it is asked by UpdateInstallerByWindowsExecutable.kt
Var appArguments
Var staysClosed

Function .onInit

    ${GetParameters} $0
    ClearErrors
    ${GetOptions} $0 "/BACKGROUND" $1
    ${IfNot} ${Errors}
        StrCpy $appArguments "--background"
    ${EndIf}
    ClearErrors
    ${GetOptions} $0 "/STAYCLOSED" $1
    ${IfNot} ${Errors}
        StrCpy $staysClosed "1"
    ${EndIf}
    ClearErrors

    ; the first section writes it again, so it is read before
    ReadRegStr $previousInstallPath SHCTX "${REG_APP_KEY}" "InstallPath"

    ; Call RestorePreviousInstallLocation

FunctionEnd

; configure instfiles page
!define MUI_FINISHPAGE_NOAUTOCLOSE
!define MUI_INSTFILESPAGE_NOAUTOCLOSE

; configure finish page
!define MUI_FINISHPAGE_LINK "$(TEXT_OPEN_PROJECT)"
!define MUI_FINISHPAGE_LINK_LOCATION "${SOURCE_CODE_URL}"
!define MUI_FINISHPAGE_RUN
!define MUI_FINISHPAGE_RUN_FUNCTION RunMainBinary

;Installation Pages
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_LICENSE "${LICENSE_FILE}"
!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH

;Uninstallation Pages
!insertmacro MUI_UNPAGE_WELCOME
!insertmacro MUI_UNPAGE_COMPONENTS
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_UNPAGE_FINISH

; set languages, Windows chooses the one of the user, or the first one
!insertmacro MUI_LANGUAGE "English"
!insertmacro MUI_LANGUAGE "French"

LangString TEXT_OPEN_PROJECT ${LANG_ENGLISH} "Open project in GitHub"
LangString TEXT_OPEN_PROJECT ${LANG_FRENCH} "Ouvrir le projet sur GitHub"
LangString TEXT_NOT_INSTALLED ${LANG_ENGLISH} "${APP_DISPLAY_NAME} can't be installed. Check the free space of the disk, and try again."
LangString TEXT_NOT_INSTALLED ${LANG_FRENCH} "${APP_DISPLAY_NAME} ne peut pas être installé. Vérifiez l'espace libre du disque, puis réessayez."
LangString TEXT_START_MENU ${LANG_ENGLISH} "Start Menu"
LangString TEXT_START_MENU ${LANG_FRENCH} "Menu Démarrer"
LangString TEXT_DESKTOP_SHORTCUT ${LANG_ENGLISH} "Desktop Shortcut"
LangString TEXT_DESKTOP_SHORTCUT ${LANG_FRENCH} "Raccourci sur le Bureau"
LangString TEXT_DEEPLINK ${LANG_ENGLISH} "Open ${DEEPLINK_SCHEME}:// links"
LangString TEXT_DEEPLINK ${LANG_FRENCH} "Ouvrir les liens ${DEEPLINK_SCHEME}://"
LangString TEXT_TORRENTS ${LANG_ENGLISH} "Open torrents (magnet links, .torrent files)"
LangString TEXT_TORRENTS ${LANG_FRENCH} "Ouvrir les torrents (liens magnet, fichiers .torrent)"
LangString TEXT_BROWSER_EXTENSION ${LANG_ENGLISH} "Browser extension (Chrome, Edge)"
LangString TEXT_BROWSER_EXTENSION ${LANG_FRENCH} "Extension de navigateur (Chrome, Edge)"
LangString TEXT_UNINSTALL ${LANG_ENGLISH} "Uninstall ${APP_DISPLAY_NAME}"
LangString TEXT_UNINSTALL ${LANG_FRENCH} "Désinstaller ${APP_DISPLAY_NAME}"
LangString TEXT_REMOVE_USER_DATA ${LANG_ENGLISH} "Remove my data"
LangString TEXT_REMOVE_USER_DATA ${LANG_FRENCH} "Supprimer mes données"

!macro versionInformation language
    VIAddVersionKey /LANG=${language} "ProductName" "${APP_DISPLAY_NAME}"
    VIAddVersionKey /LANG=${language} "CompanyName" "${APP_PUBLISHER}"
    VIAddVersionKey /LANG=${language} "FileDescription" "${APP_DISPLAY_NAME}"
    VIAddVersionKey /LANG=${language} "LegalCopyright" "${COPYRIGHT}"
    VIAddVersionKey /LANG=${language} "FileVersion" "${APP_VERSION_WITH_BUILD}"
    VIAddVersionKey /LANG=${language} "ProductVersion" "${APP_VERSION_WITH_BUILD}"
!macroend

VIProductVersion "${APP_VERSION_WITH_BUILD}"
!insertmacro versionInformation ${LANG_ENGLISH}
!insertmacro versionInformation ${LANG_FRENCH}

!macro deleteRootFile fileName
    Delete "${INSTALL_DIR}\${fileName}"
!macroend

; a macro clear files to cleanup installation folder
!macro clearFiles
    RmDir /r "${NEW_FILES_DIR}"
    RmDir /r "${OLD_FILES_DIR}"
    RmDir /r "${INSTALL_DIR}\app"
    RmDir /r "${INSTALL_DIR}\runtime"
    Delete "${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe"
    Delete "${INSTALL_DIR}\${MAIN_BINARY_NAME}.ico"
    Delete "${INSTALL_DIR}\${CLI_BINARY_NAME}.exe"
    Delete "${INSTALL_DIR}\${NATIVE_MESSAGING_HOST_BINARY_NAME}.exe"
    ; all the files that the installer puts next to the app, like the libraries of Windows
    {{#each root_files}}
    !insertmacro deleteRootFile "{{ this }}"
    {{/each}}
    Delete "${INSTALL_DIR}\uninstall.exe"
    RmDir "${INSTALL_DIR}"
!macroend

Function RunMainBinary
   Exec '"${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe" $appArguments'
FunctionEnd

; moves "$2" of the folder $3 to the folder $4, and sets the error flag when it can't
Function MoveAppFile
    StrCpy $5 0
    ${Do}
        ClearErrors
        Rename "$3\$2" "$4\$2"
        ${IfNot} ${Errors}
            Return
        ${EndIf}
        ; Windows can hold the files for a moment after the end of the app
        IntOp $5 $5 + 1
        Sleep 500
    ${LoopUntil} $5 >= 30
    SetErrors
FunctionEnd

; puts the new version in place of the old one, and sets the error flag when it can't
Function ReplaceAppFiles
    RmDir /r "${OLD_FILES_DIR}"
    CreateDirectory "${OLD_FILES_DIR}"
    FindFirst $1 $2 "${NEW_FILES_DIR}\*"
    ${DoWhile} $2 != ""
        ${If} $2 != "."
        ${AndIf} $2 != ".."
            ${If} ${FileExists} "${INSTALL_DIR}\$2"
                StrCpy $3 "${INSTALL_DIR}"
                StrCpy $4 "${OLD_FILES_DIR}"
                Call MoveAppFile
                ${If} ${Errors}
                    FindClose $1
                    SetErrors
                    Return
                ${EndIf}
            ${EndIf}
            StrCpy $3 "${NEW_FILES_DIR}"
            StrCpy $4 "${INSTALL_DIR}"
            Call MoveAppFile
            ${If} ${Errors}
                FindClose $1
                SetErrors
                Return
            ${EndIf}
        ${EndIf}
        FindNext $1 $2
    ${Loop}
    FindClose $1
    ClearErrors
FunctionEnd

Function RestoreOldFiles
    FindFirst $1 $2 "${OLD_FILES_DIR}\*"
    ${DoWhile} $2 != ""
        ${If} $2 != "."
        ${AndIf} $2 != ".."
            RmDir /r "${INSTALL_DIR}\$2"
            Delete "${INSTALL_DIR}\$2"
            StrCpy $3 "${OLD_FILES_DIR}"
            StrCpy $4 "${INSTALL_DIR}"
            Call MoveAppFile
        ${EndIf}
        FindNext $1 $2
    ${Loop}
    FindClose $1
    ; it is only removed when it is empty
    RmDir "${OLD_FILES_DIR}"
FunctionEnd

Function StartAfterSilentUpdate
    ${If} $staysClosed != "1"
        Call RunMainBinary
    ${EndIf}
FunctionEnd

; sets the error flag when the app is open, and stays open for a few seconds: it may be about to end
Function WaitForAppToEnd
    StrCpy $1 0
    ${Do}
        ; the app of another user of this computer does not matter
        nsExec::Exec '"$SYSDIR\cmd.exe" /c tasklist /FI "IMAGENAME eq ${MAIN_BINARY_NAME}.exe" /FI "USERNAME eq %USERNAME%" /FO CSV /NH | "$SYSDIR\find.exe" "${MAIN_BINARY_NAME}.exe"'
        Pop $0
        ${If} $0 != "0"
            ClearErrors
            Return
        ${EndIf}
        IntOp $1 $1 + 1
        ${If} $1 >= 5
            SetErrors
            Return
        ${EndIf}
        Sleep 1000
    ${Loop}
FunctionEnd

!macro closeProcess executableName
    DetailPrint "Stopping Executable ${executableName}"

    ${If} "$EXEFILE" != "${executableName}"
        nsExec::ExecToLog 'taskkill /F /IM "${executableName}"'
        Pop $0
    ${Else}
        DetailPrint "It seems that installer file name is same as executable name"
        DetailPrint "Please close app manually"
        StrCpy $0 "1"
    ${Endif}
!macroend

; Function RestorePreviousInstallLocation
;     ReadRegStr $4 SHCTX "${REG_APP_KEY}" "InstallPath"
;     ${if} $4 != ""
;         StrCpy $INSTDIR $4
;     ${endif}
; FunctionEnd

; I should improve this.
!macro closeApp
    !insertmacro closeProcess "${NATIVE_MESSAGING_HOST_BINARY_NAME}.exe"
    !insertmacro closeProcess "${CLI_BINARY_NAME}.exe"
    !insertmacro closeProcess "${MAIN_BINARY_NAME}.exe"

    ${If} $0 == "0"
        Sleep 500
        BringToFront ; when we sleep it seems that window goes down
        DetailPrint "Current app stopped successfully"
    ${Endif}
!macroend

!macro CreateStartMenu
	createDirectory "$SMPROGRAMS\${APP_DISPLAY_NAME}"
	createShortCut "${START_MENU_SHORTCUT}" "${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe"
!macroend

!macro RemoveStartMenu
	RmDir /r "$SMPROGRAMS\${APP_DISPLAY_NAME}"
!macroend

!macro AddBrowserExtension
    !if "${CHROME_STORE_ID}" != ""
        WriteRegStr SHCTX "${REG_CHROME_EXTENSIONS_KEY}\${CHROME_STORE_ID}" "update_url" "${CHROME_STORE_UPDATE_URL}"
    !endif
    ; Edge accepts the extensions of both stores
    !if "${EDGE_STORE_ID}" != ""
        WriteRegStr SHCTX "${REG_EDGE_EXTENSIONS_KEY}\${EDGE_STORE_ID}" "update_url" "${EDGE_STORE_UPDATE_URL}"
        ; an older version of the installer may have added the one of the other store
        !if "${CHROME_STORE_ID}" != ""
            DeleteRegKey SHCTX "${REG_EDGE_EXTENSIONS_KEY}\${CHROME_STORE_ID}"
        !endif
    !else if "${CHROME_STORE_ID}" != ""
        WriteRegStr SHCTX "${REG_EDGE_EXTENSIONS_KEY}\${CHROME_STORE_ID}" "update_url" "${CHROME_STORE_UPDATE_URL}"
    !endif
!macroend

!macro RemoveBrowserExtension
    !if "${CHROME_STORE_ID}" != ""
        DeleteRegKey SHCTX "${REG_CHROME_EXTENSIONS_KEY}\${CHROME_STORE_ID}"
        DeleteRegKey SHCTX "${REG_EDGE_EXTENSIONS_KEY}\${CHROME_STORE_ID}"
    !endif
    !if "${EDGE_STORE_ID}" != ""
        DeleteRegKey SHCTX "${REG_EDGE_EXTENSIONS_KEY}\${EDGE_STORE_ID}"
    !endif
    ; the app puts the extension there for the users who add it by hand, it is of no use without the app
    RmDir /r "$PROFILE\${APP_DATA_DIR_NAME}\${BROWSER_EXTENSION_DIR_NAME}"
    RmDir /r "${INSTALL_DIR}\${APP_DATA_DIR_NAME}\${BROWSER_EXTENSION_DIR_NAME}"
!macroend

; another torrent app stays the one that opens them, the user can choose in the settings of Windows
!macro AddTorrentAssociation
    WriteRegStr SHCTX "Software\Classes\${TORRENT_FILE_TYPE}" "" "Torrent"
    WriteRegStr SHCTX "Software\Classes\${TORRENT_FILE_TYPE}\shell\open\command" "" `${OPEN_LINK_COMMAND}`
    WriteRegStr SHCTX "${REG_TORRENT_EXTENSION_KEY}\OpenWithProgids" "${TORRENT_FILE_TYPE}" ""
    ReadRegStr $0 HKCR ".torrent" ""
    ${If} $0 == ""
        WriteRegStr SHCTX "${REG_TORRENT_EXTENSION_KEY}" "" "${TORRENT_FILE_TYPE}"
    ${EndIf}
    ReadRegStr $0 HKCR "magnet\shell\open\command" ""
    ${If} $0 == ""
        WriteRegStr SHCTX "${REG_MAGNET_KEY}" "" "URL:Magnet"
        WriteRegStr SHCTX "${REG_MAGNET_KEY}" "URL Protocol" ""
        WriteRegStr SHCTX "${REG_MAGNET_KEY}\shell\open\command" "" `${OPEN_LINK_COMMAND}`
    ${EndIf}
!macroend

!macro RemoveTorrentAssociation
    DeleteRegKey SHCTX "Software\Classes\${TORRENT_FILE_TYPE}"
    DeleteRegValue SHCTX "${REG_TORRENT_EXTENSION_KEY}\OpenWithProgids" "${TORRENT_FILE_TYPE}"
    ReadRegStr $0 SHCTX "${REG_TORRENT_EXTENSION_KEY}" ""
    ${If} $0 == "${TORRENT_FILE_TYPE}"
        DeleteRegValue SHCTX "${REG_TORRENT_EXTENSION_KEY}" ""
    ${EndIf}
    ReadRegStr $0 SHCTX "${REG_MAGNET_KEY}\shell\open\command" ""
    ${If} $0 == `${OPEN_LINK_COMMAND}`
        DeleteRegKey SHCTX "${REG_MAGNET_KEY}"
    ${EndIf}
!macroend

!macro RemoveUserData
	RMDir /r "$PROFILE\${APP_DATA_DIR_NAME}"
	RmDir /r "${INSTALL_DIR}\${APP_DATA_DIR_NAME}"
!macroend

!macro CreateDesktopShortcut
    CreateShortcut "${DESKTOP_SHORTCUT}" "${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe"
!macroend

!macro RemoveDesktopShortCut
	Delete "${DESKTOP_SHORTCUT}"
!macroend

Function .onInstSuccess
    ; Check if the installer is running in silent mode
    ${If} ${Silent}
        Call StartAfterSilentUpdate
    ${Endif}
FunctionEnd

Section "${APP_DISPLAY_NAME}"
    SectionInstType RO

    ; the app in place stays open and complete in the meantime: the computer can be shut down, or the disk be full
    DetailPrint "writing new data"
    RmDir /r "${NEW_FILES_DIR}"
    SetOutPath "${NEW_FILES_DIR}"
    ClearErrors
    File /nonfatal /r "${INPUT_DIR}\"
    ${If} ${Errors}
        SetOutPath "${INSTALL_DIR}"
        RmDir /r "${NEW_FILES_DIR}"
        Abort "$(TEXT_NOT_INSTALLED)"
    ${EndIf}
    ; a folder can't be removed while it is the current one
    SetOutPath "${INSTALL_DIR}"

    ${If} $staysClosed == "1"
        Call WaitForAppToEnd
        ${If} ${Errors}
            ; the user has quit the app, then opened it again: it must not be closed, it asks for the update again later
            RmDir /r "${NEW_FILES_DIR}"
            Abort "$(TEXT_NOT_INSTALLED)"
        ${EndIf}
    ${EndIf}

    DetailPrint "Closing app (if any)"
    !insertmacro closeApp
    DetailPrint "replacing old app (if any)"
    Call ReplaceAppFiles
    ${If} ${Errors}
        Call RestoreOldFiles
        RmDir /r "${NEW_FILES_DIR}"
        ${If} ${Silent}
            Call StartAfterSilentUpdate
        ${EndIf}
        Abort "$(TEXT_NOT_INSTALLED)"
    ${EndIf}
    RmDir /r "${OLD_FILES_DIR}"
    RmDir /r "${NEW_FILES_DIR}"

    WriteUninstaller "${INSTALL_DIR}\uninstall.exe"

    ; Registry information for add/remove programs
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "DisplayName" "${APP_DISPLAY_NAME}"
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "DisplayIcon" "$\"${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe$\""
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "DisplayVersion" "${APP_VERSION}"
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "Publisher" "${APP_PUBLISHER}"
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "InstallLocation" "$\"${INSTALL_DIR}$\""
    WriteRegStr SHCTX "${REG_UNINSTALL_KEY}" "UninstallString" "$\"${INSTALL_DIR}\uninstall.exe$\""
    WriteRegDWORD SHCTX "${REG_UNINSTALL_KEY}" "NoModify" "1"
    WriteRegDWORD SHCTX "${REG_UNINSTALL_KEY}" "NoRepair" "1"

    ; Registry keys for app installation path and version
    WriteRegStr SHCTX "${REG_APP_KEY}" "InstallPath" "${INSTALL_DIR}"
    WriteRegStr SHCTX "${REG_APP_KEY}" "Version" "${APP_VERSION}"
SectionEnd

; updates are silent and run every section: they must not put back a shortcut that the user has unticked or deleted
Section "$(TEXT_START_MENU)"
    ${IfNot} ${Silent}
    ${OrIf} $previousInstallPath == ""
    ${OrIf} ${FileExists} "${START_MENU_SHORTCUT}"
        !insertmacro CreateStartMenu
    ${EndIf}
SectionEnd

Section "$(TEXT_DESKTOP_SHORTCUT)"
    ${IfNot} ${Silent}
    ${OrIf} $previousInstallPath == ""
    ${OrIf} ${FileExists} "${DESKTOP_SHORTCUT}"
        !insertmacro CreateDesktopShortcut
    ${EndIf}
SectionEnd

Section "$(TEXT_DEEPLINK)"
    ; the settings of the app can remove it, an update must not put it back
    ReadRegStr $0 SHCTX "Software\Classes\${DEEPLINK_SCHEME}" ""
    ${IfNot} ${Silent}
    ${OrIf} $previousInstallPath == ""
    ${OrIf} $0 != ""
        WriteRegStr SHCTX "Software\Classes\${DEEPLINK_SCHEME}" "" "URL:${APP_DISPLAY_NAME}"
        WriteRegStr SHCTX "Software\Classes\${DEEPLINK_SCHEME}" "URL Protocol" ""
        WriteRegStr SHCTX "Software\Classes\${DEEPLINK_SCHEME}\shell\open\command" "" "$\"${INSTALL_DIR}\${MAIN_BINARY_NAME}.exe$\" $\"%1$\""
    ${EndIf}
SectionEnd

; updates are silent and run every section: they must not add what the user has unticked
Section "-RememberTorrents"
    ${IfNot} ${Silent}
        WriteRegStr SHCTX "${REG_APP_KEY}" "${REG_TORRENTS_VALUE}" "0"
    ${EndIf}
SectionEnd

Section "$(TEXT_TORRENTS)"
    ReadRegStr $0 SHCTX "${REG_APP_KEY}" "${REG_TORRENTS_VALUE}"
    ReadRegStr $1 SHCTX "Software\Classes\${TORRENT_FILE_TYPE}" ""
    ${If} ${Silent}
    ${AndIf} $0 == "1"
    ${AndIf} $1 == ""
        ; it was there, so it was removed in the settings of the app
        WriteRegStr SHCTX "${REG_APP_KEY}" "${REG_TORRENTS_VALUE}" "0"
    ${ElseIfNot} ${Silent}
    ${OrIf} $0 == ""
        WriteRegStr SHCTX "${REG_APP_KEY}" "${REG_TORRENTS_VALUE}" "1"
    ${EndIf}
    ReadRegStr $0 SHCTX "${REG_APP_KEY}" "${REG_TORRENTS_VALUE}"
    ${If} $0 != "0"
        !insertmacro AddTorrentAssociation
    ${EndIf}
SectionEnd

!if "${CHROME_STORE_ID}${EDGE_STORE_ID}" != ""
; updates are silent and run every section: they must not add what the user has unticked
Section "-RememberBrowserExtension"
    ${IfNot} ${Silent}
        WriteRegStr SHCTX "${REG_APP_KEY}" "${REG_BROWSER_EXTENSION_VALUE}" "0"
    ${EndIf}
SectionEnd

Section "$(TEXT_BROWSER_EXTENSION)"
    ${IfNot} ${Silent}
        WriteRegStr SHCTX "${REG_APP_KEY}" "${REG_BROWSER_EXTENSION_VALUE}" "1"
    ${EndIf}
    ReadRegStr $0 SHCTX "${REG_APP_KEY}" "${REG_BROWSER_EXTENSION_VALUE}"
    ${If} $0 != "0"
        !insertmacro AddBrowserExtension
    ${EndIf}
SectionEnd
!endif

Section /o "un.$(TEXT_REMOVE_USER_DATA)"
    !insertmacro RemoveUserData
SectionEnd

Section "un.$(TEXT_UNINSTALL)"
    SectionInstType RO

    !insertmacro closeApp
    !insertmacro clearFiles

    !insertmacro RemoveStartMenu
    !insertmacro RemoveDesktopShortCut
    !insertmacro RemoveBrowserExtension
    !insertmacro RemoveTorrentAssociation

    DeleteRegKey SHCTX "${REG_UNINSTALL_KEY}"
    DeleteRegKey SHCTX "${REG_APP_KEY}"
    DeleteRegKey SHCTX "Software\Classes\${DEEPLINK_SCHEME}"

    ; remove auto start on boot registry
    DeleteRegValue SHCTX "${REG_RUN_KEY}" "${APP_DISPLAY_NAME}"

    ; the app registers itself in the browsers when it starts
    DeleteRegKey SHCTX "${REG_CHROME_HOST_KEY}"
    DeleteRegKey SHCTX "${REG_FIREFOX_HOST_KEY}"
SectionEnd
