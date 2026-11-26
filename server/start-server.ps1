# Start the local development API using the installed directory as its working directory.
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    & node --experimental-strip-types (Join-Path $PSScriptRoot 'cli.ts') start
    if ($LASTEXITCODE -ne 0) { throw 'Server exited with an error. Check the local console.' }
} finally { Pop-Location }
