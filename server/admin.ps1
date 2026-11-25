# Read-only local Windows dashboard. No listener, credential output, or remote administration.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$form = New-Object System.Windows.Forms.Form
$form.Text = 'zerotrust | local storage'
$form.Size = New-Object System.Drawing.Size(1000,600)
$form.StartPosition = 'CenterScreen'
$form.BackColor = [System.Drawing.Color]::FromArgb(20,20,20)
$form.ForeColor = [System.Drawing.Color]::White
$summary = New-Object System.Windows.Forms.Label
$summary.Location = New-Object System.Drawing.Point(20,20)
$summary.Size = New-Object System.Drawing.Size(920,75)
$summary.Text = 'Read-only storage overview. Refresh to scan local ciphertext.'
$form.Controls.Add($summary)
$refresh = New-Object System.Windows.Forms.Button
$refresh.Text = 'Refresh'
$refresh.Location = New-Object System.Drawing.Point(20,105)
$refresh.Size = New-Object System.Drawing.Size(140,36)
$refresh.ForeColor = [System.Drawing.Color]::Black
$form.Controls.Add($refresh)
$grid = New-Object System.Windows.Forms.DataGridView
$grid.Location = New-Object System.Drawing.Point(20,155)
$grid.Size = New-Object System.Drawing.Size(940,370)
$grid.Anchor = 'Top,Bottom,Left,Right'
$grid.ReadOnly = $true
$grid.AllowUserToAddRows = $false
$grid.AllowUserToDeleteRows = $false
$grid.AutoSizeColumnsMode = 'Fill'
$grid.RowHeadersVisible = $false
foreach ($header in @('Device ID','State','Objects','Trash objects','Active MiB','Trash MiB','Quota used %')) {
    [void]$grid.Columns.Add($header,$header)
}
$form.Controls.Add($grid)
function Refresh-Storage {
    $refresh.Enabled = $false
    try {
        Push-Location $scriptDir
        try {
            $json = & node --experimental-strip-types (Join-Path $scriptDir 'storage-report.ts')
            if ($LASTEXITCODE -ne 0) { throw 'Storage report failed.' }
            $report = ($json -join [Environment]::NewLine) | ConvertFrom-Json
        } finally { Pop-Location }
        $grid.Rows.Clear()
        foreach ($d in $report.devices) {
            $state = if ($d.active) { 'Enrolled' } else { 'Retained / revoked' }
            [void]$grid.Rows.Add([object[]]@($d.id,$state,$d.objects,$d.trashObjects,
                [math]::Round($d.bytes / 1MB,2),[math]::Round($d.trashBytes / 1MB,2),
                [math]::Round(100 * $d.totalBytes / $report.quotaBytes,2)))
        }
        $free = if ($null -eq $report.freeBytes) { 'Unknown' } else { '{0:N2} GiB' -f ($report.freeBytes / 1GB) }
        $summary.Text = ('Ciphertext: {0:N2} MiB | Free disk: {1} | Devices: {2} | Configured quota: {3:N0} MiB/device' -f
            ($report.totalBytes / 1MB),$free,@($report.devices).Count,($report.quotaBytes / 1MB)) +
            [Environment]::NewLine + 'Point-in-time estimates; refresh during idle periods for consistent counts. No content keys or tokens shown.'
    } catch {
        $summary.Text = 'Unable to read local storage. Verify Node.js, ZT_DATA_DIR and permissions.'
    } finally { $refresh.Enabled = $true }
}
$refresh.Add_Click({ Refresh-Storage })
$form.Add_Shown({ Refresh-Storage })
[void]$form.ShowDialog()
