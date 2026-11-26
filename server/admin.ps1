# Local Windows operator dashboard. No network listener or remote administration.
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
$summary.Text = 'Storage overview. Stop the server before changing device access.'
$form.Controls.Add($summary)
$refresh = New-Object System.Windows.Forms.Button
$refresh.Text = 'Refresh'
$refresh.Location = New-Object System.Drawing.Point(20,180)
$refresh.Size = New-Object System.Drawing.Size(140,36)
$refresh.ForeColor = [System.Drawing.Color]::FromArgb(35,28,58)
$refresh.BackColor = [System.Drawing.Color]::FromArgb(201,190,250)
$refresh.FlatStyle = 'Flat'
$form.Controls.Add($refresh)
function New-OperatorButton([string]$Text,[int]$X,[int]$Width) {
    $button = New-Object System.Windows.Forms.Button
    $button.Text = $Text
    $button.Location = New-Object System.Drawing.Point($X,180)
    $button.Size = New-Object System.Drawing.Size($Width,36)
    $button.ForeColor = [System.Drawing.Color]::White
    $button.BackColor = [System.Drawing.Color]::FromArgb(48,48,53)
    $button.FlatStyle = 'Flat'
    $form.Controls.Add($button)
    return $button
}
$enrol = New-OperatorButton 'Add device' 174 140
$rotate = New-OperatorButton 'Rotate token' 328 140
$revoke = New-OperatorButton 'Revoke access' 482 140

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
$notice.Text = 'Local development only. Access changes require the server to be stopped. No content keys.'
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
function Selected-ActiveDevice {
    if ($grid.SelectedRows.Count -ne 1) { return $null }
    $row = $grid.SelectedRows[0]
    if ([string]$row.Cells[1].Value -ne 'Enrolled') { return $null }
    $id = [string]$row.Cells[0].Value
    if ($id -notmatch '^[a-f0-9]{32}
$form.Add_Shown({ Refresh-Storage })
[void]$form.ShowDialog()
) { return $null }
    return $id
}
function Invoke-DeviceChange([string]$Operation) {
    if ($Operation -notin @('add','rotate','revoke')) { return }
    $id = $null
    if ($Operation -ne 'add') {
        $id = Selected-ActiveDevice
        if (-not $id) {
            [void][System.Windows.Forms.MessageBox]::Show($form,'Select an enrolled device first.','zerotrust')
            return
        }
    }
    $description = switch ($Operation) {
        'add' { 'Create a new development device and display its one-time access token?' }
        'rotate' { "Invalidate the previous access token for $id and issue a new one? The content key is unchanged." }
        'revoke' { "Revoke access for $id? Stored ciphertext will be retained. This does not erase copies or reset recovery keys." }
    }
    $confirm = [System.Windows.Forms.MessageBox]::Show($form,($description + [Environment]::NewLine + 'Stop the backup server before continuing.'),'Confirm local device change','YesNo','Warning')
    if ($confirm -ne [System.Windows.Forms.DialogResult]::Yes) { return }
    foreach ($control in @($refresh,$enrol,$rotate,$revoke)) { $control.Enabled=$false }
    $output=$null
    try {
        Push-Location $scriptDir
        try {
            # The CLI acquires its existing exclusive operator lock. Never remove it here.
            $cli = Join-Path $scriptDir 'cli.ts'
            if ($Operation -eq 'add') { $output = & node --experimental-strip-types $cli add 2>$null }
            else { $output = & node --experimental-strip-types $cli $Operation $id 2>$null }
            if ($LASTEXITCODE -ne 0) { throw 'Device operation failed.' }
        } finally { Pop-Location }
        if ($Operation -eq 'revoke') {
            [void][System.Windows.Forms.MessageBox]::Show($form,'Access revoked. Ciphertext retained.','zerotrust')
        } else {
            # Display only to the local operator; do not write credentials to logs, disk or clipboard.
            $value = $output -join [Environment]::NewLine
            $dialog = New-Object System.Windows.Forms.Form
            $dialog.Text = 'One-time device credentials'
            $dialog.Size = New-Object System.Drawing.Size(650,260)
            $dialog.StartPosition = 'CenterParent'
            $dialog.BackColor = $form.BackColor
            $dialog.ForeColor = $form.ForeColor
            $dialog.Font = $form.Font
            $box = New-Object System.Windows.Forms.TextBox
            $box.Multiline = $true
            $box.ReadOnly = $true
            $box.Dock = 'Fill'
            $box.Text = "Keep these private. Enter them only on your own authorized test device." + [Environment]::NewLine + [Environment]::NewLine + $value
            $dialog.Controls.Add($box)
            try { [void]$dialog.ShowDialog($form) }
            finally { $box.Clear(); $dialog.Dispose(); $value=$null }
        }
    } catch {
        [void][System.Windows.Forms.MessageBox]::Show($form,'Device change failed. Verify that the server is stopped, Node.js is installed, and the storage directory is accessible. Do not remove a live operator lock.','zerotrust')
    } finally {
        $output=$null
        foreach ($control in @($refresh,$enrol,$rotate,$revoke)) { $control.Enabled=$true }
        Refresh-Storage
    }
}
$enrol.Add_Click({ Invoke-DeviceChange 'add' })
$rotate.Add_Click({ Invoke-DeviceChange 'rotate' })
$revoke.Add_Click({ Invoke-DeviceChange 'revoke' })
$refresh.Add_Click({ Refresh-Storage })
$form.Add_Shown({ Refresh-Storage })
[void]$form.ShowDialog()
