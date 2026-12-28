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
$form.Size = New-Object Drawing.Size(940,720)
$form.MinimumSize = New-Object Drawing.Size(700,560)
$form.StartPosition = 'CenterScreen'
$form.BackColor = [Drawing.Color]::FromArgb(17,18,20)
$form.ForeColor = [Drawing.Color]::FromArgb(232,234,237)
$form.Font = New-Object Drawing.Font('Segoe UI',10)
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
    $b.BackColor = [Drawing.Color]::FromArgb(37,39,43)
    $b.ForeColor = $form.ForeColor
    $parent.Controls.Add($b)
    return $b
}
$start = New-Action $actions 'Start server' 115
$stop = New-Action $actions 'Stop server' 115
$add = New-Action $actions 'Enrol device' 115
$stats = New-Action $actions 'Devices / usage' 130
$dashboard = New-Action $actions 'Web dashboard' 140
$showQr = New-Action $actions 'Pairing QR' 115
$settings = New-Object Windows.Forms.FlowLayoutPanel
$settings.Dock = 'Fill'
$settings.AutoScroll = $true
$settings.WrapContents = $false
$root.Controls.Add($settings,0,2)
$httpsMode = New-Object Windows.Forms.CheckBox
$httpsMode.Text = 'HTTPS'
$httpsMode.Width = 80
$httpsMode.Checked = [bool]$env:ZT_HTTPS_CONFIG
$settings.Controls.Add($httpsMode)
$configPath = New-Object Windows.Forms.TextBox
$configPath.Width = 280
$configPath.AccessibleName = 'HTTPS configuration file path'
$configPath.Text = if ($env:ZT_HTTPS_CONFIG) { $env:ZT_HTTPS_CONFIG } else { Join-Path $PSScriptRoot 'https.local.json' }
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
$quota.Maximum = 1048576
$quota.Value = 128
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
$root.Controls.Add($dataPanel,0,6)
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
    $notice.Text = 'Scan in Android, confirm the endpoint, then Verify and pair. Start the server before confirming on Android. This QR grants reusable access until revoked; do not share screenshots. Clear output removes it from this GUI.'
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
        if (!$script:stopping) { $status.Text = 'ONLINE | ' + $eventData.endpoint }
    } elseif ($eventData.event -eq 'devices' -and $script:operation -eq 'stats') {
        $deviceList.Items.Clear()
        $quota.Value = [decimal]($eventData.quota/1048576)
        foreach($row in $eventData.devices) {
            $item = New-Object Windows.Forms.ListViewItem([string]$row.device)
            [void]$item.SubItems.Add([string]$row.objects)
            [void]$item.SubItems.Add(('{0:N2}' -f ($row.bytes/1048576)))
            [void]$item.SubItems.Add(('{0:N0}' -f ($eventData.quota/1048576)))
            [void]$deviceList.Items.Add($item)
        }
        Write-OutputLine 'Device list refreshed. These are stored enrolments, not connected-device status.'
    } elseif ($eventData.event -eq 'enrolled' -and $script:operation -eq 'add') {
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
        Write-OutputLine ('Enrolled device: ' + $eventData.device + ' for ' + $eventData.endpoint + '. Start server, then open Pairing QR.')
    }
}
function Write-OutputLine([string]$line) {
    if ($output.TextLength -gt 24000) { $output.Clear() }
    $output.AppendText($line + [Environment]::NewLine)
}
function Refresh-Controls {
    $idle = $null -eq $script:proc
    $start.Enabled = $idle
    $add.Enabled = $idle
    $stats.Enabled = $idle
    $revoke.Enabled = $idle
    $id.Enabled = $idle
    $httpsMode.Enabled = $idle
    $configPath.Enabled = $idle -and $httpsMode.Checked
    $browse.Enabled = $idle -and $httpsMode.Checked
    $pairEndpoint.Enabled = $idle
    $chooseStorage.Enabled = $idle
    $quota.Enabled = $idle
    $saveQuota.Enabled = $idle
    $showQr.Enabled = $null -ne $script:pairingImage
    $stop.Enabled = !$idle -and $script:operation -eq 'start' -and !$script:stopping -and $script:ready
    $dashboard.Enabled = !$idle -and $script:operation -eq 'start' -and $script:ready -and !$script:stopping
}
function Launch-Operation([string]$operation,[string]$deviceId = '') {
    if ($null -ne $script:proc) { return }
    if ($operation -notin @('start','add','stats','revoke','quota')) { return }
    if ($operation -eq 'revoke' -and $deviceId -cnotmatch '^[a-f0-9]{32}$') { return }
    try {
        $output.Clear()
        $info = New-Object Diagnostics.ProcessStartInfo
        $info.FileName = $node.Source
        $info.WorkingDirectory = $PSScriptRoot
        $info.Arguments = '--experimental-strip-types cli.ts ' + $operation
        if ($operation -eq 'start') { $info.Arguments += ' --gui' }
        if ($operation -eq 'revoke') { $info.Arguments += ' ' + $deviceId }
        if ($operation -eq 'stats') { $info.Arguments += ' --gui' }
        if ($operation -eq 'quota') { $info.Arguments += ' ' + [string][int]$quota.Value }
        $info.UseShellExecute = $false
        $info.CreateNoWindow = $true
        $info.RedirectStandardOutput = $true
        $info.RedirectStandardError = $true
        $info.RedirectStandardInput = $true
        $info.EnvironmentVariables['ZT_DATA_DIR'] = $storagePath.Text
        if ($httpsMode.Checked) {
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
$stats.Add_Click({ Launch-Operation 'stats' })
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
$dashboard.Add_Click({ Start-Process 'http://127.0.0.1:8788/' })
$clear.Add_Click({ $output.Clear(); Clear-Pairing; Refresh-Controls })
$timer = New-Object Windows.Forms.Timer
$timer.Interval = 100
$timer.Add_Tick({
    if (!$script:proc) { return }
    try {
        for ($i=0; $i -lt 64 -and $script:stdout -and $script:stdout.IsCompleted; $i++) {
            $line = $script:stdout.GetAwaiter().GetResult()
            if ($null -eq $line) { $script:stdout = $null; break }
            if ($line.StartsWith('{') -and $script:operation -in @('start','add','stats')) { Read-ControlEvent $line } else { Write-OutputLine $line }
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
            $status.Text = if ($code -eq 0) { 'OFFLINE | command completed' } else { 'OFFLINE | command failed' }
        }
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
        [void][Windows.Forms.MessageBox]::Show('Stop the server or wait for the current command to complete before closing.','Server active')
    }
})
$form.Add_FormClosed({ $timer.Stop(); $timer.Dispose(); $output.Clear(); Clear-Pairing })
Update-Endpoint
Refresh-Controls
$timer.Start()
[void]$form.ShowDialog()
