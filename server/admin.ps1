# Read-only local Windows dashboard. No listener, credential output, or remote administration.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$form = New-Object System.Windows.Forms.Form
$form.Text = 'zerotrust | Storage dashboard'
$form.Size = New-Object System.Drawing.Size(1100,720)
$form.MinimumSize = New-Object System.Drawing.Size(850,580)
$form.Font = New-Object System.Drawing.Font('Segoe UI',10)
$form.StartPosition = 'CenterScreen'
$form.BackColor = [System.Drawing.Color]::FromArgb(20,20,22)
$form.ForeColor = [System.Drawing.Color]::White
$summary = New-Object System.Windows.Forms.Label
$title = New-Object System.Windows.Forms.Label
$title.Text = 'zerotrust   /   Storage overview'
$title.Font = New-Object System.Drawing.Font('Segoe UI',22)
$title.Location = New-Object System.Drawing.Point(20,16)
$title.AutoSize = $true
$form.Controls.Add($title)
$summary.Location = New-Object System.Drawing.Point(20,68)
$summary.Size = New-Object System.Drawing.Size(1030,100)
$summary.Anchor = 'Top,Left,Right'
$summary.BackColor = [System.Drawing.Color]::FromArgb(37,37,41)
$summary.Padding = New-Object System.Windows.Forms.Padding(14)
$summary.Text = 'Read-only storage overview. Refresh to scan local ciphertext.'
$form.Controls.Add($summary)
$refresh = New-Object System.Windows.Forms.Button
$refresh.Text = 'Refresh'
$refresh.Location = New-Object System.Drawing.Point(20,180)
$refresh.Size = New-Object System.Drawing.Size(140,36)
$refresh.ForeColor = [System.Drawing.Color]::FromArgb(35,28,58)
$refresh.BackColor = [System.Drawing.Color]::FromArgb(201,190,250)
$refresh.FlatStyle = 'Flat'
$form.Controls.Add($refresh)
$grid = New-Object System.Windows.Forms.DataGridView
$grid.Location = New-Object System.Drawing.Point(20,234)
$grid.Size = New-Object System.Drawing.Size(1030,380)
$grid.BackgroundColor = [System.Drawing.Color]::FromArgb(20,20,22)
$grid.BorderStyle = 'None'
$grid.EnableHeadersVisualStyles = $false
$grid.ColumnHeadersDefaultCellStyle.BackColor = [System.Drawing.Color]::FromArgb(48,48,53)
$grid.ColumnHeadersDefaultCellStyle.ForeColor = [System.Drawing.Color]::White
$grid.DefaultCellStyle.BackColor = [System.Drawing.Color]::FromArgb(37,37,41)
$grid.DefaultCellStyle.ForeColor = [System.Drawing.Color]::White
$grid.DefaultCellStyle.SelectionBackColor = [System.Drawing.Color]::FromArgb(75,66,105)
$grid.DefaultCellStyle.SelectionForeColor = [System.Drawing.Color]::White
$grid.RowTemplate.Height = 36
$grid.SelectionMode = 'FullRowSelect'
$grid.MultiSelect = $false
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
$notice = New-Object System.Windows.Forms.Label
$notice.Location = New-Object System.Drawing.Point(20,628)
$notice.Size = New-Object System.Drawing.Size(1030,32)
$notice.Anchor = 'Bottom,Left,Right'
$notice.ForeColor = [System.Drawing.Color]::FromArgb(190,188,199)
$notice.Text = 'Local development only. Read-only ciphertext statistics; no recovery keys or tokens.'
$form.Controls.Add($notice)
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
            [Environment]::NewLine + ('Enrolled: {0} | Retained/revoked: {1} | Last scan: {2}' -f @($report.devices | Where-Object { $_.active }).Count,@($report.devices | Where-Object { -not $_.active }).Count,(Get-Date -Format 'HH:mm:ss'))
    } catch {
        $summary.Text = 'Unable to read local storage. Verify Node.js, ZT_DATA_DIR and permissions.'
    } finally { $refresh.Enabled = $true }
}
$refresh.Add_Click({ Refresh-Storage })
$form.Add_Shown({ Refresh-Storage })
[void]$form.ShowDialog()
