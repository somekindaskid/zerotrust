# Native Windows control window for the development server.
# No network listeners are created by the GUI itself.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[System.Windows.Forms.Application]::EnableVisualStyles()
$script:proc = $null
$script:stdout = $null
$script:stderr = $null
$script:operation = ''
$script:stopping = $false
$script:ready = $false
$script:pairingImage = $null
$script:pairingDevice = ''
$script:controlBusy = $false
$script:lastRefresh = [DateTime]::MinValue
$script:endpoint = ''
$script:closing = $false
$guiSettingsPath = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'zerotrust\native-settings.json'
$script:savedGui = $null
if (Test-Path -LiteralPath $guiSettingsPath) {
    try { $script:savedGui = [IO.File]::ReadAllText($guiSettingsPath) | ConvertFrom-Json } catch {}
}
$preferencesPath = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'zerotrust\storage-location.txt'
$initialStorage = Join-Path $PSScriptRoot 'storage'
if ($env:ZT_DATA_DIR) { $initialStorage = [IO.Path]::GetFullPath($env:ZT_DATA_DIR) }
elseif (Test-Path -LiteralPath $preferencesPath -PathType Leaf) {
    try {
        $savedStorage = [IO.File]::ReadAllText($preferencesPath).Trim()
        if ([IO.Path]::IsPathRooted($savedStorage)) { $initialStorage = $savedStorage }
    } catch { [void][Windows.Forms.MessageBox]::Show('Saved storage selection could not be read. Check the displayed location before starting.','Storage selection') }
}
$node = Get-Command node.exe -ErrorAction SilentlyContinue
if (!$node) {
    [void][Windows.Forms.MessageBox]::Show('Install Node.js 22.16 or newer, then reopen zerotrust.','Node.js required')
    exit 1
}
$form = New-Object Windows.Forms.Form
$form.Text = 'zerotrust | Windows server'
$form.Size = New-Object Drawing.Size(1020,760)
$form.MinimumSize = New-Object Drawing.Size(840,640)
$form.StartPosition = 'CenterScreen'
$form.BackColor = [Drawing.Color]::FromArgb(17,18,20)
$form.ForeColor = [Drawing.Color]::FromArgb(232,234,237)
$form.Font = New-Object Drawing.Font('Segoe UI',10)
$form.AutoScaleMode = 'Dpi'
$root = New-Object Windows.Forms.TableLayoutPanel
$root.Dock = 'Fill'
$root.Padding = New-Object Windows.Forms.Padding(20)
$root.ColumnCount = 1
$root.RowCount = 8
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,58)))
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,48)))
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,48)))
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,48)))
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,48)))
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,48)))
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Percent,100)))
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,42)))
$form.Controls.Add($root)
$title = New-Object Windows.Forms.Label
$title.Text = 'zerotrust'
$title.Font = New-Object Drawing.Font('Segoe UI',28,[Drawing.FontStyle]::Bold)
$title.Dock = 'Fill'
$root.Controls.Add($title,0,0)
$status = New-Object Windows.Forms.Label
$status.Text = 'OFFLINE  |  Local development'
$status.Dock = 'Fill'
$status.TextAlign = 'MiddleLeft'
$status.Font = New-Object Drawing.Font('Segoe UI',12,[Drawing.FontStyle]::Bold)
$status.ForeColor = [Drawing.Color]::FromArgb(198,184,244)
$root.Controls.Add($status,0,1)
$actions = New-Object Windows.Forms.FlowLayoutPanel
$actions.Dock = 'Fill'
$actions.WrapContents = $false
$actions.AutoScroll = $true
$root.Controls.Add($actions,0,4)
function New-Action($parent,$text,$width) {
    $b = New-Object Windows.Forms.Button
    $b.Text = $text
    $b.Size = New-Object Drawing.Size($width,36)
    $b.FlatStyle = 'Flat'
    $b.FlatAppearance.BorderColor = [Drawing.Color]::FromArgb(74,65,89)
    $b.BackColor = [Drawing.Color]::FromArgb(37,39,43)
    $b.ForeColor = $form.ForeColor
    $parent.Controls.Add($b)
    return $b
}
$start = New-Action $actions 'Start server' 115
$stop = New-Action $actions 'Stop server' 115
$add = New-Action $actions 'Enrol device' 115
$stats = New-Action $actions 'Devices / usage' 130
$dashboard = New-Action $actions 'Connection help' 140
$showQr = New-Action $actions 'Pairing QR' 115
$start.BackColor = [Drawing.Color]::FromArgb(198,184,244)
$start.ForeColor = [Drawing.Color]::FromArgb(36,27,57)
$inspectLock = New-Action $actions 'Inspect lock' 110
$recoverLock = New-Action $actions 'Recover lock' 110
$settings = New-Object Windows.Forms.FlowLayoutPanel
$settings.Dock = 'Fill'
$settings.AutoScroll = $true
$settings.WrapContents = $false
$root.Controls.Add($settings,0,2)
$httpsMode = New-Object Windows.Forms.CheckBox
$httpsMode.Text = 'HTTPS'
$httpsMode.Width = 80
$httpsMode.Checked = [bool]$env:ZT_HTTPS_CONFIG -or [bool]$script:savedGui.https
$settings.Controls.Add($httpsMode)
$configPath = New-Object Windows.Forms.TextBox
$configPath.Width = 280
$configPath.AccessibleName = 'HTTPS configuration file path'
$configPath.Text = if ($env:ZT_HTTPS_CONFIG) { $env:ZT_HTTPS_CONFIG } elseif ($script:savedGui.config) { [string]$script:savedGui.config } else { Join-Path $PSScriptRoot 'https.local.json' }
$settings.Controls.Add($configPath)
$browse = New-Action $settings 'Config...' 90
$pairEndpoint = New-Object Windows.Forms.TextBox
$pairEndpoint.Width = 260
$pairEndpoint.AccessibleName = 'Public server URL for pairing QR'
$pairEndpoint.Text = 'http://127.0.0.1:8787'
$settings.Controls.Add($pairEndpoint)
$storageRow = New-Object Windows.Forms.FlowLayoutPanel
$storageRow.Dock = 'Fill'
$storageRow.AutoScroll = $true
$storageRow.WrapContents = $false
$root.Controls.Add($storageRow,0,3)
$storageLabel = New-Object Windows.Forms.Label
$storageLabel.Text = 'Storage folder'
$storageLabel.Width = 110
$storageRow.Controls.Add($storageLabel)
$storagePath = New-Object Windows.Forms.TextBox
$storagePath.ReadOnly = $true
$storagePath.Width = 440
$storagePath.Text = $initialStorage
$storagePath.AccessibleName = 'Selected storage root for backups and device enrolment'
$storageRow.Controls.Add($storagePath)
$chooseStorage = New-Action $storageRow 'Choose folder...' 140
$devices = New-Object Windows.Forms.FlowLayoutPanel
$devices.Dock = 'Fill'
$devices.WrapContents = $false
$devices.AutoScroll = $true
$root.Controls.Add($devices,0,5)
$id = New-Object Windows.Forms.TextBox
$id.Width = 285
$id.MaxLength = 32
$id.AccessibleName = 'Device ID to revoke'
$id.BackColor = [Drawing.Color]::FromArgb(30,32,35)
$id.ForeColor = $form.ForeColor
$devices.Controls.Add($id)
$revoke = New-Action $devices 'Revoke device ID' 155
$clear = New-Action $devices 'Clear output' 115
$quota = New-Object Windows.Forms.NumericUpDown
$quota.Minimum = 9
$quota.Maximum = 16777216
$quota.Value = 51200
$quota.Width = 100
$quota.AccessibleName = 'Quota per device in MiB'
$devices.Controls.Add($quota)
$saveQuota = New-Action $devices 'Set MiB quota' 130
$output = New-Object Windows.Forms.TextBox
$output.Dock = 'Fill'
$output.Multiline = $true
$output.ReadOnly = $true
$output.ScrollBars = 'Both'
$output.WordWrap = $false
$output.BackColor = [Drawing.Color]::FromArgb(26,28,31)
$output.ForeColor = $form.ForeColor
$output.Font = New-Object Drawing.Font('Consolas',10)
$root.Controls.Add($output,0,6)
$deviceList = New-Object Windows.Forms.ListView
$deviceList.View = 'Details'
$deviceList.FullRowSelect = $true
$deviceList.Height = 130
$deviceList.Dock = 'Bottom'
[void]$deviceList.Columns.Add('Enrolled device (not live status)',300)
[void]$deviceList.Columns.Add('Objects',75)
[void]$deviceList.Columns.Add('Stored MiB',110)
[void]$deviceList.Columns.Add('Quota MiB',110)
$root.Controls.Remove($output)
$dataPanel = New-Object Windows.Forms.Panel
$dataPanel.Dock = 'Fill'
$dataPanel.Controls.Add($output)
$dataPanel.Controls.Add($deviceList)
$root.Controls.Add($output,0,6)
$deviceWindow = New-Object Windows.Forms.Form
$deviceWindow.Text = 'zerotrust | Devices and storage'
$deviceWindow.Size = New-Object Drawing.Size(960,650)
$deviceWindow.MinimumSize = New-Object Drawing.Size(820,550)
$deviceWindow.StartPosition = 'CenterParent'
$deviceWindow.BackColor = $form.BackColor
$deviceWindow.ForeColor = $form.ForeColor
$deviceWindow.Font = $form.Font
$deviceRoot = New-Object Windows.Forms.TableLayoutPanel
$deviceRoot.Dock = 'Fill'
$deviceRoot.Padding = New-Object Windows.Forms.Padding(18)
$deviceRoot.ColumnCount = 1
$deviceRoot.RowCount = 5
[void]$deviceRoot.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,58)))
[void]$deviceRoot.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Percent,100)))
[void]$deviceRoot.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,60)))
[void]$deviceRoot.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,60)))
[void]$deviceRoot.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,60)))
$deviceWindow.Controls.Add($deviceRoot)
$deviceHint = New-Object Windows.Forms.Label
$deviceHint.Dock = 'Fill'
$deviceHint.Text = 'Select a device to edit its name/quota, revoke or delete it. Live refresh works while the server runs. Last request is activity, not a persistent connection. Revoked backups stay until explicitly deleted.'
$deviceRoot.Controls.Add($deviceHint,0,0)
$deviceList.Dock = 'Fill'
$deviceList.Columns.Clear()
[void]$deviceList.Columns.Add('Device ID',270)
[void]$deviceList.Columns.Add('Name',130)
[void]$deviceList.Columns.Add('Access',90)
[void]$deviceList.Columns.Add('Objects',65)
[void]$deviceList.Columns.Add('Stored MiB',95)
[void]$deviceList.Columns.Add('Quota MiB',95)
[void]$deviceList.Columns.Add('Last authenticated request (UTC)',190)
[void]$deviceList.Columns.Add('Active requests',100)
$deviceList.BackColor = [Drawing.Color]::FromArgb(27,25,32)
$deviceList.ForeColor = $form.ForeColor
$deviceList.GridLines = $false
$deviceList.HideSelection = $false
$deviceRoot.Controls.Add($deviceList,0,1)
$root.Controls.Remove($devices)
$deviceRoot.Controls.Add($devices,0,3)
$deviceSettings = New-Object Windows.Forms.FlowLayoutPanel
$deviceSettings.Dock = 'Fill'
$deviceSettings.AutoScroll = $true
$deviceSettings.WrapContents = $false
$deviceRoot.Controls.Add($deviceSettings,0,2)
$deviceLabel = New-Object Windows.Forms.TextBox
$deviceLabel.Width = 200
$deviceLabel.MaxLength = 80
$deviceLabel.AccessibleName = 'Selected device display name'
$deviceSettings.Controls.Add($deviceLabel)
$deviceQuota = New-Object Windows.Forms.NumericUpDown
$deviceQuota.Minimum = 9
$deviceQuota.Maximum = 16777216
$deviceQuota.Value = 51200
$deviceQuota.Width = 120
$deviceQuota.AccessibleName = 'Selected device quota in MiB'
$deviceSettings.Controls.Add($deviceQuota)
$applyDevice = New-Action $deviceSettings 'Save name / MiB quota' 195
$deleteDevice = New-Action $deviceSettings 'Delete device & data' 180
$deviceBottom = New-Object Windows.Forms.FlowLayoutPanel
$deviceBottom.Dock = 'Fill'
$deviceRoot.Controls.Add($deviceBottom,0,4)
$refreshDevices = New-Action $deviceBottom 'Refresh devices' 150
$closeDevices = New-Action $deviceBottom 'Close' 100
$closeDevices.Add_Click({ $deviceWindow.Hide() })
$refreshDevices.Add_Click({ Launch-Operation 'stats' })
$deviceWindow.Add_FormClosing({ param($sender,$eventArgs) if (!$form.IsDisposed) { $eventArgs.Cancel = $true; $deviceWindow.Hide() } })
$deviceList.Add_SelectedIndexChanged({
    if ($deviceList.SelectedItems.Count -gt 0) {
        $row = $deviceList.SelectedItems[0].Tag
        $deviceLabel.Text = [string]$row.label
        $deviceQuota.Value = [decimal]($row.quota/1048576)
    }
})
$root.RowStyles[5].Height = 0
$deviceList.Add_SelectedIndexChanged({ if($deviceList.SelectedItems.Count -gt 0) { $id.Text = $deviceList.SelectedItems[0].Text } })
$footer = New-Object Windows.Forms.Label
$footer.Dock = 'Fill'
$footer.Text = 'PRIVATE LOCAL CONSOLE - may contain credentials. Do not share screenshots. Synthetic data only.'
$footer.TextAlign = 'MiddleLeft'
$root.Controls.Add($footer,0,7)
function Clear-Pairing {
    if ($script:pairingImage) { $script:pairingImage.Dispose(); $script:pairingImage = $null }
    $script:pairingDevice = ''
}
function Show-Pairing {
    if (!$script:pairingImage) { return }
    $dialog = New-Object Windows.Forms.Form
    $dialog.Text = 'Private device pairing - ' + $script:pairingDevice
    $dialog.Size = New-Object Drawing.Size(560,640)
    $dialog.StartPosition = 'CenterParent'
    $picture = New-Object Windows.Forms.PictureBox
    $picture.Dock = 'Fill'
    $picture.SizeMode = 'Zoom'
    $picture.BackColor = [Drawing.Color]::White
    $picture.Image = $script:pairingImage
    $notice = New-Object Windows.Forms.Label
    $notice.Dock = 'Bottom'
    $notice.Height = 90
    $notice.Text = 'Scan in Android, confirm the endpoint, then Verify and pair. When ONLINE, new enrolments work immediately. This QR grants reusable access until revoked; do not share screenshots. Clear output removes it from this GUI.'
    $dialog.Controls.Add($picture)
    $dialog.Controls.Add($notice)
    [void]$dialog.ShowDialog($form)
    $picture.Image = $null
    $dialog.Dispose()
}
function Read-ControlEvent([string]$line) {
    $eventData = $line | ConvertFrom-Json
    if ($eventData.event -eq 'ready' -and $script:operation -eq 'start') {
        $script:ready = $true
        $script:endpoint = [string]$eventData.endpoint
        if (!$script:stopping) { $status.Text = 'ONLINE | ' + $eventData.endpoint }
    } elseif ($eventData.event -eq 'devices') {
        $script:controlBusy = $false
        $selectedDevice = $id.Text
        $deviceList.BeginUpdate()
        $deviceList.Items.Clear()
        $quota.Value = [decimal]($eventData.quota/1048576)
        foreach($row in $eventData.devices) {
            $item = New-Object Windows.Forms.ListViewItem([string]$row.device)
            $item.Tag = $row
            [void]$item.SubItems.Add([string]$row.label)
            [void]$item.SubItems.Add($(if ($row.enrolled) { 'Enrolled' } else { 'Revoked' }))
            [void]$item.SubItems.Add([string]$row.objects)
            [void]$item.SubItems.Add(('{0:N2}' -f ($row.bytes/1048576)))
            [void]$item.SubItems.Add(('{0:N0}' -f ($row.quota/1048576)))
            [void]$item.SubItems.Add($(if ($row.lastSeen) { [string]$row.lastSeen } else { 'Not observed this run' }))
            [void]$item.SubItems.Add([string]([int]$row.activeRequests))
            [void]$deviceList.Items.Add($item)
            if ($item.Text -eq $selectedDevice) { $item.Selected = $true }
        }
        $deviceList.EndUpdate()
    } elseif ($eventData.event -eq 'lock') {
        Write-OutputLine ('Operator lock: ' + $eventData.state + $(if ($eventData.pid) { ' | PID ' + $eventData.pid } else { '' }))
        Write-OutputLine 'Active/unknown: close the other operator normally. Stale: Recover lock verifies the owner exited before removing only the lock file.'
    } elseif ($eventData.event -eq 'updated' -or $eventData.event -eq 'control-error') {
        $script:controlBusy = $false
        if ($eventData.deleted) {
            if ($script:pairingDevice -eq [string]$eventData.device) { Clear-Pairing }
            $id.Text = ''; $deviceLabel.Text = ''; $deviceQuota.Value = $quota.Value
            foreach ($item in @($deviceList.Items)) { if ($item.Text -eq [string]$eventData.device) { $deviceList.Items.Remove($item) } }
            $output.Clear()
        }
        Write-OutputLine ([string]$eventData.message)
        if ($script:ready) { Send-LiveCommand @{action='stats'} }
    } elseif ($eventData.event -eq 'enrolled') {
        $script:controlBusy = $false
        $size = [int]$eventData.qr.size
        if ($size -lt 21 -or $size -gt 177 -or $eventData.qr.data.Count -ne ($size*$size)) { throw 'Invalid pairing matrix' }
        Clear-Pairing
        $scale = 6
        $dimension = ($size+8)*$scale
        $bitmap = [Drawing.Bitmap]::new($dimension,$dimension)
        $graphics = [Drawing.Graphics]::FromImage($bitmap)
        try {
            $graphics.Clear([Drawing.Color]::White)
            for ($y=0; $y -lt $size; $y++) {
                for ($x=0; $x -lt $size; $x++) {
                    if ($eventData.qr.data[$y*$size+$x] -eq 1) { $graphics.FillRectangle([Drawing.Brushes]::Black,($x+4)*$scale,($y+4)*$scale,$scale,$scale) }
                }
            }
        } finally { $graphics.Dispose() }
        $script:pairingImage = $bitmap
        $script:pairingDevice = [string]$eventData.device
        Write-OutputLine ('Enrolled device: ' + $eventData.device + ' for ' + $eventData.endpoint + '. Open Pairing QR and scan on Android. Server access is effective immediately when running.')
        if ($script:ready) { Send-LiveCommand @{action='stats'} }
    }
}
function Write-OutputLine([string]$line) {
    if ($output.TextLength -gt 24000) { $output.Clear() }
    $output.AppendText($line + [Environment]::NewLine)
}
function Refresh-Controls {
    $idle = $null -eq $script:proc
    $live = !$idle -and $script:operation -eq 'start' -and $script:ready -and !$script:stopping
    $manage = ($idle -or $live) -and !$script:controlBusy
    $start.Enabled = $idle
    $add.Enabled = $manage
    $stats.Enabled = $true
    $revoke.Enabled = $manage
    $id.Enabled = $manage
    $httpsMode.Enabled = $idle
    $configPath.Enabled = $idle -and $httpsMode.Checked
    $browse.Enabled = $idle -and $httpsMode.Checked
    $pairEndpoint.Enabled = $idle
    $chooseStorage.Enabled = $idle
    $quota.Enabled = $manage
    $saveQuota.Enabled = $manage
    $deviceLabel.Enabled = $manage
    $deviceQuota.Enabled = $manage
    $applyDevice.Enabled = $manage -and $deviceList.SelectedItems.Count -gt 0
    $deleteDevice.Enabled = $manage -and $deviceList.SelectedItems.Count -gt 0
    $refreshDevices.Enabled = $manage
    $inspectLock.Enabled = $idle
    $recoverLock.Enabled = $idle
    $showQr.Enabled = $null -ne $script:pairingImage
    $stop.Enabled = !$idle -and $script:operation -eq 'start' -and !$script:stopping -and $script:ready
    $dashboard.Enabled = $true
}
function Send-LiveCommand($request) {
    if (!$script:proc -or !$script:ready -or $script:stopping -or $script:controlBusy) { return }
    try {
        $script:controlBusy = $true
        $script:proc.StandardInput.WriteLine(($request | ConvertTo-Json -Compress))
        $script:proc.StandardInput.Flush()
        $script:lastRefresh = [DateTime]::UtcNow
    } catch { $script:controlBusy = $false; Write-OutputLine 'Control request failed. Check whether the server process exited.' }
    Refresh-Controls
}
function Launch-Operation([string]$operation,[string]$deviceId = '') {
    if ($null -ne $script:proc) {
        if (!$script:ready -or $script:stopping) { return }
        $request = @{action=$operation}
        if ($operation -eq 'add') { Clear-Pairing; $request.endpoint=$script:endpoint }
        if ($operation -in @('revoke','delete-device','device-settings')) { $request.device=$deviceId }
        if ($operation -eq 'delete-device') { $request.confirm=$deviceId }
        if ($operation -eq 'device-settings') { $request.label=$deviceLabel.Text.Trim();$request.mib=[int]$deviceQuota.Value }
        if ($operation -eq 'quota') { $request.mib=[int]$quota.Value }
        if ($operation -in @('add','stats','revoke','delete-device','device-settings','quota')) { Send-LiveCommand $request }
        return
    }
    if ($operation -notin @('start','add','stats','revoke','quota','device-settings','delete-device','lock-status','recover-lock')) { return }
    if ($operation -in @('revoke','device-settings','delete-device') -and $deviceId -cnotmatch '^[a-f0-9]{32}$') { return }
    try {
        $output.Clear()
        $info = New-Object Diagnostics.ProcessStartInfo
        $info.FileName = $node.Source
        $info.WorkingDirectory = $PSScriptRoot
        $info.Arguments = '--experimental-strip-types cli.ts ' + $operation
        if ($operation -eq 'start') { $info.Arguments += ' --gui' }
        if ($operation -in @('revoke','delete-device')) { $info.Arguments += ' ' + $deviceId }
        if ($operation -eq 'delete-device') { $info.EnvironmentVariables['ZT_DELETE_CONFIRM'] = $deviceId }
        if ($operation -eq 'device-settings') {
            $info.Arguments += ' ' + $deviceId + ' ' + [string][int]$deviceQuota.Value
            $info.EnvironmentVariables['ZT_DEVICE_LABEL'] = $deviceLabel.Text.Trim()
        }
        if ($operation -eq 'stats') { $info.Arguments += ' --gui' }
        if ($operation -eq 'quota') { $info.Arguments += ' ' + [string][int]$quota.Value }
        $info.UseShellExecute = $false
        $info.CreateNoWindow = $true
        $info.RedirectStandardOutput = $true
        $info.RedirectStandardError = $true
        $info.RedirectStandardInput = $true
        $info.EnvironmentVariables['ZT_DATA_DIR'] = $storagePath.Text
        if ($httpsMode.Checked -and $operation -eq 'start') {
            if (!(Test-Path -LiteralPath $configPath.Text -PathType Leaf)) { throw 'Select an existing HTTPS JSON configuration' }
            $info.EnvironmentVariables['ZT_HTTPS_CONFIG'] = [IO.Path]::GetFullPath($configPath.Text)
        } else { [void]$info.EnvironmentVariables.Remove('ZT_HTTPS_CONFIG') }
        if ($operation -eq 'add') {
            Clear-Pairing
            $info.Arguments += ' --gui'
            $info.EnvironmentVariables['ZT_PAIR_ENDPOINT'] = $pairEndpoint.Text.Trim()
        }
        $p = New-Object Diagnostics.Process
        $p.StartInfo = $info
        if ($operation -eq 'start') {
            [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($guiSettingsPath))
            [IO.File]::WriteAllText($guiSettingsPath,(@{https=$httpsMode.Checked;config=$configPath.Text} | ConvertTo-Json))
        }
        if (!$p.Start()) { throw 'Unable to launch Node.js' }
        $script:proc = $p
        $script:operation = $operation
        $script:ready = $false
        $script:stopping = $false
        $script:stdout = $p.StandardOutput.ReadLineAsync()
        $script:stderr = $p.StandardError.ReadLineAsync()
        $status.Text = 'WORKING | ' + $operation
    } catch {
        Write-OutputLine 'Unable to launch. Check Node.js, HTTPS config path and server files.'
    }
    Refresh-Controls
}
$start.Add_Click({ Launch-Operation 'start' })
$saveQuota.Add_Click({
    if([Windows.Forms.MessageBox]::Show('Set this storage root quota per device? Existing objects will not be deleted. Lowering below usage blocks new uploads until space is available.','Storage quota','YesNo','Question') -eq 'Yes') { Launch-Operation 'quota' }
})
$chooseStorage.Add_Click({
    if ($script:proc) { return }
    $picker = New-Object Windows.Forms.FolderBrowserDialog
    $picker.Description = 'Choose a private zerotrust storage root. Existing data is not moved.'
    $picker.SelectedPath = $storagePath.Text
    try {
        if ($picker.ShowDialog($form) -ne 'OK') { return }
        $chosen = [IO.Path]::GetFullPath($picker.SelectedPath)
        if ($chosen -eq $storagePath.Text) { return }
        $message = 'Use this storage root?' + [Environment]::NewLine + $chosen + [Environment]::NewLine + 'No files will be moved or deleted. Device enrolments and backups belong to each storage root. An empty root needs new enrolment. To move existing backups, stop all server instances and copy the COMPLETE old storage folder contents into the new root first.'
        if ([Windows.Forms.MessageBox]::Show($message,'Change storage location','YesNo','Question') -ne 'Yes') { return }
        $parent = [IO.Path]::GetDirectoryName($preferencesPath)
        [void][IO.Directory]::CreateDirectory($parent)
        [IO.File]::WriteAllText($preferencesPath,$chosen)
        Clear-Pairing
        $deviceList.Items.Clear()
        $storagePath.Text = $chosen
        $output.Clear()
        $status.Text = 'OFFLINE | Storage location selected'
        Write-OutputLine 'Storage selection saved. Existing backups were not moved. Enrolment, stats, revocation and server startup will use this root.'
        Refresh-Controls
    } catch {
        [void][Windows.Forms.MessageBox]::Show('Unable to save storage selection. Previous storage location remains selected.','Storage selection failed')
    } finally { $picker.Dispose() }
})
$showQr.Add_Click({ Show-Pairing })
$browse.Add_Click({
    $picker = New-Object Windows.Forms.OpenFileDialog
    $picker.Filter = 'HTTPS JSON (*.json)|*.json'
    if ($picker.ShowDialog() -eq 'OK') { $configPath.Text = $picker.FileName }
    $picker.Dispose()
})
function Update-Endpoint {
    if ($httpsMode.Checked) {
        try {
            $cfg = Get-Content -LiteralPath $configPath.Text -Raw | ConvertFrom-Json
            $pairEndpoint.Text = 'https://' + $cfg.identity + $(if ($cfg.port -eq 443) { '' } else { ':' + $cfg.port })
        } catch { $status.Text = 'Select a valid HTTPS configuration before starting.' }
    } else { $pairEndpoint.Text = 'http://127.0.0.1:8787' }
    Refresh-Controls
}
$httpsMode.Add_CheckedChanged({ Update-Endpoint })
$configPath.Add_TextChanged({ if ($httpsMode.Checked) { Update-Endpoint } })
$add.Add_Click({ Launch-Operation 'add' })
$stats.Add_Click({
    $deviceWindow.Show($form)
    $deviceWindow.BringToFront()
    Launch-Operation 'stats'
})
$applyDevice.Add_Click({
    if ($deviceList.SelectedItems.Count -eq 0) { return }
    if (!$deviceList.SelectedItems[0].Tag.enrolled) { [void][Windows.Forms.MessageBox]::Show('This device is revoked. Enrol a new device to grant access.'); return }
    Launch-Operation 'device-settings' $id.Text.Trim()
})
$deleteDevice.Add_Click({
    if ($deviceList.SelectedItems.Count -eq 0) { return }
    $selectedId = $id.Text.Trim()
    $confirmWindow = New-Object Windows.Forms.Form
    $confirmWindow.Text = 'Permanently delete selected device'
    $confirmWindow.Size = New-Object Drawing.Size(620,245)
    $confirmWindow.StartPosition = 'CenterParent'
    $message = New-Object Windows.Forms.Label
    $message.Dock = 'Top'; $message.Height = 90
    $message.Text = 'This revokes access and permanently deletes ALL backups and unfinished uploads for:' + [Environment]::NewLine + $selectedId + [Environment]::NewLine + 'No undo. Type the full device ID below.'
    $entry = New-Object Windows.Forms.TextBox
    $entry.Dock = 'Top'; $entry.MaxLength = 32
    $accept = New-Object Windows.Forms.Button
    $accept.Text = 'Permanently delete'; $accept.Dock = 'Bottom'; $accept.Height = 40
    $accept.Add_Click({ if ($entry.Text -ceq $selectedId) { $confirmWindow.DialogResult = 'OK'; $confirmWindow.Close() } })
    $confirmWindow.Controls.Add($entry); $confirmWindow.Controls.Add($message); $confirmWindow.Controls.Add($accept)
    if ($confirmWindow.ShowDialog($deviceWindow) -eq 'OK') { Launch-Operation 'delete-device' $selectedId }
    $confirmWindow.Dispose()
})
$inspectLock.Add_Click({ Launch-Operation 'lock-status' })
$recoverLock.Add_Click({
    if ([Windows.Forms.MessageBox]::Show('Verify the recorded process has exited and remove its stale lock only? Active or unverifiable owners will be refused. No backup data is removed.','Recover stale operator lock','YesNo','Question') -eq 'Yes') { Launch-Operation 'recover-lock' }
})
$revoke.Add_Click({
    $value = $id.Text.Trim()
    if ($value -cnotmatch '^[a-f0-9]{32}$') {
        [void][Windows.Forms.MessageBox]::Show('Enter a valid 32-character device ID.','Invalid device ID')
        return
    }
    if ([Windows.Forms.MessageBox]::Show('Revoke this device? Existing ciphertext is retained.','Confirm revocation','YesNo','Warning') -eq 'Yes') {
        Launch-Operation 'revoke' $value
    }
})
$stop.Add_Click({
    if ($script:proc -and !$script:proc.HasExited -and $script:operation -eq 'start') {
        try {
            $script:proc.StandardInput.WriteLine('stop')
            $script:proc.StandardInput.Flush()
            $script:stopping = $true
            $status.Text = 'STOPPING | waiting for active requests'
        } catch { Write-OutputLine 'Stop request failed; check the local process.' }
        Refresh-Controls
    }
})
$dashboard.Add_Click({
    [void][Windows.Forms.MessageBox]::Show('Cloudflare 522 means the origin did not respond in time. First check ONLINE shows HTTPS, not local HTTP. Only forward TCP443 to the router-facing Windows LAN address. Allow inbound TCP443 in Windows Firewall. Confirm public WAN/CGNAT and Cloudflare A record. Strict TLS alone does not start the server. Another operator/port conflict prevents this instance starting. Native mode no longer needs port8788. Inspect lock to identify an existing operator; never kill arbitrary Node processes or delete a live lock.','HTTPS / 522 troubleshooting')
})
$clear.Add_Click({ $output.Clear(); Clear-Pairing; Refresh-Controls })
$timer = New-Object Windows.Forms.Timer
$timer.Interval = 100
$timer.Add_Tick({
    if (!$script:proc) { return }
    try {
        for ($i=0; $i -lt 64 -and $script:stdout -and $script:stdout.IsCompleted; $i++) {
            $line = $script:stdout.GetAwaiter().GetResult()
            if ($null -eq $line) { $script:stdout = $null; break }
            if ($line.StartsWith('{') -and $script:operation -in @('start','add','stats','lock-status','delete-device')) { Read-ControlEvent $line } else { Write-OutputLine $line }
            $script:stdout = $script:proc.StandardOutput.ReadLineAsync()
        }
        for ($i=0; $i -lt 64 -and $script:stderr -and $script:stderr.IsCompleted; $i++) {
            $line = $script:stderr.GetAwaiter().GetResult()
            if ($null -eq $line) { $script:stderr = $null; break }
            Write-OutputLine $line
            $script:stderr = $script:proc.StandardError.ReadLineAsync()
        }
        if ($script:proc.HasExited -and !$script:stdout -and !$script:stderr) {
            $code = $script:proc.ExitCode
            $script:proc.Dispose()
            $script:proc = $null
            $script:ready = $false
            $script:controlBusy = $false
            $status.Text = if ($code -eq 0) { 'OFFLINE | command completed' } else { 'OFFLINE | command failed' }
            if ($script:closing) { $form.Close() }
        }
        if ($script:ready -and !$script:stopping -and !$script:controlBusy -and $deviceWindow.Visible -and ([DateTime]::UtcNow-$script:lastRefresh).TotalSeconds -ge 5) { Send-LiveCommand @{action='stats'} }
        Refresh-Controls
    } catch {
        $timer.Stop()
        $status.Text = 'CONTROL ERROR | close input and inspect the local server'
        try { $script:proc.StandardInput.Close() } catch {}
        Write-OutputLine 'The process monitor encountered an error. No lock was removed.'
        Refresh-Controls
    }
})
$form.Add_FormClosing({
    param($sender,$eventArgs)
    if ($script:proc -and !$script:proc.HasExited) {
        $eventArgs.Cancel = $true
        if ($script:operation -eq 'start' -and !$script:stopping) {
            if ([Windows.Forms.MessageBox]::Show('Stop the backup server safely and close zerotrust? Active requests will finish first.','Close server','YesNo','Question') -eq 'Yes') {
                $script:closing = $true
                $script:stopping = $true
                $script:proc.StandardInput.WriteLine('stop')
                $script:proc.StandardInput.Flush()
                $status.Text = 'STOPPING | draining requests before exit'
                Refresh-Controls
            }
        } elseif ($script:operation -ne 'start') { [void][Windows.Forms.MessageBox]::Show('Wait for the current local command to finish.','Command active') }
    }
})
$form.Add_FormClosed({ $timer.Stop(); $timer.Dispose(); $output.Clear(); Clear-Pairing; $deviceWindow.Dispose() })
Update-Endpoint
foreach ($button in @($start,$stop,$add,$stats,$showQr,$dashboard,$inspectLock,$recoverLock)) {
    $button.AutoSize = $true
    $button.Padding = New-Object Windows.Forms.Padding(12,4,12,4)
    $button.MinimumSize = New-Object Drawing.Size(105,40)
}
$actions.WrapContents = $true
$root.RowStyles[4].Height = 100
$root.RowStyles[2].Height = 65
$root.RowStyles[3].Height = 58
$root.Padding = New-Object Windows.Forms.Padding(24)
$footer.Text = 'Native control only | Live device management | Storage / HTTPS changes require Stop | Private pairing QR contains access credentials'
$deviceWindow.Size = New-Object Drawing.Size(1150,720)
$deviceRoot.Padding = New-Object Windows.Forms.Padding(24)
$deviceSettings.WrapContents = $true
$deviceRoot.RowStyles[2].Height = 100
$devices.WrapContents = $true
$deviceRoot.RowStyles[3].Height = 100
$deviceList.Add_SelectedIndexChanged({ Refresh-Controls })
Refresh-Controls
$timer.Start()
[void]$form.ShowDialog()
