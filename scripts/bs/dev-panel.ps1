# MEIS local dev control panel - http://localhost:5099
param(
    [int]$Port = 5099,
    [switch]$NoBrowser,
    [ValidateSet('', 'chrome', 'default')]
    [string]$Browser = ''
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\meis-services.ps1"

function Start-PanelBrowser {
    param([string]$Url)
    if ($Browser -eq 'chrome') {
        $chromePaths = @(
            "$env:ProgramFiles\Google\Chrome\Application\chrome.exe",
            ${env:ProgramFiles(x86)} + '\Google\Chrome\Application\chrome.exe',
            "$env:LOCALAPPDATA\Google\Chrome\Application\chrome.exe"
        )
        $chrome = $chromePaths | Where-Object { Test-Path $_ } | Select-Object -First 1
        if ($chrome) {
            Start-Process $chrome $Url
            return
        }
        Write-Host 'Chrome not found, opening default browser.' -ForegroundColor Yellow
    }
    Start-Process $Url
}

$panelDir = Join-Path $PSScriptRoot 'dev-panel'
$htmlPath = Join-Path $panelDir 'index.html'
if (-not (Test-Path $htmlPath)) { throw "Missing panel UI: $htmlPath" }
$script:PanelBuildPending = @{}
$script:PanelHotReloadResults = @{}
$script:PanelLibraryReloadResults = @{}
$script:PanelBackgroundJobs = @{}
$script:PanelAutoHotReloadEnabled = $true
$script:PanelAutoReloadCooldown = @{}
$script:PanelLastJobResult = $null
$Global:MeisPanelSourceDirty = @{}
$script:PanelSourceWatcherRegistrations = @()

function Initialize-PanelSourceWatchers {
    $Global:MeisPanelSourceDirty = @{}
    $script:PanelSourceWatcherRegistrations = @()
    foreach ($s in $script:MeisServices) {
        $src = Join-Path $script:MeisRoot "$($s.name)\src"
        if (-not (Test-Path $src)) { continue }
        $svcName = [string]$s.name
        $watcher = New-Object System.IO.FileSystemWatcher
        $watcher.Path = $src
        $watcher.Filter = '*'
        $watcher.IncludeSubdirectories = $true
        $watcher.NotifyFilter = [IO.NotifyFilters]'FileName, LastWrite, CreationTime, Size'
        $watcher.EnableRaisingEvents = $true
        # Changed / Created / Renamed：覆盖本机保存与 git pull 新增/覆盖/改名；不依赖文件 mtime 早晚
        foreach ($evtName in @('Changed', 'Created', 'Renamed')) {
            $sid = "meis-src-$($evtName.ToLowerInvariant())-$svcName"
            $reg = Register-ObjectEvent -InputObject $watcher -EventName $evtName -SourceIdentifier $sid -MessageData $svcName -Action {
                $name = [string]$Event.MessageData
                $rel = [string]$Event.SourceEventArgs.Name
                if ([string]::IsNullOrWhiteSpace($rel) -and $Event.SourceEventArgs.ChangeType -eq [IO.WatcherChangeTypes]::Renamed) {
                    $rel = [string]$Event.SourceEventArgs.FullPath
                }
                if ([string]::IsNullOrWhiteSpace($rel)) { return }
                $ext = [IO.Path]::GetExtension($rel).ToLowerInvariant()
                $allowed = @('.java', '.xml', '.yml', '.yaml', '.properties', '.sql', '.kt')
                if ($ext -and $allowed -notcontains $ext) { return }
                $Global:MeisPanelSourceDirty[$name] = Get-Date
            }
            $script:PanelSourceWatcherRegistrations += $reg
        }
    }
}

function Stop-PanelSourceWatchers {
    foreach ($reg in @($script:PanelSourceWatcherRegistrations)) {
        if ($null -eq $reg) { continue }
        try { Unregister-Event -SubscriptionId $reg.SubscriptionId -ErrorAction SilentlyContinue } catch { }
        try { Remove-Event -SubscriptionId $reg.SubscriptionId -ErrorAction SilentlyContinue } catch { }
    }
    $script:PanelSourceWatcherRegistrations = @()
    $Global:MeisPanelSourceDirty = @{}
}

function Test-PanelServiceDebugRunning {
    param([Parameter(Mandatory = $true)][string]$ServiceName)
    $svc = $script:MeisServices | Where-Object { $_.name -eq $ServiceName } | Select-Object -First 1
    if ($null -eq $svc) { return $false }
    $httpUp = Test-MeisPortListening -Port $svc.port
    $debugUp = $svc.debugPort -and (Test-MeisPortListening -Port $svc.debugPort)
    return $httpUp -and $debugUp
}

function Invoke-PanelAutoHotReloadTick {
    if (-not $script:PanelAutoHotReloadEnabled) { return }
    if ($null -eq $Global:MeisPanelSourceDirty) { return }
    $now = Get-Date
    foreach ($name in @($Global:MeisPanelSourceDirty.Keys)) {
        $dirtyAt = $Global:MeisPanelSourceDirty[$name]
        if (($now - $dirtyAt).TotalSeconds -lt 2) { continue }
        if ($script:PanelBuildPending.ContainsKey($name)) { continue }
        if (-not (Test-PanelServiceDebugRunning -ServiceName $name)) { continue }
        if ($script:PanelBackgroundJobs.ContainsKey("hotreload-$name")) {
            $hrJob = $script:PanelBackgroundJobs["hotreload-$name"]
            if ($null -ne $hrJob -and $hrJob.State -eq 'Running') { continue }
        }
        if ($script:PanelAutoReloadCooldown.ContainsKey($name)) {
            $last = $script:PanelAutoReloadCooldown[$name]
            if (($now - $last).TotalSeconds -lt 20) { continue }
        }
        $Global:MeisPanelSourceDirty.Remove($name) | Out-Null
        $script:PanelAutoReloadCooldown[$name] = $now
        Add-MeisPanelEvent ("AUTO HOT-RELOAD " + $name + " (source changed)")
        Start-PanelServiceBackgroundJob -ServiceName $name -Action 'reload-classes'
    }
}

function Set-PanelLibraryReloadResult {
    param(
        [Parameter(Mandatory = $true)][string]$ModuleName,
        [Parameter(Mandatory = $true)][hashtable]$Result
    )
    $script:PanelLibraryReloadResults[$ModuleName] = [ordered]@{
        at        = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')
        ok        = [bool]$Result.ok
        message   = [string]$Result.message
        steps     = @($Result.steps)
        reloaded  = @($Result.reloaded)
    }
}

function Set-PanelHotReloadResult {
    param(
        [Parameter(Mandatory = $true)][string]$ServiceName,
        [Parameter(Mandatory = $true)][hashtable]$Result
    )
    $at = (Get-Date)
    $script:PanelHotReloadResults[$ServiceName] = [ordered]@{
        at            = $at.ToString('yyyy-MM-dd HH:mm:ss')
        atSort        = [DateTimeOffset]::new($at).ToUnixTimeMilliseconds()
        ok            = [bool]$Result.ok
        message       = [string]$Result.message
        steps         = @($Result.steps)
        httpUp        = [bool]$Result.httpUp
        debugUp       = [bool]$Result.debugUp
        fileCount     = if ($null -ne $Result.fileCount) { [int]$Result.fileCount } else { 0 }
    }
    if ([bool]$Result.ok) {
        Clear-MeisModuleMtimeCache -ModuleName $ServiceName
    }
}

function Clear-PanelHotReloadResult {
    param([Parameter(Mandatory = $true)][string]$ServiceName)
    if ([string]::IsNullOrWhiteSpace($ServiceName)) { return }
    if ($script:PanelHotReloadResults.ContainsKey($ServiceName)) {
        $script:PanelHotReloadResults.Remove($ServiceName) | Out-Null
    }
}

function Clear-PanelAllHotReloadResults {
    $script:PanelHotReloadResults = @{}
}

function Get-PanelJobLabelZh {
    param([Parameter(Mandatory = $true)][string]$Label)
    switch ($Label) {
        'reactor-clean' { return '整体 Clean' }
        'build-backend' { return '打包后端' }
        'maven-install' { return 'Maven Install' }
        'field-pack' { return '生产构建' }
        'schema-ensure' { return '结构补全' }
        'start-all-backend' { return '启动全部后端' }
        'start-core-backend' { return '启动核心后端' }
        'start-debug-all-backend' { return '调试全部后端' }
        'start-debug-core-backend' { return '调试核心后端' }
        'restart-all-backend' { return '重启全部后端' }
        'stop-all-backend' { return '停止全部后端' }
        default {
            if ($Label -like 'hotreload-*') { return ('热加载 ' + $Label.Substring(10)) }
            if ($Label -like 'frontend-build-*') { return ('前端构建 ' + $Label.Substring(15)) }
            if ($Label -match '^(.+) build$') { return ($Matches[1] + ' 构建') }
            return $Label
        }
    }
}

function Test-PanelReactorBuildRunning {
    foreach ($label in @('reactor-clean', 'build-backend', 'maven-install', 'field-pack')) {
        if (Test-PanelJobLabelRunning -Label $label) { return $true }
    }
    return $false
}

function Complete-PanelReactorBuildSuccess {
    param(
        [Parameter(Mandatory = $true)][string]$Label
    )
    Clear-MeisModuleMtimeCache
    Clear-PanelBuildPending
    if ($Label -eq 'reactor-clean') {
        $Global:MeisPanelSourceDirty = @{}
        Clear-PanelAllHotReloadResults
        return
    }
    # package / install / field-pack：产物已刷新；非调试服务清 dirty
    if ($null -eq $Global:MeisPanelSourceDirty) { return }
    foreach ($name in @($Global:MeisPanelSourceDirty.Keys)) {
        if (-not (Test-PanelServiceDebugRunning -ServiceName $name)) {
            $Global:MeisPanelSourceDirty.Remove($name) | Out-Null
        }
    }
}

function Convert-PanelDateTime {
    param([string]$Text)
    if ([string]::IsNullOrWhiteSpace($Text)) { return $null }
    try {
        return [DateTime]::ParseExact($Text.Trim(), 'yyyy-MM-dd HH:mm:ss', [System.Globalization.CultureInfo]::InvariantCulture)
    } catch {
        try { return [datetime]$Text } catch { return $null }
    }
}

function Resolve-PanelHotReloadDisplay {
    param(
        [Parameter(Mandatory = $true)][string]$ServiceName,
        [Parameter(Mandatory = $true)]$ServiceItem
    )
    if (-not $script:PanelHotReloadResults.ContainsKey($ServiceName)) { return $null }
    $hr = $script:PanelHotReloadResults[$ServiceName]

    $httpUp = $false
    $debugUp = $false
    $jarHealthy = $false
    $jarMtime = ''
    if ($ServiceItem -is [System.Collections.IDictionary]) {
        $httpUp = [bool]$ServiceItem['httpUp']
        $debugUp = [bool]$ServiceItem['debugUp']
        $jarHealthy = [bool]$ServiceItem['jarHealthy']
        $jarMtime = [string]$ServiceItem['jarMtime']
    } else {
        $httpUp = [bool]$ServiceItem.httpUp
        $debugUp = [bool]$ServiceItem.debugUp
        $jarHealthy = [bool]$ServiceItem.jarHealthy
        $jarMtime = [string]$ServiceItem.jarMtime
    }

    # 服务已停止：清空热加载时间（热加载进行中短暂 stop 除外）
    $hrInProgress = $false
    $hrLabel = "hotreload-$ServiceName"
    if ($script:PanelBackgroundJobs.ContainsKey($hrLabel)) {
        $hrJob = $script:PanelBackgroundJobs[$hrLabel]
        if ($null -ne $hrJob -and $hrJob.State -eq 'Running') { $hrInProgress = $true }
    }
    if (-not $httpUp -and -not $debugUp -and -not $hrInProgress) {
        Clear-PanelHotReloadResult -ServiceName $ServiceName
        return $null
    }

    if ($hr.ok) { return $hr }

    if ($httpUp -and $jarHealthy) {
        $hrAt = Convert-PanelDateTime ([string]$hr.at)
        $jarAt = Convert-PanelDateTime $jarMtime
        if ($jarAt -and $hrAt -and $jarAt -gt $hrAt) {
            Clear-PanelHotReloadResult -ServiceName $ServiceName
            return $null
        }
        return [ordered]@{
            at        = $hr.at
            ok        = $false
            recovered = $true
            message   = '上次热加载失败，当前服务与 JAR 已恢复'
            steps     = @($hr.steps)
            httpUp    = $httpUp
            debugUp   = $debugUp
            fileCount = if ($null -ne $hr.fileCount) { [int]$hr.fileCount } else { 0 }
        }
    }
    return $hr
}

function Test-PanelClientDisconnectError {
    param([System.Exception]$Ex)
    if (-not $Ex) { return $false }
    $msg = $Ex.Message
    if ($msg -match 'network name|连接|已被关闭|aborted|reset|forcibly closed|transport|不再可用|broken pipe|远程主机') {
        return $true
    }
    if ($msg -match 'OperationCanceled|cancelled|canceled') {
        return $true
    }
    if ($Ex.InnerException) {
        return Test-PanelClientDisconnectError $Ex.InnerException
    }
    return $false
}

function Invoke-PanelRequestSafe {
    param([System.Net.HttpListenerContext]$Context)
    try {
        Handle-PanelRequest -Context $Context
    } catch {
        if (Test-PanelClientDisconnectError $_.Exception) {
            Close-HttpResponseSafe $Context.Response
            return
        }
        Write-Host "Request error: $($_.Exception.Message)" -ForegroundColor DarkYellow
        try {
            Write-JsonResponse -Response $Context.Response -StatusCode 500 -Data @{ ok = $false; message = $_.Exception.Message }
        } catch {
            Close-HttpResponseSafe $Context.Response
        }
    }
}

function Close-HttpResponseSafe {
    param([System.Net.HttpListenerResponse]$Response)
    if (-not $Response) { return }
    try { $Response.OutputStream.Close() } catch { }
    try { $Response.Close() } catch { }
}

function Write-HttpResponse {
    param(
        [System.Net.HttpListenerResponse]$Response,
        [int]$StatusCode = 200,
        [string]$ContentType = 'text/plain; charset=utf-8',
        [string]$Body = ''
    )
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($Body)
    try {
        $Response.StatusCode = $StatusCode
        $Response.ContentType = $ContentType
        $Response.ContentLength64 = $bytes.Length
        if ($bytes.Length -gt 0) {
            $Response.OutputStream.Write($bytes, 0, $bytes.Length)
        }
    } catch {
        if (-not (Test-PanelClientDisconnectError $_.Exception)) { throw }
    } finally {
        Close-HttpResponseSafe $Response
    }
}

function ConvertTo-PanelJsonData {
    param([object]$Value)
    if ($null -eq $Value) { return $null }
    if ($Value -is [System.Collections.IDictionary]) {
        $obj = [ordered]@{}
        foreach ($key in $Value.Keys) {
            $obj[$key] = ConvertTo-PanelJsonData $Value[$key]
        }
        return [PSCustomObject]$obj
    }
    if ($Value -is [System.Collections.IEnumerable] -and $Value -isnot [string]) {
        $items = @($Value | ForEach-Object { ConvertTo-PanelJsonData $_ })
        # 单元素数组在赋给 PSCustomObject 属性时会被 PowerShell 展平为标量，导致 JSON 不是数组
        return ,$items
    }
    return $Value
}

function Write-JsonResponse {
    param(
        [System.Net.HttpListenerResponse]$Response,
        [object]$Data,
        [int]$StatusCode = 200
    )
    $json = (ConvertTo-PanelJsonData $Data) | ConvertTo-Json -Depth 6 -Compress
    Write-HttpResponse -Response $Response -StatusCode $StatusCode -ContentType 'application/json; charset=utf-8' -Body $json
}

function Get-PanelJobErrorText {
    param($Job)
    if ($null -eq $Job) { return '' }
    $parts = [System.Collections.ArrayList]@()
    try {
        foreach ($child in @($Job.ChildJobs)) {
            foreach ($err in @($child.Error)) {
                if ($err) { [void]$parts.Add([string]$err) }
            }
            if ($child.JobStateInfo -and $child.JobStateInfo.Reason) {
                [void]$parts.Add([string]$child.JobStateInfo.Reason.Message)
            }
        }
        if ($Job.JobStateInfo -and $Job.JobStateInfo.Reason) {
            [void]$parts.Add([string]$Job.JobStateInfo.Reason.Message)
        }
    } catch { }
    return (($parts | Where-Object { $_ -and $_.Trim() } | Select-Object -Unique) -join '; ')
}

function Set-PanelLastJobResult {
    param(
        [Parameter(Mandatory = $true)][string]$Label,
        [Parameter(Mandatory = $true)][bool]$Ok,
        [string]$Message = ''
    )
    $script:PanelLastJobResult = [ordered]@{
        label   = $Label
        ok      = $Ok
        message = if ($Message) { $Message } else { if ($Ok) { ($Label + ' 完成') } else { ($Label + ' 失败') } }
        at      = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')
        atSort  = [DateTimeOffset]::Now.ToUnixTimeMilliseconds()
    }
}

function Get-PanelJobMaxMinutes {
    param([string]$Label)
    if ($Label -eq 'field-pack') { return 90 }
    if ($Label -eq 'schema-ensure') { return 90 }
    if ($Label -eq 'build-backend' -or $Label -eq 'maven-install') { return 60 }
    if ($Label -eq 'reactor-clean') { return 20 }
    if ($Label -like 'frontend-build-*') { return 45 }
    if ($Label -like 'start-*-backend' -or $Label -eq 'restart-all-backend') { return 25 }
    if ($Label -like 'hotreload-*') { return 15 }
    if ($Label -match '^(meis-[a-z0-9-]+) (start|start-debug|restart|build)$') { return 20 }
    return 45
}

function Get-PanelJobElapsedMinutes {
    param($Job)
    if ($null -eq $Job) { return 0 }
    try {
        if ($Job.PSBeginTime) {
            return [math]::Max(0, ((Get-Date) - [datetime]$Job.PSBeginTime).TotalMinutes)
        }
    } catch { }
    return 0
}

function Stop-PanelSchemaEnsureOrphans {
    # 启停 Job 被 Stop-Job 后，EnsureTenant*.java 常成孤儿，继续占库连接且让面板「像还在启动」
    try {
        $procs = @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue)
        foreach ($p in $procs) {
            $cmd = [string]$p.CommandLine
            if ($cmd -match 'EnsureTenant') {
                Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
            }
        }
    } catch { }
}

function Stop-PanelTrackedJob {
    param(
        [Parameter(Mandatory = $true)][string]$Label,
        [string]$Reason = 'cleared'
    )
    if (-not $script:PanelBackgroundJobs.ContainsKey($Label)) {
        return @{ ok = $false; message = ($Label + ' 不存在') }
    }
    $job = $script:PanelBackgroundJobs[$Label]
    $isStart = ($Label -like 'start-*-backend' -or $Label -eq 'restart-all-backend' -or
        $Label -match '^(meis-[a-z0-9-]+) (start|start-debug|restart)$')
    try { if ($job) { Stop-Job $job -Force -ErrorAction SilentlyContinue } } catch { }
    try { if ($job) { Remove-Job $job -Force -ErrorAction SilentlyContinue } } catch { }
    $script:PanelBackgroundJobs.Remove($Label) | Out-Null
    if ($isStart) { Stop-PanelSchemaEnsureOrphans }
    if ($Label -eq 'field-pack' -or $Label -like 'frontend-build-*') {
        $script:PanelBuildPending.Remove('meis-web') | Out-Null
    }
    if ($Label -match '^(.+) build$') {
        $script:PanelBuildPending.Remove($Matches[1]) | Out-Null
    }
    $msg = $Label + ' 已清除（' + $Reason + '）'
    Add-MeisPanelEvent $msg
    Set-PanelLastJobResult -Label $Label -Ok $false -Message $msg
    return @{ ok = $true; message = $msg }
}

function Test-PanelPackOrMavenProcessAlive {
    try {
        $procs = @(Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='powershell.exe' OR Name='mvn.cmd' OR Name='cmd.exe'" -ErrorAction SilentlyContinue)
        foreach ($p in $procs) {
            $cmd = [string]$p.CommandLine
            if ([string]::IsNullOrWhiteSpace($cmd)) { continue }
            if ($cmd -match 'pack\.ps1|完整打包|package\\bs\\pack|maven|org\.apache\.maven') {
                # 排除开发面板自身
                if ($cmd -match 'dev-panel\.ps1') { continue }
                return $true
            }
        }
    } catch { }
    return $false
}

function Test-PanelSchemaEnsureProcessAlive {
    try {
        $procs = @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue)
        foreach ($p in $procs) {
            if ([string]$p.CommandLine -match 'EnsureTenant') { return $true }
        }
    } catch { }
    return $false
}

function Get-PanelBackgroundJobHints {
    # 给前端「后台任务」更具体的阶段说明（尤其 schema ensure 数分钟 0/15 易误判卡住）
    $hints = [ordered]@{}
    $schemaAlive = Test-PanelSchemaEnsureProcessAlive
    foreach ($label in (Get-PanelRunningJobLabels)) {
        if ($label -like 'start-*-backend' -or $label -eq 'restart-all-backend') {
            if ($schemaAlive) {
                $hints[$label] = '库结构补全中（远程库可达数分钟，期间在线仍为 0）'
            } else {
                $hints[$label] = '正在拉起服务'
            }
        } elseif ($label -eq 'reactor-clean') {
            $hints[$label] = '正在清除全部 target（完成后 classes/JAR 显示缺失属正常）'
        } elseif ($label -eq 'build-backend') {
            $hints[$label] = 'Maven package 打包本地 JAR/classes 中'
        } elseif ($label -eq 'maven-install') {
            $hints[$label] = 'Maven install 进行中'
        } elseif ($label -eq 'field-pack') {
            $hints[$label] = '现场包：JAR→jars\\ + 前端→www\\'
        } elseif ($label -eq 'schema-ensure') {
            if ($schemaAlive) {
                $hints[$label] = '强制结构补全中（远程库可达数分钟）'
            } else {
                $hints[$label] = '结构补全进行中'
            }
        }
    }
    return $hints
}

function Clear-PanelStuckJobs {
    param(
        [switch]$AllRunning,
        [switch]$BuildOnly,
        [int]$StaleMinutes = 0
    )
    $cleared = [System.Collections.ArrayList]@()
    $packAlive = $null
    foreach ($label in @($script:PanelBackgroundJobs.Keys)) {
        $job = $script:PanelBackgroundJobs[$label]
        if ($null -eq $job) {
            $script:PanelBackgroundJobs.Remove($label) | Out-Null
            continue
        }
        $state = [string]$job.State
        $elapsed = Get-PanelJobElapsedMinutes -Job $job
        $maxMin = Get-PanelJobMaxMinutes -Label $label
        $isBuild = ($label -eq 'field-pack' -or $label -eq 'reactor-clean' -or $label -eq 'build-backend' -or
            $label -eq 'maven-install' -or $label -eq 'schema-ensure' -or $label -like 'frontend-build-*')
        if ($BuildOnly -and -not $isBuild) { continue }

        $stale = ($StaleMinutes -gt 0 -and $elapsed -ge $StaleMinutes) -or ($elapsed -ge $maxMin)
        # 生产构建 Job 仍显示 Running，但本机已无 mvn/pack 进程 → 视为僵尸（常见于 Job 未正确收尾）
        $zombiePack = $false
        if ($state -eq 'Running' -and $isBuild -and $elapsed -ge 2) {
            if ($label -eq 'schema-ensure') {
                if (-not (Test-PanelSchemaEnsureProcessAlive)) { $zombiePack = $true }
            } else {
                if ($null -eq $packAlive) { $packAlive = Test-PanelPackOrMavenProcessAlive }
                if (-not $packAlive) { $zombiePack = $true }
            }
        }

        if ($AllRunning -and $state -eq 'Running') {
            $r = Stop-PanelTrackedJob -Label $label -Reason 'manual clear'
            if ($r.ok) { [void]$cleared.Add($label) }
            continue
        }
        if ($state -eq 'Running' -and ($stale -or $zombiePack)) {
            $why = if ($zombiePack) { 'zombie no mvn/pack process' } else { ("timeout {0:N0}min" -f $elapsed) }
            $r = Stop-PanelTrackedJob -Label $label -Reason $why
            if ($r.ok) { [void]$cleared.Add($label) }
            continue
        }
    }
    return @{
        ok = $true
        cleared = @($cleared)
        message = if ($cleared.Count -gt 0) {
            ('已清除卡住任务: ' + ($cleared -join '、'))
        } else {
            '没有需要清除的卡住任务'
        }
    }
}

function Test-PanelJobLabelRunning {
    param([Parameter(Mandatory = $true)][string]$Label)
    if (-not $script:PanelBackgroundJobs.ContainsKey($Label)) { return $false }
    $job = $script:PanelBackgroundJobs[$Label]
    if ($null -eq $job) { return $false }
    if ($job.State -ne 'Running') { return $false }
    $elapsed = Get-PanelJobElapsedMinutes -Job $job
    $maxMin = Get-PanelJobMaxMinutes -Label $Label
    if ($elapsed -ge $maxMin) {
        Stop-PanelTrackedJob -Label $Label -Reason ("timeout {0:N0}min" -f $elapsed) | Out-Null
        return $false
    }
    return $true
}

function Get-PanelRunningJobLabels {
    # 先清超时僵尸，再返回仍 Running 的标签
    Clear-PanelStuckJobs | Out-Null
    $list = [System.Collections.ArrayList]@()
    foreach ($label in @($script:PanelBackgroundJobs.Keys)) {
        $job = $script:PanelBackgroundJobs[$label]
        if ($null -ne $job -and $job.State -eq 'Running') {
            [void]$list.Add([string]$label)
        }
    }
    return @($list)
}

function Test-PanelBuildBusy {
    foreach ($label in (Get-PanelRunningJobLabels)) {
        if ($label -eq 'field-pack' -or $label -eq 'reactor-clean' -or $label -eq 'build-backend' -or
            $label -eq 'maven-install' -or $label -eq 'schema-ensure' -or $label -like 'frontend-build-*') {
            return $true
        }
    }
    return $false
}

function Test-PanelStartBusy {
    foreach ($label in (Get-PanelRunningJobLabels)) {
        if ($label -like 'start-*-backend' -or $label -eq 'restart-all-backend' -or
            $label -like '*-start' -or $label -like '*-start-debug' -or $label -like '*-restart' -or
            $label -like 'hotreload-*') {
            return $true
        }
        # 单服务 "meis-xxx start" / "meis-xxx start-debug"
        if ($label -match '^(meis-[a-z0-9-]+) (start|start-debug|restart)$') { return $true }
    }
    return $false
}

function Assert-PanelCanStartBackend {
    param([string]$ActionLabel = '启动/调试')
    if (Test-PanelJobLabelRunning -Label $ActionLabel) {
        return @{ ok = $false; message = ($ActionLabel + ' 已在进行中，请等待完成（勿重复点击）') }
    }
    if (Test-PanelBuildBusy) {
        $busy = ((Get-PanelRunningJobLabels) -join '、')
        return @{
            ok = $false
            message = ('构建任务进行中（' + $busy + '），会 clean/占用 JAR，无法同时' + $ActionLabel + '。请等待构建结束或先停止构建。')
        }
    }
    if (Test-PanelStartBusy) {
        $busy = ((Get-PanelRunningJobLabels) -join '、')
        return @{
            ok = $false
            message = ('已有启动类任务进行中（' + $busy + '），请等待完成后再点' + $ActionLabel)
        }
    }
    return @{ ok = $true }
}

function Sync-PanelBackgroundJobs {
    # 先清僵尸（无 mvn/pack 进程却仍 Running 的构建任务），避免「构建中」假状态挡启停
    Clear-PanelStuckJobs | Out-Null
    $running = [System.Collections.ArrayList]@()
    foreach ($label in @($script:PanelBackgroundJobs.Keys)) {
        $job = $script:PanelBackgroundJobs[$label]
        if ($null -eq $job) {
            $script:PanelBackgroundJobs.Remove($label) | Out-Null
            continue
        }
        $state = $job.State
        if ($state -eq 'Running') {
            $elapsed = Get-PanelJobElapsedMinutes -Job $job
            $maxMin = Get-PanelJobMaxMinutes -Label $label
            if ($elapsed -ge $maxMin) {
                Stop-PanelTrackedJob -Label $label -Reason ("timeout {0:N0}min" -f $elapsed) | Out-Null
                continue
            }
            [void]$running.Add([string]$label)
            continue
        }
        try {
            $errText = Get-PanelJobErrorText -Job $job
            $output = Receive-Job $job -ErrorAction SilentlyContinue
            if ($label -like 'hotreload-*') {
                $svcName = $label.Substring(10)
                if ($state -eq 'Failed') {
                    $msg = if ($errText) { $errText } else { 'hot-reload failed' }
                    Add-MeisPanelEvent ($label + ' FAILED: ' + $msg)
                    Set-PanelHotReloadResult -ServiceName $svcName -Result @{
                        ok = $false; message = $msg; steps = @()
                    }
                    Set-PanelLastJobResult -Label $label -Ok $false -Message $msg
                } else {
                    Add-MeisPanelEvent ($label + ' -> done')
                    if ($output) {
                        Set-PanelHotReloadResult -ServiceName $svcName -Result $output
                    }
                    if ($Global:MeisPanelSourceDirty.ContainsKey($svcName)) {
                        $Global:MeisPanelSourceDirty.Remove($svcName) | Out-Null
                    }
                    Set-PanelLastJobResult -Label $label -Ok $true -Message ((Get-PanelJobLabelZh $label) + ' 完成')
                }
            } elseif ($state -eq 'Failed') {
                $msg = if ($errText) { $errText } else { 'background job failed' }
                $zh = Get-PanelJobLabelZh $label
                Add-MeisPanelEvent ($label + ' FAILED: ' + $msg)
                Set-PanelLastJobResult -Label $label -Ok $false -Message ($zh + ' 失败: ' + $msg)
                if ($label -match '^(.+) build$') {
                    $script:PanelBuildPending.Remove($Matches[1]) | Out-Null
                }
                if ($label -in @('reactor-clean', 'build-backend', 'maven-install', 'field-pack')) {
                    Clear-PanelBuildPending
                }
            } else {
                $zh = Get-PanelJobLabelZh $label
                Add-MeisPanelEvent ($label + ' -> done')
                if ($label -in @('reactor-clean', 'build-backend', 'maven-install', 'field-pack')) {
                    Complete-PanelReactorBuildSuccess -Label $label
                    $doneTip = switch ($label) {
                        'reactor-clean' { '整体 Clean 完成：产物已清除，请再点「打包后端」' }
                        'build-backend' { '打包后端完成：本地 target JAR/classes 已更新' }
                        'maven-install' { 'Maven Install 完成' }
                        'field-pack' { '生产构建完成：请查看 package\jars 与 package\www' }
                        default { ($zh + ' 完成') }
                    }
                    Set-PanelLastJobResult -Label $label -Ok $true -Message $doneTip
                } else {
                    Set-PanelLastJobResult -Label $label -Ok $true -Message ($zh + ' 完成')
                }
                if ($label -match '^(.+) build$') {
                    $builtName = $Matches[1]
                    $script:PanelBuildPending.Remove($builtName) | Out-Null
                    Clear-MeisModuleMtimeCache -ModuleName $builtName
                    # 非调试运行：产物已重建，清陈旧 dirty。调试中保留 dirty，便于自动/手动热加载入进程
                    if (-not (Test-PanelServiceDebugRunning -ServiceName $builtName)) {
                        if ($Global:MeisPanelSourceDirty.ContainsKey($builtName)) {
                            $Global:MeisPanelSourceDirty.Remove($builtName) | Out-Null
                        }
                    }
                }
                if ($label -match '^(.+) restart$') {
                    $svcName = $Matches[1]
                    if ($script:PanelHotReloadResults.ContainsKey($svcName)) {
                        $prev = $script:PanelHotReloadResults[$svcName]
                        if (-not $prev.ok) {
                            $script:PanelHotReloadResults.Remove($svcName) | Out-Null
                        }
                    }
                }
            }
        } catch {
            Add-MeisPanelEvent ($label + ' FAILED: ' + $_.Exception.Message)
            Set-PanelLastJobResult -Label $label -Ok $false -Message $_.Exception.Message
            if ($label -like 'hotreload-*') {
                $svcName = $label.Substring(10)
                Set-PanelHotReloadResult -ServiceName $svcName -Result @{
                    ok = $false; message = $_.Exception.Message; steps = @()
                }
            }
        }
        Remove-Job $job -Force -ErrorAction SilentlyContinue
        $script:PanelBackgroundJobs.Remove($label) | Out-Null
        if ($label -like 'frontend-build-*' -or $label -eq 'field-pack') {
            $script:PanelBuildPending.Remove('meis-web') | Out-Null
        }
    }
    return @($running)
}

function Test-PanelFrontendBuildRunning {
    foreach ($label in @($script:PanelBackgroundJobs.Keys)) {
        if ($label -notlike 'frontend-build-*' -and $label -ne 'field-pack') { continue }
        $job = $script:PanelBackgroundJobs[$label]
        if ($null -ne $job -and $job.State -eq 'Running') {
            return $true
        }
    }
    return $false
}

function Start-PanelBackgroundJob {
    param(
        [Parameter(Mandatory = $true)][string]$Label,
        [Parameter(Mandatory = $true)][ValidateSet('start-all', 'start-core', 'start-debug-all', 'start-debug-core', 'restart-all', 'stop-all', 'build-backend', 'build-install', 'build-compile', 'build-clean', 'build-field-pack', 'schema-ensure')]
        [string]$Action
    )
    if (Test-PanelJobLabelRunning -Label $Label) {
        return @{ ok = $false; message = ($Label + ' 已在进行中，请勿重复点击') }
    }
    $isStartAction = $Action -in @('start-all', 'start-core', 'start-debug-all', 'start-debug-core', 'restart-all')
    $isBuildAction = $Action -in @('build-field-pack', 'build-backend', 'build-install', 'build-compile', 'build-clean')
    $isSchemaEnsure = ($Action -eq 'schema-ensure')
    if ($isStartAction) {
        $gate = Assert-PanelCanStartBackend -ActionLabel $Label
        if (-not $gate.ok) { return $gate }
    }
    if (($isBuildAction -or $isSchemaEnsure) -and (Test-PanelStartBusy)) {
        $busy = ((Get-PanelRunningJobLabels) -join '、')
        return @{
            ok = $false
            message = ('启动/调试任务进行中（' + $busy + '），请先等待结束再构建/结构补全，避免 JAR 被占用或 clean 掉')
        }
    }
    if ($isBuildAction -and (Test-PanelBuildBusy) -and $Action -ne 'build-clean') {
        # 允许 Clean 打断感（仍拒绝与 field-pack 并行）
        if (Test-PanelJobLabelRunning -Label 'field-pack') {
            return @{ ok = $false; message = '生产构建进行中，请等待完成后再执行其他构建' }
        }
    }
    if ($isSchemaEnsure -and (Test-PanelJobLabelRunning -Label 'schema-ensure')) {
        return @{ ok = $false; message = '结构补全已在进行中' }
    }

    $scriptsDir = $PSScriptRoot
    $root = $script:MeisRoot
    if ($Action -eq 'build-field-pack') {
        $script:PanelBuildPending['meis-web'] = Get-Date
    }
    $job = Start-Job -ScriptBlock {
        param($ActionName, $ScriptsDir, $Root)
        Set-Location $Root
        . (Join-Path $ScriptsDir 'meis-services.ps1')
        try {
            switch ($ActionName) {
                'start-all' { Start-MeisServices -Profile 'dev' }
                'start-core' { Start-MeisServices -Profile 'dev' -CoreOnly }
                'start-debug-all' { Start-MeisServices -Profile 'dev' -EnableJdwp }
                'start-debug-core' { Start-MeisServices -Profile 'dev' -CoreOnly -EnableJdwp }
                'restart-all' {
                    Stop-MeisServices
                    Start-Sleep -Seconds 2
                    Start-MeisServices -Profile 'dev'
                }
                'stop-all' { Stop-MeisServices | Out-Null }
                'build-clean' {
                    Invoke-MeisMavenReactor -Goal clean -Quiet | Out-Null
                }
                'build-compile' {
                    Invoke-MeisMavenReactor -Goal compile -Quiet | Out-Null
                }
                'build-backend' {
                    Invoke-MeisMavenReactor -Goal package -Quiet | Out-Null
                }
                'build-install' {
                    Invoke-MeisMavenReactor -Goal install | Out-Null
                }
                'build-field-pack' {
                    Invoke-MeisPackageFieldPack | Out-Null
                }
                'schema-ensure' {
                    Invoke-MeisTenantSchemaEnsure -Force
                }
            }
        } catch {
            Add-MeisPanelEvent (($ActionName.ToUpper() + ' FAILED: ' + $_.Exception.Message))
            throw
        }
    } -ArgumentList $Action, $scriptsDir, $root
    $script:PanelBackgroundJobs[$Label] = $job
    $zh = Get-PanelJobLabelZh -Label $Label
    return @{ ok = $true; message = ($zh + ' 已提交后台，请查看顶部「后台任务」进度') }
}

function Start-PanelServiceBackgroundJob {
    param(
        [Parameter(Mandatory = $true)][string]$ServiceName,
        [Parameter(Mandatory = $true)][ValidateSet('start', 'start-debug', 'restart', 'build', 'reload-classes')]
        [string]$Action,
        [string]$BuildMode = '',
        [bool]$DoEnableJdwp = $false
    )
    $jobLabel = if ($Action -eq 'reload-classes') {
        "hotreload-$ServiceName"
    } else {
        "$ServiceName $Action"
    }
    if (Test-PanelJobLabelRunning -Label $jobLabel) {
        return @{ ok = $false; message = ($jobLabel + ' 已在进行中，请勿重复点击') }
    }
    if ($Action -in @('start', 'start-debug', 'restart', 'reload-classes')) {
        if (Test-PanelBuildBusy) {
            $busy = ((Get-PanelRunningJobLabels) -join '、')
            return @{
                ok = $false
                message = ('构建任务进行中（' + $busy + '），请等待结束后再启动/调试单服务')
            }
        }
        if (Test-PanelStartBusy -and $Action -ne 'reload-classes') {
            # 允许热加载与「已调试运行」并存；禁止叠多个 start
            $busy = ((Get-PanelRunningJobLabels) | Where-Object { $_ -notlike 'hotreload-*' }) -join '、'
            if ($busy) {
                return @{
                    ok = $false
                    message = ('已有启动类任务（' + $busy + '），请等待完成')
                }
            }
        }
    }
    $scriptsDir = $PSScriptRoot
    $root = $script:MeisRoot
    if ($Action -eq 'build') {
        $script:PanelBuildPending[$ServiceName] = (Get-Date)
    }
    $job = Start-Job -ScriptBlock {
        param($ActionName, $Name, $ScriptsDir, $Root, $BuildMode, $DoEnableJdwp)
        Set-Location $Root
        . (Join-Path $ScriptsDir 'meis-services.ps1')
        # Start-Job 会把 bool 序列化成字符串；-EnableJdwp:$str 会炸 SwitchParameter
        $jdwpOn = $false
        if ($DoEnableJdwp -is [bool]) {
            $jdwpOn = $DoEnableJdwp
        } elseif ($DoEnableJdwp -is [int] -or $DoEnableJdwp -is [long]) {
            $jdwpOn = [bool]$DoEnableJdwp
        } else {
            $jdwpOn = ("$DoEnableJdwp".Trim().ToLowerInvariant() -in @('1', 'true', 'yes', 'on'))
        }
        try {
            switch ($ActionName) {
                'start' {
                    Start-MeisServiceByName -ServiceName $Name -Profile 'dev' | Out-Null
                }
                'start-debug' {
                    Start-MeisServiceByName -ServiceName $Name -Profile 'dev' -EnableJdwp | Out-Null
                }
                'restart' {
                    Stop-MeisServiceByName $Name | Out-Null
                    Start-Sleep -Seconds 1
                    if ($jdwpOn) {
                        Start-MeisServiceByName -ServiceName $Name -Profile 'dev' -EnableJdwp | Out-Null
                    } else {
                        Start-MeisServiceByName -ServiceName $Name -Profile 'dev' | Out-Null
                    }
                }
                'build' {
                    switch ($BuildMode) {
                        'clean-package' {
                            Invoke-MeisMavenModule -Module $Name -Clean -Package -AlsoMake | Out-Null
                        }
                        'package' {
                            Invoke-MeisMavenModule -Module $Name -Package -AlsoMake | Out-Null
                        }
                        'quick' {
                            $repair = Repair-MeisServiceJarIfNeeded -ServiceName $Name -StopIfRunning
                            if ($repair.stopped) {
                                Add-MeisPanelEvent ('BUILD ' + $Name + ': stopped for JAR repack')
                            }
                            Invoke-MeisMavenModule -Module $Name -Compile -AlsoMake | Out-Null
                            Sync-MeisServiceClassesToJar -ServiceName $Name | Out-Null
                        }
                        default {
                            throw ('Unknown build mode: ' + $BuildMode)
                        }
                    }
                }
                'reload-classes' {
                    return Invoke-MeisServiceHotReload -ServiceName $Name
                }
            }
        } catch {
            Add-MeisPanelEvent (($ActionName.ToUpper() + ' ' + $Name + ' FAILED: ' + $_.Exception.Message))
            throw
        }
    } -ArgumentList $Action, $ServiceName, $scriptsDir, $root, $BuildMode, [bool]$DoEnableJdwp
    # 必须登记：否则 Job 孤立、状态栏看不到、热加载/构建无法结算
    $script:PanelBackgroundJobs[$jobLabel] = $job
    $verb = switch ($Action) {
        'start' { 'starting' }
        'start-debug' { 'starting (debug)' }
        'restart' { 'restarting' }
        'build' { 'building' }
        'reload-classes' { 'hot-reloading' }
    }
    return @{ ok = $true; message = ($ServiceName + ' ' + $verb + ' in background') }
}

function Start-PanelFrontendBackgroundJob {
    param(
        [Parameter(Mandatory = $true)][ValidateSet('start', 'restart', 'build')]
        [string]$Action,
        [string]$BuildMode = ''
    )
    $scriptsDir = $PSScriptRoot
    $root = $script:MeisRoot
    if ($Action -eq 'build') {
        $script:PanelBuildPending['meis-web'] = Get-Date
    }
    $jobLabel = switch ($Action) {
        'build' { 'frontend-build-' + $(if ([string]::IsNullOrWhiteSpace($BuildMode)) { 'typecheck' } else { $BuildMode }) }
        'start' { 'frontend-start' }
        'restart' { 'frontend-restart' }
    }
    $job = Start-Job -ScriptBlock {
        param($ActionName, $Mode, $ScriptsDir, $Root)
        Set-Location $Root
        . (Join-Path $ScriptsDir 'meis-services.ps1')
        try {
            switch ($ActionName) {
                'start' {
                    Start-MeisFrontend | Out-Null
                }
                'restart' {
                    Stop-MeisFrontend | Out-Null
                    Start-Sleep -Seconds 1
                    Start-MeisFrontend | Out-Null
                }
                'build' {
                    switch ($Mode) {
                        'install' {
                            Build-MeisFrontendProject -NpmInstall | Out-Null
                        }
                        'typecheck' {
                            Build-MeisFrontendProject -TypeCheck | Out-Null
                        }
                        'build' {
                            Build-MeisFrontendProject -Build | Out-Null
                        }
                        'vite-build' {
                            Build-MeisFrontendProject -Build | Out-Null
                        }
                        'field-pack' {
                            Invoke-MeisPackageFieldPack | Out-Null
                        }
                        default {
                            throw ('Unknown frontend build mode: ' + $Mode)
                        }
                    }
                }
            }
        } catch {
            Add-MeisPanelEvent (('FRONTEND ' + $ActionName.ToUpper() + ' FAILED: ' + $_.Exception.Message))
            throw
        }
    } -ArgumentList $Action, $BuildMode, $scriptsDir, $root
    if ($Action -eq 'build') {
        $script:PanelBackgroundJobs[$jobLabel] = $job
    }
    $verb = switch ($Action) {
        'start' { 'starting dev server' }
        'restart' { 'restarting dev server' }
        'build' { 'building' }
    }
    return @{ ok = $true; message = ('meis-web ' + $verb + ' in background') }
}

function Start-PanelMobileBackgroundJob {
    param(
        [Parameter(Mandatory = $true)][ValidateSet('start', 'restart')]
        [string]$Action
    )
    $scriptsDir = $PSScriptRoot
    $root = $script:MeisRoot
    $jobLabel = 'mobile-' + $Action
    $job = Start-Job -ScriptBlock {
        param($ActionName, $ScriptsDir, $Root)
        Set-Location $Root
        . (Join-Path $ScriptsDir 'meis-services.ps1')
        try {
            switch ($ActionName) {
                'start' {
                    Start-MeisMobile | Out-Null
                }
                'restart' {
                    Stop-MeisMobile | Out-Null
                    Start-Sleep -Seconds 2
                    Start-MeisMobile | Out-Null
                }
            }
        } catch {
            Add-MeisPanelEvent (('MOBILE ' + $ActionName.ToUpper() + ' FAILED: ' + $_.Exception.Message))
            throw
        }
    } -ArgumentList $Action, $scriptsDir, $root
    $script:PanelBackgroundJobs[$jobLabel] = $job
    $verb = switch ($Action) {
        'start' { 'starting Flutter App' }
        'restart' { 'restarting Flutter App' }
    }
    return @{ ok = $true; message = ('meis-mobile ' + $verb + ' in background') }
}

function Invoke-PanelAction {
    param(
        [scriptblock]$Action,
        [string]$EventMessage
    )
    try {
        if ($EventMessage) { Add-MeisPanelEvent $EventMessage }
        $result = & $Action
        $msg = 'done'
        $ok = $true
        if ($result -and $result.message) { $msg = [string]$result.message }
        if ($result -and $null -ne $result.ok) { $ok = [bool]$result.ok }
        if ($EventMessage) { Add-MeisPanelEvent ($EventMessage + ' -> ' + $msg) }
        return @{ ok = $ok; data = $result; message = $msg }
    } catch {
        if ($EventMessage) { Add-MeisPanelEvent ($EventMessage + ' FAILED: ' + $_.Exception.Message) }
        return @{ ok = $false; message = $_.Exception.Message }
    }
}

function Get-PanelFrontendStatus {
    $fe = Get-MeisFrontendStatus
    $building = Test-PanelFrontendBuildRunning
    if (-not $building -and $script:PanelBuildPending.ContainsKey('meis-web')) {
        $script:PanelBuildPending.Remove('meis-web') | Out-Null
    }
    $fe.buildInProgress = $building
    return $fe
}

function Test-MeisClassesUpdatedSince {
    param(
        [Parameter(Mandatory = $true)][string]$ModuleName,
        [Parameter(Mandatory = $true)][datetime]$Since
    )
    $classesDir = Join-Path $script:MeisRoot "$ModuleName\target\classes"
    if (-not (Test-Path $classesDir)) { return $false }
    $recent = Get-ChildItem $classesDir -Recurse -File -ErrorAction SilentlyContinue |
        Where-Object { $_.LastWriteTime -ge $Since } |
        Select-Object -First 1
    return $null -ne $recent
}

function Clear-PanelBuildPending {
    foreach ($key in @($script:PanelBuildPending.Keys)) {
        $script:PanelBuildPending.Remove($key) | Out-Null
    }
}

function Get-PanelServiceSourceSortKey {
    param($Item)
    if ($null -eq $Item) { return [long]0 }
    $v = $null
    if ($Item -is [System.Collections.IDictionary]) {
        $v = $Item['sourceMtimeSort']
    } else {
        $v = $Item.sourceMtimeSort
    }
    if ($null -eq $v -or [string]::IsNullOrWhiteSpace([string]$v)) { return [long]0 }
    return [long]$v
}

function Get-PanelServiceStatusList {
    $list = @(Get-MeisServiceStatusList)
    $now = Get-Date
    $reactorBuilding = Test-PanelReactorBuildRunning
    foreach ($item in $list) {
        $name = [string]$item.name
        $building = $false
        if ($script:PanelBuildPending.ContainsKey($name)) {
            $started = $script:PanelBuildPending[$name]
            $elapsed = ($now - $started).TotalSeconds
            $jar = Join-Path $script:MeisRoot "$name\target\$name-1.0.0-SNAPSHOT.jar"
            $classesReady = Test-MeisClassesUpdatedSince -ModuleName $name -Since $started
            if ($elapsed -lt 300 -and -not (Test-Path $jar) -and -not $classesReady) {
                $building = $true
            } else {
                $script:PanelBuildPending.Remove($name) | Out-Null
            }
        }
        $item.buildInProgress = $building -or $reactorBuilding
        $item.hotReloadInProgress = $false
        $hrLabel = "hotreload-$name"
        if ($script:PanelBackgroundJobs.ContainsKey($hrLabel)) {
            $hrJob = $script:PanelBackgroundJobs[$hrLabel]
            if ($null -ne $hrJob -and $hrJob.State -eq 'Running') {
                $item.hotReloadInProgress = $true
            }
        }
        if ($script:PanelHotReloadResults.ContainsKey($name)) {
            $item.hotReload = Resolve-PanelHotReloadDisplay -ServiceName $name -ServiceItem $item
        }
        $item.autoReloadEligible = Test-PanelServiceDebugRunning -ServiceName $name
        $artifactsMissing = -not [bool]$item.classesExists -and -not [bool]$item.jarExists
        # 丢弃陈旧 dirty：①产物已追上；②Clean 后双缺失（缺口由「缺失」表达，勿再黄字热加载）（HINT-01 / CLEAN-01）
        if ($Global:MeisPanelSourceDirty.ContainsKey($name) -and -not [bool]$item.autoReloadEligible) {
            if ((-not [bool]$item.needsCompile) -or $artifactsMissing) {
                $Global:MeisPanelSourceDirty.Remove($name) | Out-Null
            }
        }
        $item.sourceDirtyPending = $Global:MeisPanelSourceDirty.ContainsKey($name)
    }
    return @($list | Sort-Object { Get-PanelServiceSourceSortKey $_ } -Descending)
}

function Get-PanelLibraryStatusList {
    $list = @(Get-MeisLibraryModuleStatusList)
    $now = Get-Date
    $reactorBuilding = Test-PanelReactorBuildRunning
    foreach ($item in $list) {
        $name = [string]$item.name
        $building = $false
        if ($script:PanelBuildPending.ContainsKey($name)) {
            $started = $script:PanelBuildPending[$name]
            $classesReady = Test-MeisClassesUpdatedSince -ModuleName $name -Since $started
            if ($classesReady -or (($now - $started).TotalSeconds -ge 300)) {
                $script:PanelBuildPending.Remove($name) | Out-Null
            } else {
                $building = $true
            }
        }
        $item.buildInProgress = $building -or $reactorBuilding
        if ($script:PanelLibraryReloadResults.ContainsKey($name)) {
            $item.hotReload = $script:PanelLibraryReloadResults[$name]
        }
    }
    return $list
}

function Handle-PanelRequest {
    param([System.Net.HttpListenerContext]$Context)

    $req = $Context.Request
    $res = $Context.Response
    $path = $req.Url.AbsolutePath.TrimEnd('/')
    if (-not $path) { $path = '/' }
    $method = $req.HttpMethod.ToUpperInvariant()

    if ($method -eq 'GET' -and $path -eq '/') {
        $html = Get-Content $htmlPath -Raw -Encoding UTF8
        Write-HttpResponse -Response $res -ContentType 'text/html; charset=utf-8' -Body $html
        return
    }

    if ($method -eq 'GET' -and $path -eq '/favicon.ico') {
        Write-HttpResponse -Response $res -StatusCode 204 -Body ''
        return
    }

    if ($method -eq 'GET' -and $path -eq '/api/status') {
        $backgroundJobs = Sync-PanelBackgroundJobs
        Invoke-PanelAutoHotReloadTick
        $payload = [ordered]@{
            timestamp = (Get-Date).ToString('o')
            gatewayUrl = 'http://localhost:8080'
            panelPort = $Port
            redisUp = Test-MeisRedisAvailable
            backgroundJobs = $backgroundJobs
            backgroundJobHints = (Get-PanelBackgroundJobHints)
            lastJobResult = $script:PanelLastJobResult
            autoHotReload = [bool]$script:PanelAutoHotReloadEnabled
            frontend = Get-PanelFrontendStatus
            mobile = Get-MeisMobileStatus
            coreServices = @($script:MeisCoreServiceNames)
            libraries = @(Get-PanelLibraryStatusList)
            services = @(Get-PanelServiceStatusList)
        }
        Write-JsonResponse -Response $res -Data $payload
        return
    }

    if ($method -eq 'GET' -and $path -eq '/api/panel/auto-hot-reload') {
        Write-JsonResponse -Response $res -Data @{
            ok = $true
            enabled = [bool]$script:PanelAutoHotReloadEnabled
        }
        return
    }

    if ($method -eq 'GET' -and $path -eq '/api/logs/stream') {
        $service = $req.QueryString['service']
        if (-not $service) { $service = 'all' }
        $lines = 100
        if ($req.QueryString['lines'] -match '^\d+$') { $lines = [int]$req.QueryString['lines'] }
        $debugLogs = $req.QueryString['debug'] -eq '1'
        $errorsOnly = $req.QueryString['errorsOnly'] -eq '1'
        $watchedRaw = $req.QueryString['watched']
        $watched = $null
        if ($null -ne $watchedRaw) {
            $watched = @($watchedRaw.Split(',') | ForEach-Object { $_.Trim() } | Where-Object { $_ })
        }
        $filterRaw = $req.QueryString['filter']
        $filtered = $null
        if ($null -ne $filterRaw) {
            $filtered = @($filterRaw.Split(',') | ForEach-Object { $_.Trim() } | Where-Object { $_ })
        }
        $entries = Get-MeisPanelLogEntries -ServiceName $service -Lines $lines -DebugLogs:$debugLogs -ErrorsOnly:$errorsOnly -Watched $watched -Filtered $filtered
        Write-JsonResponse -Response $res -Data @{
            service = $service
            entries = $entries
            services = @(Get-MeisPanelLogServices)
            fetchedAt = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')
        }
        return
    }

    if ($method -eq 'GET' -and $path -match "^/api/logs/([a-z0-9-]+)$") {
        $name = $Matches[1]
        $debugLogs = $req.QueryString['debug'] -eq '1'
        $lines = 80
        if ($req.QueryString['lines'] -match '^\d+$') { $lines = [int]$req.QueryString['lines'] }
        $entries = Get-MeisPanelLogEntries -ServiceName $name -Lines $lines -DebugLogs:$debugLogs
        Write-JsonResponse -Response $res -Data @{
            name = $name
            entries = $entries
            lines = @($entries | ForEach-Object { $_.text })
            fetchedAt = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')
        }
        return
    }

    if ($method -eq 'POST' -and $path -eq '/api/logs/clear') {
        $scope = $req.QueryString['service']
        if (-not $scope) { $scope = 'all' }
        Add-MeisPanelEvent ("CLEAR logs scope=" + $scope)
        $r = Clear-MeisPanelLogs -ServiceName $scope
        Write-JsonResponse -Response $res -Data $r
        return
    }

    if ($method -eq 'POST') {
        if ($path -eq '/api/backend/stop-all') {
            Add-MeisPanelEvent 'STOP all backend (background)'
            Clear-PanelAllHotReloadResults
            $r = Start-PanelBackgroundJob -Label 'stop-all-backend' -Action 'stop-all'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/backend/start-all') {
            Add-MeisPanelEvent 'START all backend (background, skip running)'
            $r = Start-PanelBackgroundJob -Label 'start-all-backend' -Action 'start-all'
            if ($r.ok) {
                $r.message = '已提交启动全部后端：先补全库结构（远程库可能数分钟），再拉起服务。请看「后台任务」，勿重复点击'
            }
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/backend/start-core') {
            Add-MeisPanelEvent 'START core backend (background, skip running)'
            $r = Start-PanelBackgroundJob -Label 'start-core-backend' -Action 'start-core'
            if ($r.ok) {
                $r.message = '已提交启动核心后端：先补全库结构，再拉起服务。请看「后台任务」'
            }
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/backend/start-debug-all') {
            Add-MeisPanelEvent 'START all backend with JDWP (background, skip running)'
            $r = Start-PanelBackgroundJob -Label 'start-debug-all-backend' -Action 'start-debug-all'
            if ($r.ok) {
                $r.message = '已提交调试全部后端（JDWP）：先补全库结构（可能数分钟），再拉起。请看「后台任务」，勿与生产构建并行'
            }
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/backend/start-debug-core') {
            Add-MeisPanelEvent 'START core backend with JDWP (background, skip running)'
            $r = Start-PanelBackgroundJob -Label 'start-debug-core-backend' -Action 'start-debug-core'
            if ($r.ok) {
                $r.message = '已提交调试核心后端（JDWP）：先补全库结构，再拉起。请看「后台任务」'
            }
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/backend/restart-all') {
            Add-MeisPanelEvent 'RESTART all backend (background)'
            $r = Start-PanelBackgroundJob -Label 'restart-all-backend' -Action 'restart-all'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/frontend/start') {
            Add-MeisPanelEvent 'START frontend dev server (background)'
            $r = Start-PanelFrontendBackgroundJob -Action 'start'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/frontend/stop') {
            $r = Invoke-PanelAction { Stop-MeisFrontend; @{ message = 'frontend stopped' } } -EventMessage 'STOP frontend'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/frontend/restart') {
            Add-MeisPanelEvent 'RESTART frontend dev server (background)'
            $r = Start-PanelFrontendBackgroundJob -Action 'restart'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/frontend/build') {
            $mode = [string]$req.QueryString.Get('mode')
            if ([string]::IsNullOrWhiteSpace($mode)) { $mode = 'typecheck' }
            if ($mode -eq 'build') { $mode = 'vite-build' }
            Add-MeisPanelEvent ('BUILD frontend (background, mode=' + $mode + ')')
            $r = Start-PanelFrontendBackgroundJob -Action 'build' -BuildMode $mode
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/build/field-pack') {
            Add-MeisPanelEvent 'FIELD-PACK (background, same as package\打包.bat)'
            Clear-PanelBuildPending
            $script:PanelBuildPending['meis-web'] = Get-Date
            $r = Start-PanelBackgroundJob -Label 'field-pack' -Action 'build-field-pack'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/mobile/start') {
            Add-MeisPanelEvent 'START meis-mobile Flutter App (background)'
            $r = Start-PanelMobileBackgroundJob -Action 'start'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/mobile/stop') {
            $r = Invoke-PanelAction { Stop-MeisMobile; @{ message = 'mobile stopped' } } -EventMessage 'STOP meis-mobile'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/mobile/restart') {
            Add-MeisPanelEvent 'RESTART meis-mobile Flutter App (background)'
            $r = Start-PanelMobileBackgroundJob -Action 'restart'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/build/clean') {
            Add-MeisPanelEvent 'MAVEN CLEAN ALL (background)'
            Clear-PanelBuildPending
            $r = Start-PanelBackgroundJob -Label 'reactor-clean' -Action 'build-clean'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/build/backend') {
            Add-MeisPanelEvent 'BUILD backend (background)'
            Clear-PanelBuildPending
            $r = Start-PanelBackgroundJob -Label 'build-backend' -Action 'build-backend'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/build/install') {
            Add-MeisPanelEvent 'MAVEN INSTALL (background)'
            $r = Start-PanelBackgroundJob -Label 'maven-install' -Action 'build-install'
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/panel/auto-hot-reload') {
            $enabled = [string]$req.QueryString.Get('enabled')
            $script:PanelAutoHotReloadEnabled = ($enabled -eq '1' -or $enabled -eq 'true' -or $enabled -eq 'on')
            Add-MeisPanelEvent ('AUTO HOT-RELOAD ' + $(if ($script:PanelAutoHotReloadEnabled) { 'ON' } else { 'OFF' }))
            Write-JsonResponse -Response $res -Data @{
                ok = $true
                enabled = [bool]$script:PanelAutoHotReloadEnabled
                message = if ($script:PanelAutoHotReloadEnabled) {
                    '已开启：保存源码后自动热加载（仅调试中服务）'
                } else {
                    '已关闭自动热加载'
                }
            }
            return
        }
        if ($path -eq '/api/panel/schema-ensure') {
            Add-MeisPanelEvent 'SCHEMA ENSURE (manual FORCE, background)'
            $r = Start-PanelBackgroundJob -Label 'schema-ensure' -Action 'schema-ensure'
            if ($r.ok) {
                $r.message = '已提交强制结构补全（PLT-SCHEMA-VER-01）：忽略版本一致也会全量跑，远程库可达数分钟。请看「后台任务」'
            }
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/panel/clear-jobs') {
            $all = [string]$req.QueryString.Get('all')
            $buildOnly = [string]$req.QueryString.Get('buildOnly')
            # 默认清构建类卡住任务；all=1 清全部 Running
            $r = if ($all -eq '1' -or $all -eq 'true') {
                Clear-PanelStuckJobs -AllRunning
            } elseif ($buildOnly -eq '0' -or $buildOnly -eq 'false') {
                Clear-PanelStuckJobs -AllRunning
            } else {
                Clear-PanelStuckJobs -AllRunning -BuildOnly
            }
            # 再扫一遍超时/僵尸
            $r2 = Clear-PanelStuckJobs
            if ($r2.cleared -and $r2.cleared.Count -gt 0) {
                $r.cleared = @($r.cleared + $r2.cleared | Select-Object -Unique)
                $r.message = '已清除卡住任务: ' + ($r.cleared -join '、')
            }
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -eq '/api/panel/shutdown') {
            Add-MeisPanelEvent 'SHUTDOWN panel'
            Write-JsonResponse -Response $res -Data @{ ok = $true; message = 'panel shutting down' }
            Start-Job -ScriptBlock {
                param($PanelPid)
                Start-Sleep -Milliseconds 400
                Stop-Process -Id $PanelPid -Force -ErrorAction SilentlyContinue
            } -ArgumentList $PID | Out-Null
            try {
                if ($script:DevPanelListener -and $script:DevPanelListener.IsListening) {
                    $script:DevPanelListener.Stop()
                }
            } catch { }
            return
        }

        if ($path -match "^/api/library/([a-z0-9-]+)/(compile|reload-dependents)$") {
            $name = $Matches[1]
            $action = $Matches[2]
            if ($action -eq 'compile') {
                $script:PanelBuildPending[$name] = Get-Date
                $r = Invoke-PanelAction {
                    Invoke-MeisMavenModule -Module $name -Compile | Out-Null
                    @{ ok = $true; message = ($name + ' compile OK') }
                } -EventMessage ('COMPILE library ' + $name)
                if (-not $r.ok) {
                    $script:PanelBuildPending.Remove($name) | Out-Null
                }
                Write-JsonResponse -Response $res -Data $r
                return
            }
            if ($action -eq 'reload-dependents') {
                $r = Invoke-PanelAction {
                    $result = Invoke-MeisLibraryHotReloadDependents -ModuleName $name
                    Set-PanelLibraryReloadResult -ModuleName $name -Result $result
                    $result
                } -EventMessage ('RELOAD-DEPENDENTS ' + $name)
                Write-JsonResponse -Response $res -Data $r
                return
            }
        }

        if ($path -match "^/api/service/([a-z0-9-]+)/(stop|start|restart|start-debug|build|reload-classes)$") {
            $name = $Matches[1]
            $action = $Matches[2]
            $eventLabel = ($action.ToUpper() + ' ' + $name)
            $r = switch ($action) {
                'stop' {
                    Invoke-PanelAction {
                        Stop-MeisServiceByName $name
                        Clear-PanelHotReloadResult -ServiceName $name
                        @{ message = ($name + ' stopped') }
                    } -EventMessage $eventLabel
                }
                'start' {
                    Add-MeisPanelEvent ($eventLabel + ' (background)')
                    Start-PanelServiceBackgroundJob -ServiceName $name -Action 'start'
                }
                'start-debug' {
                    Add-MeisPanelEvent ($eventLabel + ' (background, debug)')
                    Start-PanelServiceBackgroundJob -ServiceName $name -Action 'start-debug'
                }
                'restart' {
                    Add-MeisPanelEvent ($eventLabel + ' (background)')
                    Start-PanelServiceBackgroundJob -ServiceName $name -Action 'restart'
                }
                'build' {
                    $modeLabel = [string]$req.QueryString.Get('mode')
                    if ([string]::IsNullOrWhiteSpace($modeLabel)) { $modeLabel = 'quick' }
                    Add-MeisPanelEvent ('BUILD ' + $name + ' (background, mode=' + $modeLabel + ')')
                    Start-PanelServiceBackgroundJob -ServiceName $name -Action 'build' -BuildMode $modeLabel
                }
                'reload-classes' {
                    # 与自动热加载一致：后台执行，避免同步堵死 HttpListener（状态轮询超时）
                    Add-MeisPanelEvent ($eventLabel + ' (background)')
                    Start-PanelServiceBackgroundJob -ServiceName $name -Action 'reload-classes'
                }
            }
            Write-JsonResponse -Response $res -Data $r
            return
        }
        if ($path -match "^/api/service/([a-z0-9-]+)/restart-debug$") {
            $name = $Matches[1]
            Add-MeisPanelEvent ("RESTART-DEBUG " + $name + ' (background)')
            $r = Start-PanelServiceBackgroundJob -ServiceName $name -Action 'restart' -DoEnableJdwp:$true
            Write-JsonResponse -Response $res -Data $r
            return
        }
    }

    Write-HttpResponse -Response $res -StatusCode 404 -Body 'Not Found'
}

$prefix = "http://localhost:$Port/"

function Get-DevPanelProcesses {
    $self = $PID
    Get-CimInstance Win32_Process -Filter "Name='powershell.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -like '*dev-panel.ps1*' -and $_.ProcessId -ne $self }
}

function Stop-StaleDevPanel {
    $stale = @(Get-DevPanelProcesses)
    foreach ($p in $stale) {
        Write-Host "Stopping stale dev panel PID $($p.ProcessId) ..." -ForegroundColor Yellow
        Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
    }
    if ($stale.Count -gt 0) {
        Start-Sleep -Seconds 2
    }
    return $stale.Count
}

function Test-DevPanelPortBusy {
    return Test-MeisPortListening -Port $Port
}

function Test-DevPanelRunning {
    try {
        $resp = Invoke-WebRequest -UseBasicParsing "$prefix/api/status" -TimeoutSec 2
        return $resp.StatusCode -eq 200
    } catch {
        return $false
    }
}

if (Test-DevPanelRunning) {
    Write-Host "MEIS Dev Panel already running: $prefix" -ForegroundColor Yellow
    if (-not $NoBrowser) { Start-PanelBrowser $prefix }
    exit 0
}

if ((@(Get-DevPanelProcesses)).Count -gt 0 -or (Test-DevPanelPortBusy)) {
    Write-Host "Port $Port is busy but panel API is not responding - recycling stale instance ..." -ForegroundColor Yellow
    Stop-StaleDevPanel | Out-Null
}

$listener = New-Object System.Net.HttpListener
$listener.Prefixes.Add($prefix)

try {
    $listener.Start()
} catch {
    if (Test-DevPanelRunning) {
        Write-Host "MEIS Dev Panel already running: $prefix" -ForegroundColor Yellow
        if (-not $NoBrowser) { Start-PanelBrowser $prefix }
        exit 0
    }
    Write-Host "Port $Port bind failed, retrying after cleanup ..." -ForegroundColor Yellow
    Stop-StaleDevPanel | Out-Null
    Start-Sleep -Seconds 2
    $listener = New-Object System.Net.HttpListener
    $listener.Prefixes.Add($prefix)
    try {
        $listener.Start()
    } catch {
        throw "Cannot bind ${prefix} - $($_.Exception.Message). Try: Get-Process powershell | Where CommandLine -like '*dev-panel*' | Stop-Process -Force"
    }
}

$script:DevPanelListener = $listener
Initialize-PanelSourceWatchers

Write-Host "MEIS Dev Panel: $prefix" -ForegroundColor Cyan
Write-Host 'Press Ctrl+C to stop the panel server.' -ForegroundColor DarkGray
Write-Host 'Or run: powershell -File scripts\stop-dev-panel.ps1' -ForegroundColor DarkGray

if (-not $NoBrowser) {
    Start-PanelBrowser $prefix
}

try {
    while ($listener.IsListening) {
        try {
            $ctx = $listener.GetContext()
        } catch {
            break
        }
        Invoke-PanelRequestSafe -Context $ctx
    }
} finally {
    Stop-PanelSourceWatchers
    try { if ($listener.IsListening) { $listener.Stop() } } catch { }
    try { $listener.Close() } catch { }
    $script:DevPanelListener = $null
}
