# Explicit per-user development installation; never overwrite an existing installation or data.
[CmdletBinding(SupportsShouldProcess)]
param(
    [string]$Destination = (Join-Path $env:LOCALAPPDATA 'zerotrust\development')
)
$ErrorActionPreference = 'Stop'
if ([Environment]::OSVersion.Platform -ne [PlatformID]::Win32NT) { throw 'Windows is required.' }
$node = Get-Command node -CommandType Application -ErrorAction Stop
$versionText = & $node.Source --version
if ($LASTEXITCODE -ne 0 -or $versionText -notmatch '^v(\d+)\.(\d+)\.(\d+)$') { throw 'Cannot determine Node.js version.' }
if ([version]("$($Matches[1]).$($Matches[2]).$($Matches[3])") -lt [version]'22.16.0') { throw 'Node.js 22.16 or newer is required.' }
$files = @('package.json','server.ts','cli.ts','storage-report.ts','admin.ps1','release-manifest.ts','cleanup.ts','README.md','start-server.ps1','install.ps1')
foreach ($file in $files) {
    if (-not (Test-Path -LiteralPath (Join-Path $PSScriptRoot $file) -PathType Leaf)) { throw "Missing package file: $file" }
}
$target = [IO.Path]::GetFullPath($Destination)
if (Test-Path -LiteralPath $target) { throw 'Destination already exists. Choose a new directory; no installed files or backups will be overwritten.' }
$parent = Split-Path -Parent $target
if ([string]::IsNullOrWhiteSpace($parent)) { throw 'Choose a directory below a valid parent.' }
if (-not $PSCmdlet.ShouldProcess($target,'Install local zerotrust development tools')) { return }
[void][IO.Directory]::CreateDirectory($parent)
$stage = Join-Path $parent ('.zerotrust-install-' + [Guid]::NewGuid().ToString('N'))
try {
    [void][IO.Directory]::CreateDirectory($stage)
    foreach ($file in $files) {
        Copy-Item -LiteralPath (Join-Path $PSScriptRoot $file) -Destination (Join-Path $stage $file)
    }
    # Directory.Move does not overwrite an existing destination.
    [IO.Directory]::Move($stage,$target)
} finally {
    if (Test-Path -LiteralPath $stage) { Remove-Item -LiteralPath $stage -Recurse -Force }
}
Write-Host "Installed local development tools: $target"
Write-Host 'Open admin.ps1 to enrol a device, then run start-server.ps1. Stop the server before changing access.'
Write-Host 'No service, automatic startup, firewall changes, or existing data migration were performed.'
