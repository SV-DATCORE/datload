# Signs one file. The installer script calls it for the installer and for the uninstaller, see sign-release.ps1.
param([Parameter(Mandatory)][string]$File)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\signing.ps1"

try {
    Protect-Program $File
    Assert-Signed $File
    Write-Host "signé : $(Split-Path $File -Leaf)"
} catch {
    Write-Host $_.Exception.Message
    exit 1
}
