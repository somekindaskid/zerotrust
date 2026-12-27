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
$root.RowCount = 6
$root.RowStyles.Add((New-Object Windows.Forms.RowStyle([Windows.Forms.SizeType]::Absolute,58)))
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
$root.Controls.Add($actions,0,2)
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
$stats = New-Action $actions 'Storage stats' 115
$dashboard = New-Action $actions 'Web dashboard' 140
$devices = New-Object Windows.Forms.FlowLayoutPanel
$devices.Dock = 'Fill'
$devices.WrapContents = $false
$devices.AutoScroll = $true
$root.Controls.Add($devices,0,3)
$id = New-Object Windows.Forms.TextBox
$id.Width = 285
$id.MaxLength = 32
$id.AccessibleName = 'Device ID to revoke'
$id.BackColor = [Drawing.Color]::FromArgb(30,32,35)
$id.ForeColor = $form.ForeColor
$devices.Controls.Add($id)
$revoke = New-Action $devices 'Revoke device ID' 155
$clear = New-Action $devices 'Clear output' 115
$output = New-Object Windows.Forms.TextBox
$output.Dock = 'Fill'
$output.Multiline = $true
$output.ReadOnly = $true
$output.ScrollBars = 'Both'
$output.WordWrap = $false
$output.BackColor = [Drawing.Color]::FromArgb(26,28,31)
$output.ForeColor = $form.ForeColor
$output.Font = New-Object Drawing.Font('Consolas',10)
$root.Controls.Add($output,0,4)
$footer = New-Object Windows.Forms.Label
$footer.Dock = 'Fill'
$footer.Text = 'PRIVATE LOCAL CONSOLE - may contain credentials. Do not share screenshots. Synthetic data only.'
$footer.TextAlign = 'MiddleLeft'
$root.Controls.Add($footer,0,5)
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
    $stop.Enabled = !$idle -and $script:operation -eq 'start' -and !$script:stopping -and $script:ready
    $dashboard.Enabled = !$idle -and $script:operation -eq 'start' -and $script:ready -and !$script:stopping
}
function Launch-Operation([string]$operation,[string]$deviceId = '') {
    if ($null -ne $script:proc) { return }
    if ($operation -notin @('start','add','stats','revoke')) { return }
    if ($operation -eq 'revoke' -and $deviceId -cnotmatch '^[a-f0-9]{32}$') { return }
    try {
        $output.Clear()
        $info = New-Object Diagnostics.ProcessStartInfo
        $info.FileName = $node.Source
        $info.WorkingDirectory = $PSScriptRoot
        $info.Arguments = '--experimental-strip-types cli.ts ' + $operation
        if ($operation -eq 'start') { $info.Arguments += ' --gui' }
        if ($operation -eq 'revoke') { $info.Arguments += ' ' + $deviceId }
        $info.UseShellExecute = $false
        $info.CreateNoWindow = $true
        $info.RedirectStandardOutput = $true
        $info.RedirectStandardError = $true
        $info.RedirectStandardInput = $true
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
        Write-OutputLine 'Unable to launch the local command. Check Node.js and the server files.'
    }
    Refresh-Controls
}
$start.Add_Click({ Launch-Operation 'start' })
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
$clear.Add_Click({ $output.Clear() })
$timer = New-Object Windows.Forms.Timer
$timer.Interval = 100
$timer.Add_Tick({
    if (!$script:proc) { return }
    try {
        for ($i=0; $i -lt 64 -and $script:stdout -and $script:stdout.IsCompleted; $i++) {
            $line = $script:stdout.GetAwaiter().GetResult()
            if ($null -eq $line) { $script:stdout = $null; break }
            Write-OutputLine $line
            if ($script:operation -eq 'start' -and $line -eq 'Keep this password private. It changes on each start.') {
                $script:ready = $true
                if (!$script:stopping) {
                    $status.Text = if ($env:ZT_HTTPS_CONFIG) { 'ONLINE | HTTPS configured; see console for endpoint' } else { 'ONLINE | 127.0.0.1:8787 (local only)' }
                }
            }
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
$form.Add_FormClosed({ $timer.Stop(); $timer.Dispose(); $output.Clear() })
Refresh-Controls
$timer.Start()
[void]$form.ShowDialog()
