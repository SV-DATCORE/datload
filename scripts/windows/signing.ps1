# Functions that sign the Windows programs. Used by sign-release.ps1 and sign-file.ps1, for Windows PowerShell 5.
# Keep the byte order mark at the start of this file: without it, PowerShell 5 misreads the accents.

Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem

$PublisherName = 'SV DATCORE'
$ProductName = 'Datload'
$ProductWebsite = 'https://svdatcore.com'
# the signature stays valid after the end of the certificate, thanks to the date given by this server
$TimestampServer = 'http://time.certum.pl'
$TimestampAttempts = 3

function Find-SignTool {
    $kits = Join-Path ${env:ProgramFiles(x86)} 'Windows Kits\10\bin'
    $tool = Get-ChildItem -Path $kits -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -as [version] } |
        Sort-Object { [version]$_.Name } -Descending |
        ForEach-Object { Join-Path $_.FullName 'x64\signtool.exe' } |
        Where-Object { Test-Path -LiteralPath $_ } |
        Select-Object -First 1
    if (-not $tool) { throw 'signtool.exe est introuvable : installez le « Windows SDK » de Microsoft (outils de signature).' }
    $tool
}

# The certificate stays at Certum: SimplySign Desktop shows it to Windows once the user is signed in.
function Find-PublisherCertificate([string]$Publisher = $PublisherName) {
    $certificate = Get-ChildItem Cert:\CurrentUser\My -CodeSigningCert |
        Where-Object { $_.HasPrivateKey -and $_.NotAfter -gt (Get-Date) -and $_.Subject.Contains($Publisher) } |
        Sort-Object NotAfter -Descending |
        Select-Object -First 1
    if (-not $certificate) {
        throw "Aucun certificat valide au nom de $Publisher : ouvrez SimplySign Desktop, connectez-vous avec le code du téléphone, puis relancez."
    }
    $certificate
}

function Get-SigningCertificate {
    if ($env:DATLOAD_SIGN_TEST_CERTIFICATE) {
        return New-Object Security.Cryptography.X509Certificates.X509Certificate2(
            $env:DATLOAD_SIGN_TEST_CERTIFICATE, $env:DATLOAD_SIGN_TEST_PASSWORD)
    }
    Find-PublisherCertificate
}

function Protect-Program([string[]]$Files) {
    $tool = Find-SignTool
    $options = @('sign', '/q', '/fd', 'SHA256', '/d', $ProductName, '/du', $ProductWebsite)
    if ($env:DATLOAD_SIGN_TEST_CERTIFICATE) {
        $options += @('/f', $env:DATLOAD_SIGN_TEST_CERTIFICATE, '/p', $env:DATLOAD_SIGN_TEST_PASSWORD)
        $attempts = 1
    } else {
        $options += @('/sha1', (Find-PublisherCertificate).Thumbprint, '/tr', $TimestampServer, '/td', 'SHA256')
        $attempts = $TimestampAttempts
    }
    for ($attempt = 1; $attempt -le $attempts; $attempt++) {
        & $tool @options @Files | Out-Host
        if ($LASTEXITCODE -eq 0) { return }
        # the timestamp server does not always answer
        if ($attempt -lt $attempts) { Start-Sleep -Seconds (5 * $attempt) }
    }
    throw "La signature a échoué (signtool, code $LASTEXITCODE)."
}

# The programs of a folder that nobody has signed. The others keep their signature, like those of Microsoft.
function Get-UnsignedProgram([string]$Folder) {
    Get-ChildItem -LiteralPath $Folder -Recurse -File |
        Where-Object { $_.Extension -in '.exe', '.dll' } |
        ForEach-Object {
            $status = (Get-AuthenticodeSignature -LiteralPath $_.FullName).Status
            if ($status -eq 'NotSigned') { $_.FullName }
            elseif ($status -ne 'Valid') { throw "La signature de $($_.FullName) n'est pas valide ($status)." }
        }
}

# Checks that Windows accepts the signature, and that it is ours.
function Assert-Signed([string[]]$Files) {
    $certificate = Get-SigningCertificate
    foreach ($file in $Files) {
        $signature = Get-AuthenticodeSignature -LiteralPath $file
        $isOurs = $signature.SignerCertificate -and $signature.SignerCertificate.Thumbprint -eq $certificate.Thumbprint
        # Windows does not trust a test certificate
        $isAccepted = $signature.Status -eq 'Valid' -or
            ($env:DATLOAD_SIGN_TEST_CERTIFICATE -and $signature.Status -eq 'UnknownError')
        if (-not ($isOurs -and $isAccepted)) { throw "$file n'est pas signé correctement ($($signature.Status))." }
    }
}

# Replaces the content of some entries of a ZIP or JAR file. The other entries, the order and the dates do not change.
function Update-ArchiveEntry([string]$Archive, [hashtable]$Files) {
    $zip = [IO.Compression.ZipFile]::Open($Archive, 'Update')
    try {
        foreach ($name in $Files.Keys) {
            $entry = $zip.GetEntry($name)
            if (-not $entry) { throw "$name est absent de $Archive." }
            $date = $entry.LastWriteTime
            $content = [IO.File]::ReadAllBytes($Files[$name])
            $stream = $entry.Open()
            try {
                $stream.SetLength(0)
                $stream.Write($content, 0, $content.Length)
            } finally { $stream.Dispose() }
            $entry.LastWriteTime = $date
        }
    } finally { $zip.Dispose() }
}

# Extracts the programs of the JAR files: the app loads them too, like the torrent engine.
function Expand-JarProgram([string]$Folder, [string]$Destination) {
    $number = 0
    foreach ($jar in Get-ChildItem -LiteralPath $Folder -Recurse -File -Filter '*.jar') {
        $zip = [IO.Compression.ZipFile]::OpenRead($jar.FullName)
        try {
            foreach ($entry in $zip.Entries | Where-Object { [IO.Path]::GetExtension($_.Name) -in '.exe', '.dll' }) {
                $number++
                # a name of our own: the one written in the archive could lead out of the folder
                $file = Join-Path $Destination "$number$([IO.Path]::GetExtension($entry.Name))"
                [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $file)
                [pscustomobject]@{ Jar = $jar.FullName; Entry = $entry.FullName; File = $file }
            }
        } finally { $zip.Dispose() }
    }
}

# Signs the programs of the archive of the app, and leaves in $Folder the same files for the installer.
function Protect-AppArchive([string]$Archive, [string]$Folder) {
    if (Test-Path -LiteralPath $Folder) { throw "Le dossier $Folder existe déjà." }
    $jarPrograms = Join-Path ([IO.Path]::GetTempPath()) "datload-signing-$([guid]::NewGuid())"
    New-Item -ItemType Directory -Path $jarPrograms | Out-Null
    try {
        [IO.Compression.ZipFile]::ExtractToDirectory($Archive, $Folder)
        $root = (Get-Item -LiteralPath $Folder).FullName.TrimEnd('\') + '\'

        $programs = @(Get-UnsignedProgram $root)
        $inJars = @(Expand-JarProgram $root $jarPrograms)
        $unsignedInJars = @(Get-UnsignedProgram $jarPrograms)
        $inJars = @($inJars | Where-Object { $_.File -in $unsignedInJars })
        $toSign = $programs + $unsignedInJars
        if (-not $toSign) { throw "$Archive ne contient aucun programme à signer." }
        Protect-Program $toSign
        Assert-Signed $toSign

        $changed = $programs
        foreach ($group in $inJars | Group-Object Jar) {
            $files = @{}
            $group.Group | ForEach-Object { $files[$_.Entry] = $_.File }
            Update-ArchiveEntry $group.Name $files
            $changed += $group.Name
        }
        $entries = @{}
        $changed | ForEach-Object { $entries[$_.Substring($root.Length).Replace('\', '/')] = $_ }
        Update-ArchiveEntry $Archive $entries
        Write-Host "$($toSign.Count) programmes signés dans $(Split-Path $Archive -Leaf)"
    } finally {
        Remove-Item -LiteralPath $jarPrograms -Recurse -Force
    }
}
