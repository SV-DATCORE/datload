# Signs the Windows files of a release that GitHub has built, while it is still a draft. See SIGNER.md.
#
#   powershell -ExecutionPolicy Bypass -File scripts\windows\sign-release.ps1 1.4.0           signs the files
#   powershell -ExecutionPolicy Bypass -File scripts\windows\sign-release.ps1 1.4.0 -Upload   and sends them to the draft
#
# To try it without the certificate: -TestCertificate file.pfx, with its password in DATLOAD_SIGN_TEST_PASSWORD,
# and -Archives with a folder that has the ZIP files. Windows does not trust these files, so they can't be sent.
param(
    [Parameter(Mandatory, Position = 0)][ValidatePattern('^\d+\.\d+\.\d+(-[0-9A-Za-z.]+)?$')][string]$Version,
    [switch]$Upload,
    [string]$TestCertificate,
    [string]$Archives
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\signing.ps1"

$repository = (Resolve-Path "$PSScriptRoot\..\..").Path
$tag = "v$Version"
$output = Join-Path $repository "build\windows-signing\$Version"

function Invoke-Tool([string]$Tool, [string[]]$Arguments) {
    & $Tool @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Tool $($Arguments[0]) a échoué (code $LASTEXITCODE)." }
}

function Find-MakeNsis {
    $candidates = @($env:MAKENSIS, "${env:ProgramFiles(x86)}\NSIS\makensis.exe", "$env:LOCALAPPDATA\tauri\NSIS\makensis.exe")
    $tool = $candidates | Where-Object { $_ -and (Test-Path -LiteralPath $_) } | Select-Object -First 1
    if (-not $tool) { throw 'makensis.exe est introuvable : installez NSIS, ou donnez son chemin dans MAKENSIS.' }
    $tool
}

# The installer is made here from the script of this checkout, which must be the one of the release.
function Assert-Release {
    $head = Invoke-Tool git @('-C', $repository, 'rev-parse', 'HEAD')
    $released = Invoke-Tool git @('-C', $repository, 'rev-parse', "$tag^{commit}")
    if ($head -ne $released) { throw "Le dossier n'est pas à la version $tag : lancez « git checkout $tag », puis recommencez." }
    if (Invoke-Tool git @('-C', $repository, 'status', '--porcelain', '--untracked-files=no')) {
        throw 'Des fichiers du projet sont modifiés : enregistrez-les ou annulez-les, puis recommencez.'
    }
    if ((Invoke-Tool gh @('release', 'view', $tag, '--json', 'isDraft', '--jq', '.isDraft')) -ne 'true') {
        throw "La version $tag est déjà publique : ses fichiers ne doivent plus changer. Signez une nouvelle version."
    }
}

function Get-Archive {
    if ($Archives) {
        Copy-Item -Path (Join-Path $Archives "Datload_${Version}_windows_*.zip") -Destination $output
    } else {
        Invoke-Tool gh @('release', 'download', $tag, '--dir', $output, '--pattern', 'Datload_*_windows_*.zip*') | Out-Host
    }
    $found = @(Get-ChildItem -LiteralPath $output -Filter '*.zip')
    if (-not $found) { throw "Aucune archive Windows de la version $Version." }
    foreach ($archive in $found) {
        $expected = "$($archive.FullName).md5"
        if (-not $Archives -and (Get-Content -LiteralPath $expected -Raw).Trim() -ne (Get-Md5 $archive.FullName)) {
            throw "$($archive.Name) est abîmé : relancez pour le télécharger de nouveau."
        }
    }
    $found
}

function Get-Md5([string]$File) { (Get-FileHash -LiteralPath $File -Algorithm MD5).Hash.ToLowerInvariant() }

# NSIS signs the uninstaller while it makes the installer: nobody can sign it later.
function New-Installer([string]$AppFolder, [string]$Destination) {
    $env:DATLOAD_SIGN_COMMAND = "powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File `"$PSScriptRoot\sign-file.ps1`""
    $env:MAKENSIS = Find-MakeNsis
    $env:SKIP_ANDROID_BUILD = 'true'
    $env:GITHUB_CI = 'true'
    $env:GITHUB_REF = "refs/tags/$tag"
    Push-Location $repository
    try {
        Invoke-Tool "$repository\gradlew.bat" @(
            ':desktop:app:createInstaller', "-Pdatload.windowsAppImage=$AppFolder", '--console=plain') | Out-Host
    } finally { Pop-Location }
    Move-Item -LiteralPath "$repository\desktop\app\build\signed-installer\Datload.exe" -Destination $Destination
}

try {
    if ($TestCertificate) {
        if ($Upload) { throw 'Des fichiers signés avec un certificat de test ne sont jamais envoyés.' }
        $env:DATLOAD_SIGN_TEST_CERTIFICATE = (Resolve-Path -LiteralPath $TestCertificate).Path
    } else {
        $env:DATLOAD_SIGN_TEST_CERTIFICATE = $null
        if ($Archives) { throw '-Archives ne sert que pour un essai, avec -TestCertificate.' }
        Assert-Release
    }
    # before the long steps: the certificate, or a tool, can be missing
    $certificate = Get-SigningCertificate
    Find-SignTool | Out-Null
    Find-MakeNsis | Out-Null
    Write-Host "Certificat : $($certificate.Subject), valable jusqu'au $($certificate.NotAfter.ToString('dd/MM/yyyy'))"

    # only this script writes there
    if (Test-Path -LiteralPath $output) { Remove-Item -LiteralPath $output -Recurse -Force }
    New-Item -ItemType Directory -Path $output | Out-Null

    $files = foreach ($archive in Get-Archive) {
        $folder = Join-Path $output $archive.BaseName
        Protect-AppArchive $archive.FullName $folder
        $installer = Join-Path $output "$($archive.BaseName).exe"
        New-Installer (Join-Path $folder 'Datload') $installer
        Assert-Signed $installer
        foreach ($file in $installer, $archive.FullName) {
            [IO.File]::WriteAllText("$file.md5", (Get-Md5 $file))
            $file
            "$file.md5"
        }
    }

    if ($Upload) {
        Invoke-Tool gh (@('release', 'upload', $tag, '--clobber') + $files)
        Write-Host "Fichiers signés envoyés dans le brouillon $tag. Vous pouvez le rendre public."
    } else {
        Write-Host "Fichiers signés dans $output. Rien n'a été envoyé (ajoutez -Upload)."
    }
} catch {
    Write-Host "Arrêt : $($_.Exception.Message)"
    exit 1
}
