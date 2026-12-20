# MEIS read-only scan: health + API smoke + optional Web crawl + schema/field gap.
# Writes reports/scan-<timestamp>/report.json and report.html
param(
    [string]$GatewayUrl = 'http://127.0.0.1:8080',
    [string]$WebUrl = 'http://localhost:5173',
    [string]$TenantCode = 'demo',
    [string]$Username = 'admin',
    [string]$Password = 'admin123',
    [string]$Schema = 'tenant_demo',
    [string]$Psql = 'D:\Program Files\PostgreSQL\18\bin\psql.exe',
    [switch]$SkipUi,
    [int]$MaxMenus = 200
)

$ErrorActionPreference = 'Continue'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$outDir = Join-Path $root "reports\scan-$stamp"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$issues = New-Object System.Collections.Generic.List[object]
function Add-Issue($Severity, $Area, $Code, $Message) {
    $issues.Add([pscustomobject]@{ severity = $Severity; area = $Area; code = $Code; message = $Message })
}

function Write-Utf8NoBom([string]$Path, [string]$Text) {
    [System.IO.File]::WriteAllText($Path, $Text, [Text.UTF8Encoding]::new($false))
}

function Invoke-Json {
    param($Method, $Url, $Headers, $Body)
    $req = $null
    $resp = $null
    try {
        $req = [System.Net.HttpWebRequest]::Create($Url)
        $req.Method = $Method
        $req.Timeout = 20000
        $req.Accept = 'application/json'
        if ($Headers) {
            foreach ($k in @($Headers.Keys)) {
                if ($k -eq 'Content-Type') { continue }
                $req.Headers[$k] = [string]$Headers[$k]
            }
        }
        if ($Body) {
            $payload = [Text.Encoding]::UTF8.GetBytes([string]$Body)
            $req.ContentType = 'application/json; charset=utf-8'
            $req.ContentLength = $payload.Length
            $stream = $req.GetRequestStream()
            $stream.Write($payload, 0, $payload.Length)
            $stream.Close()
        }
        $resp = $req.GetResponse()
        $reader = New-Object System.IO.StreamReader($resp.GetResponseStream(), [Text.Encoding]::UTF8)
        $text = $reader.ReadToEnd()
        $reader.Close()
        if ([string]::IsNullOrWhiteSpace($text)) { return @{} }
        return $text | ConvertFrom-Json
    } catch [System.Net.WebException] {
        $detail = $_.Exception.Message
        $status = $null
        if ($_.Exception.Response) {
            $status = [int]$_.Exception.Response.StatusCode
            try {
                $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream(), [Text.Encoding]::UTF8)
                $detail = $reader.ReadToEnd()
                $reader.Close()
            } catch { }
        }
        return @{ __error = $detail; __status = $status }
    } catch {
        return @{ __error = $_.Exception.Message }
    } finally {
        if ($resp) { $resp.Close() }
    }
}

function Test-Col($Table, $Col) {
    return $cols.ContainsKey($Table) -and $cols[$Table].Contains($Col)
}

function Get-SchemaFieldMap([string[]]$Files) {
    $map = @{}
    foreach ($file in $Files) {
        if (-not (Test-Path $file)) { continue }
        $text = Get-Content $file -Raw -Encoding UTF8
        $current = $null
        foreach ($line in ($text -split "`n")) {
            if ($line -match '^\s{2}([a-z0-9_]+):\s*\[') {
                $current = $Matches[1]
                if (-not $map.ContainsKey($current)) { $map[$current] = New-Object 'System.Collections.Generic.HashSet[string]' }
            } elseif ($current -and $line -match "prop:\s*'([^']+)'") {
                [void]$map[$current].Add($Matches[1])
            } elseif ($line -match '^\s{2}\],?\s*$') {
                $current = $null
            }
        }
    }
    return $map
}

# --- health ---
$healthOut = & powershell -NoProfile -File (Join-Path $PSScriptRoot 'health-check.ps1') -GatewayUrl $GatewayUrl 2>&1 | Out-String
$healthOk = $LASTEXITCODE -eq 0
if (-not $healthOk) { Add-Issue 'error' 'health' 'HEALTH_FAIL' '服务健康检查未全部通过，详见 health.txt' }
Write-Utf8NoBom (Join-Path $outDir 'health.txt') $healthOut

# --- login ---
$loginBody = (@{ tenantCode = $TenantCode; username = $Username; password = $Password } | ConvertTo-Json -Compress)
$login = Invoke-Json POST "$GatewayUrl/api/auth/login" @{} $loginBody
if (-not $login.data.token) {
    Add-Issue 'error' 'api' 'LOGIN_FAIL' "登录失败: $($login.message) $($login.__error)"
    $report = [ordered]@{ generatedAt = (Get-Date).ToString('s'); healthOk = $healthOk; issues = $issues }
    Write-Utf8NoBom (Join-Path $outDir 'report.json') ($report | ConvertTo-Json -Depth 8)
    Write-Host "Scan aborted. Report: $outDir"
    exit 1
}

$authHeaders = @{
    Authorization     = "Bearer $($login.data.token)"
    'X-Tenant-Id'     = [string]$login.data.tenantId
    'X-Tenant-Schema' = [string]$login.data.schemaName
    'X-User-Id'       = [string]$login.data.userId
    'X-Username'      = [string]$login.data.username
}

# --- menus ---
$menuUrl = "$GatewayUrl/api/system/menus/effective?tenantId=$($login.data.tenantId)&schema=$($login.data.schemaName)&userId=$($login.data.userId)"
$menuResp = Invoke-Json GET $menuUrl $authHeaders
$flatMenus = New-Object System.Collections.Generic.List[object]
function Walk-Groups($groups) {
    foreach ($g in @($groups)) {
        foreach ($it in @($g.items)) {
            if ($it.path -and $it.title) { $flatMenus.Add([pscustomobject]@{ title = [string]$it.title; path = [string]$it.path }) }
        }
        if ($g.groups) { Walk-Groups $g.groups }
    }
}
foreach ($mod in @($menuResp.data)) {
    if ($mod.path -and $mod.title) { $flatMenus.Add([pscustomobject]@{ title = [string]$mod.title; path = [string]$mod.path }) }
    Walk-Groups $mod.groups
}
$menus = @($flatMenus | Sort-Object path -Unique)
if (-not $menus -or $menus.Count -eq 0) { Add-Issue 'error' 'api' 'MENU_EMPTY' '有效菜单为空' }

# --- page registry list APIs ---
$registryPath = Join-Path $root 'meis-web\src\config\pageRegistry.ts'
$registryText = Get-Content $registryPath -Raw -Encoding UTF8
$listApis = @([regex]::Matches($registryText, "listPageUrl:\s*'([^']+)'") | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique)
$apiResults = New-Object System.Collections.Generic.List[object]
foreach ($api in $listApis) {
    $sep = if ($api.Contains('?')) { '&' } else { '?' }
    $url = "$GatewayUrl/api$api${sep}page=1&size=5"
    $resp = Invoke-Json GET $url $authHeaders
    $ok = $false
    $count = $null
    $msg = ''
    if ($resp.__error) {
        $msg = $resp.__error
        Add-Issue 'error' 'api' 'LIST_HTTP' "$api -> $msg"
    } elseif ($null -ne $resp.code -and [int]$resp.code -ne 0) {
        $msg = [string]$resp.message
        Add-Issue 'error' 'api' 'LIST_BIZ' "$api -> $msg"
    } else {
        $ok = $true
        $data = $resp.data
        if ($null -ne $data.records) { $count = @($data.records).Count }
        elseif ($null -ne $data.list) { $count = @($data.list).Count }
        elseif ($data -is [System.Array]) { $count = @($data).Count }
    }
    $apiResults.Add([pscustomobject]@{ api = $api; ok = $ok; sampleCount = $count; message = $msg })
}

# --- DEMO-HIST-004 生命周期引用边（只读） ---
$lifeCheck = [ordered]@{ ok = $false; message = '' }
try {
    if (-not (Test-Path $Psql)) { $Psql = 'psql' }
    $env:PGPASSWORD = 'med123456'
    $devId = (& $Psql -h 127.0.0.1 -p 5432 -U med -d meis -t -A -c "SET search_path TO $Schema; SELECT id FROM medical_device WHERE device_code='DEMO-HIST-004' AND COALESCE(is_deleted,0)=0 LIMIT 1;" | Select-Object -Last 1)
    $devId = [string]$devId
    $devId = $devId.Trim()
    if (-not $devId) {
        $lifeCheck.message = '未找到 DEMO-HIST-004'
        Add-Issue 'error' 'api' 'LIFE_DEVICE' $lifeCheck.message
    } else {
        $life = Invoke-Json GET "$GatewayUrl/api/asset/device/$devId/lifecycle" $authHeaders
        if ($life.__error -or ($null -ne $life.code -and [int]$life.code -ne 0)) {
            $lifeCheck.message = "生命周期接口失败: $($life.message) $($life.__error)"
            Add-Issue 'error' 'api' 'LIFE_HTTP' $lifeCheck.message
        } else {
            $nodes = @($life.data.nodes)
            $edges = @($life.data.edges)
            $apply = @($nodes | Where-Object { $_.stage -eq 'apply_confirm' })
            $refApply = @($edges | Where-Object { $_.edgeType -eq 'ref_apply' })
            $restartPack = @($edges | Where-Object { $_.edgeType -eq 'restart_pack' })
            $restartBid = @($edges | Where-Object { $_.edgeType -eq 'restart_bid' })
            $restartAccept = @($edges | Where-Object { $_.edgeType -eq 'restart_accept' })
            $applyKeys = @($apply | ForEach-Object { [string]$_.nodeKey })
            $badDir = @($refApply | Where-Object { $applyKeys -notcontains [string]$_.fromKey })
            $endKeys = @($nodes | Where-Object { @('failed_bid','rejected','voided','cancelled','ended') -contains [string]$_.result } | ForEach-Object { [string]$_.nodeKey })
            $fromEnd = @($edges | Where-Object { $endKeys -contains [string]$_.fromKey })
            if ($apply.Count -lt 1) {
                $lifeCheck.message = '生命周期缺少申请确认节点'
                Add-Issue 'error' 'api' 'LIFE_APPLY' $lifeCheck.message
            } elseif ($refApply.Count -lt 2) {
                $lifeCheck.message = "申请确认分叉边不足 2 条，实际 $($refApply.Count)"
                Add-Issue 'error' 'api' 'LIFE_FANOUT' $lifeCheck.message
            } elseif ($badDir.Count -gt 0) {
                $lifeCheck.message = 'ref_apply 方向不是申请确认→组包'
                Add-Issue 'error' 'api' 'LIFE_DIR' $lifeCheck.message
            } elseif ($restartPack.Count -lt 1) {
                $lifeCheck.message = '缺少原链组包到新链组包的重开边'
                Add-Issue 'error' 'api' 'LIFE_RESTART_PACK' $lifeCheck.message
            } elseif ($restartBid.Count -lt 1) {
                $lifeCheck.message = '缺少组包锁定后再招边'
                Add-Issue 'error' 'api' 'LIFE_RESTART_BID' $lifeCheck.message
            } elseif ($restartAccept.Count -lt 1) {
                $lifeCheck.message = '缺少验收再验边'
                Add-Issue 'error' 'api' 'LIFE_RESTART_ACCEPT' $lifeCheck.message
            } elseif ($fromEnd.Count -gt 0) {
                $lifeCheck.message = '结束节点仍向外连出重开边'
                Add-Issue 'error' 'api' 'LIFE_END_FROM' $lifeCheck.message
            } else {
                $lifeCheck.ok = $true
                $lifeCheck.message = "apply=$($apply.Count) ref_apply=$($refApply.Count) restart_pack=$($restartPack.Count) restart_bid=$($restartBid.Count) restart_accept=$($restartAccept.Count)"
            }
        }
    }
} catch {
    $lifeCheck.message = $_.Exception.Message
    Add-Issue 'error' 'api' 'LIFE_EX' $lifeCheck.message
}

# --- schema baseline ---
if (-not (Test-Path $Psql)) { $Psql = 'psql' }
$env:PGPASSWORD = 'med123456'
function Invoke-Psql([string]$Sql) {
    & $Psql -h 127.0.0.1 -p 5432 -U med -d meis -t -A -F '|' -c $Sql
}

$colRows = Invoke-Psql @"
SELECT c.table_name, c.column_name
FROM information_schema.columns c
JOIN information_schema.tables t
  ON t.table_schema = c.table_schema AND t.table_name = c.table_name
WHERE c.table_schema = '$Schema' AND t.table_type = 'BASE TABLE'
ORDER BY c.table_name, c.ordinal_position;
"@
$cols = @{}
foreach ($line in @($colRows)) {
    if (-not $line) { continue }
    $p = $line.ToString().Trim().Split('|')
    if ($p.Count -lt 2) { continue }
    if (-not $cols.ContainsKey($p[0])) { $cols[$p[0]] = New-Object 'System.Collections.Generic.HashSet[string]' }
    [void]$cols[$p[0]].Add($p[1])
}
if ($cols.Count -eq 0) { Add-Issue 'error' 'schema' 'DB_EMPTY' "未能读取 schema $Schema 的列信息" }

$skipSoftDelete = @(
    'flyway_schema_history', 'sys_operation_log', 'sys_doc_change_log', 'sys_entity_change_log',
    'device_label_print_log', 'power_tag_bind_log', 'power_current_reading', 'power_monitor_record'
)
$schemaFindings = New-Object System.Collections.Generic.List[object]
foreach ($table in ($cols.Keys | Sort-Object)) {
    $c = $cols[$table]
    if ($skipSoftDelete -notcontains $table -and -not $c.Contains('is_deleted')) {
        $schemaFindings.Add([pscustomobject]@{ table = $table; kind = 'missing_is_deleted'; detail = '缺软删列 is_deleted' })
        Add-Issue 'warn' 'schema' 'NO_SOFT_DELETE' "$table 缺 is_deleted"
    }
    foreach ($pair in @(
            @{ id = 'created_by'; name = 'created_by_name' },
            @{ id = 'updated_by'; name = 'updated_by_name' },
            @{ id = 'deleted_by'; name = 'deleted_by_name' },
            @{ id = 'approved_by'; name = 'approved_by_name' },
            @{ id = 'confirmed_by'; name = 'confirmed_by_name' }
        )) {
        if ($c.Contains($pair.id) -and -not $c.Contains($pair.name)) {
            $schemaFindings.Add([pscustomobject]@{ table = $table; kind = 'missing_name_snapshot'; detail = "$($pair.id) 无 $($pair.name)" })
            Add-Issue 'warn' 'schema' 'NO_NAME' "$table.$($pair.id) 缺姓名快照 $($pair.name)"
        }
    }
    if ($c.Contains('create_channel') -and -not $c.Contains('update_channel')) {
        $schemaFindings.Add([pscustomobject]@{ table = $table; kind = 'missing_update_channel'; detail = '有 create_channel 无 update_channel' })
        Add-Issue 'info' 'schema' 'NO_UPDATE_CHANNEL' "$table 有制单途径无修改途径"
    }
}

$auditTables = @(
    'purchase_plan', 'purchase_project', 'purchase_contract', 'purchase_acceptance', 'purchase_package',
    'purchase_bid', 'purchase_front_stage', 'purchase_pre_device', 'contract_payment', 'medical_device',
    'device_entry', 'device_outbound', 'asset_transfer', 'inventory_check', 'device_return',
    'device_goods_return', 'device_scrap'
)
foreach ($table in $auditTables) {
    if (-not $cols.ContainsKey($table)) { continue }
    if (-not $cols[$table].Contains('record_mode')) {
        Add-Issue 'warn' 'schema' 'NO_RECORD_MODE' "$table 缺 record_mode"
        $schemaFindings.Add([pscustomobject]@{ table = $table; kind = 'missing_record_mode'; detail = '缺发生方式' })
    }
}

# --- field gap: DB vs baseline vs schema ---
$schemaFields = Get-SchemaFieldMap @(
    (Join-Path $root 'meis-web\src\config\businessSchemas.ts'),
    (Join-Path $root 'meis-web\src\config\pageSchemas.ts')
)

$baseline = Get-Content (Join-Path $PSScriptRoot 'scan\field-baseline.json') -Raw -Encoding UTF8 | ConvertFrom-Json
$fieldGaps = New-Object System.Collections.Generic.List[object]
$skipSchemaCols = @(
    'id', 'is_deleted', 'created_at', 'updated_at', 'deleted_at',
    'created_by', 'updated_by', 'deleted_by', 'password_hash', 'permissions',
    'preferences', 'extension_data', 'role_ids', 'wx_openid', 'last_login_ip', 'avatar_url'
)
$projectionTables = @('ops_maintain_device', 'ops_inspect_device', 'ops_pm_device', 'shared_device')

foreach ($table in ($schemaFields.Keys | Sort-Object)) {
    if ($cols.ContainsKey($table)) { continue }
    if ($projectionTables -contains $table) {
        $fieldGaps.Add([pscustomobject]@{
                table = $table; field = '*'; label = $table; kind = 'child'
                gapType = 'child_preferred'; reason = '列表投影对象，数据来自台账或关联从表，不必再建同名主表'
            })
        continue
    }
    $fieldGaps.Add([pscustomobject]@{
            table = $table; field = '*'; label = $table; kind = 'column'
            gapType = 'table_missing'; reason = 'Web Schema 有对象，库中无同名表'
        })
}

foreach ($tableProp in $baseline.tables.PSObject.Properties) {
    $table = $tableProp.Name
    foreach ($item in @($tableProp.Value)) {
        $names = @([string]$item.field)
        if ($item.aliases) { $names += @($item.aliases) }
        $hit = $null
        foreach ($n in $names) {
            if (Test-Col $table $n) { $hit = $n; break }
        }
        if (-not $hit) {
            $fieldGaps.Add([pscustomobject]@{
                    table = $table; field = $item.field; label = $item.label; kind = $item.kind
                    gapType = 'db_missing'; reason = $item.reason
                })
        } elseif ($schemaFields.ContainsKey($table) -and -not $schemaFields[$table].Contains($hit) -and -not $schemaFields[$table].Contains([string]$item.field)) {
            $fieldGaps.Add([pscustomobject]@{
                    table = $table; field = $hit; label = $item.label; kind = 'schema'
                    gapType = 'schema_unlisted'; reason = "库表有列 $hit，Web Schema 未挂此字段"
                })
        }
    }
}

foreach ($child in @($baseline.childPreferred)) {
    $fieldGaps.Add([pscustomobject]@{
            table = [string]$child.object; field = '-'; label = [string]$child.object; kind = 'child'
            gapType = 'child_preferred'; reason = [string]$child.reason
        })
}

foreach ($table in ($schemaFields.Keys | Sort-Object)) {
    if (-not $cols.ContainsKey($table)) { continue }
    foreach ($col in ($cols[$table] | Sort-Object)) {
        if ($skipSchemaCols -contains $col) { continue }
        if ($col -match '_id$') { continue }
        if ($col -match '_by_name$') { continue }
        if ($schemaFields[$table].Contains($col)) { continue }
        $already = $false
        foreach ($g in $fieldGaps) {
            if ($g.table -eq $table -and $g.field -eq $col) { $already = $true; break }
        }
        if ($already) { continue }
        $fieldGaps.Add([pscustomobject]@{
                table = $table; field = $col; label = $col; kind = 'schema'
                gapType = 'schema_unlisted'; reason = '库表有列，Web Schema 未挂此字段'
            })
    }
}

# --- UI crawl ---
$ui = $null
if (-not $SkipUi) {
    $scanDir = Join-Path $PSScriptRoot 'scan'
    if (-not (Test-Path (Join-Path $scanDir 'node_modules\playwright'))) {
        Push-Location $scanDir
        $env:PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD = '1'
        npm install --omit=dev
        Pop-Location
    }
    $menuSlice = @($menus | Select-Object -First $MaxMenus)
    $menuPayload = @{
        webUrl     = $WebUrl
        tenantCode = $TenantCode
        username   = $Username
        password   = $Password
        maxMenus   = $MaxMenus
        menus      = $menuSlice
    }
    $menuFile = Join-Path $outDir 'menus.json'
    $uiFile = Join-Path $outDir 'ui.json'
    Write-Utf8NoBom $menuFile ($menuPayload | ConvertTo-Json -Depth 6)
    Push-Location $scanDir
    node .\crawl-web.mjs $menuFile $uiFile
    $uiExit = $LASTEXITCODE
    Pop-Location
    if ($uiExit -ne 0 -or -not (Test-Path $uiFile)) {
        Add-Issue 'error' 'web' 'CRAWL_FAIL' 'Web 菜单爬取失败，可加 -SkipUi 先看 API/库表报告'
    } else {
        $ui = Get-Content $uiFile -Raw -Encoding UTF8 | ConvertFrom-Json
        foreach ($it in @($ui.issues)) {
            Add-Issue $it.severity 'web' $it.code "$($it.page): $($it.message)"
        }
        $menuPayload.password = $null
        Write-Utf8NoBom $menuFile ($menuPayload | ConvertTo-Json -Depth 6)
    }
}

$errorCount = @($issues | Where-Object { $_.severity -eq 'error' }).Count
$warnCount = @($issues | Where-Object { $_.severity -eq 'warn' }).Count
$infoCount = @($issues | Where-Object { $_.severity -eq 'info' }).Count
$dbMissing = @($fieldGaps | Where-Object { $_.gapType -eq 'db_missing' }).Count
$schemaUnlisted = @($fieldGaps | Where-Object { $_.gapType -eq 'schema_unlisted' }).Count
$childPreferred = @($fieldGaps | Where-Object { $_.gapType -eq 'child_preferred' }).Count
$tableMissing = @($fieldGaps | Where-Object { $_.gapType -eq 'table_missing' }).Count

$report = [ordered]@{
    generatedAt    = (Get-Date).ToString('s')
    healthOk       = $healthOk
    menuCount      = @($menus).Count
    apiCount       = $apiResults.Count
    apiFail        = @($apiResults | Where-Object { -not $_.ok }).Count
    lifecycleCheck = $lifeCheck
    schemaFindings = $schemaFindings
    fieldGaps      = $fieldGaps
    ui             = $ui
    issues         = $issues
    summary        = @{
        error = $errorCount; warn = $warnCount; info = $infoCount
        dbMissing = $dbMissing; schemaUnlisted = $schemaUnlisted
        childPreferred = $childPreferred; tableMissing = $tableMissing
    }
}
Write-Utf8NoBom (Join-Path $outDir 'report.json') ($report | ConvertTo-Json -Depth 10)

function HtmlEnc([string]$s) {
    if ($null -eq $s) { return '' }
    return ($s -replace '&', '&amp;' -replace '<', '&lt;' -replace '>', '&gt;')
}

$rows = ($issues | ForEach-Object {
        "<tr class='$($_.severity)'><td>$(HtmlEnc $_.severity)</td><td>$(HtmlEnc $_.area)</td><td>$(HtmlEnc $_.code)</td><td>$(HtmlEnc $_.message)</td></tr>"
    }) -join "`n"
$gapRows = ($fieldGaps | ForEach-Object {
        "<tr><td>$(HtmlEnc $_.table)</td><td>$(HtmlEnc $_.field)</td><td>$(HtmlEnc $_.label)</td><td>$(HtmlEnc $_.gapType)</td><td>$(HtmlEnc $_.kind)</td><td>$(HtmlEnc $_.reason)</td></tr>"
    }) -join "`n"
$apiRows = ($apiResults | ForEach-Object {
        $st = if ($_.ok) { 'OK' } else { 'FAIL' }
        "<tr><td>$st</td><td>$(HtmlEnc $_.api)</td><td>$($_.sampleCount)</td><td>$(HtmlEnc $_.message)</td></tr>"
    }) -join "`n"
$schemaRows = ($schemaFindings | ForEach-Object {
        "<tr><td>$(HtmlEnc $_.table)</td><td>$(HtmlEnc $_.kind)</td><td>$(HtmlEnc $_.detail)</td></tr>"
    }) -join "`n"

$gapMd = New-Object System.Text.StringBuilder
[void]$gapMd.AppendLine('# 全对象缺字段扫描清单')
[void]$gapMd.AppendLine('')
[void]$gapMd.AppendLine("生成时间 $($report.generatedAt)。本批只出清单，不加列。")
[void]$gapMd.AppendLine('')
[void]$gapMd.AppendLine("库表缺失 $dbMissing；Schema 未挂 $schemaUnlisted；建议从表 $childPreferred；Schema 无对应表 $tableMissing。")
[void]$gapMd.AppendLine('')
foreach ($type in @('db_missing', 'schema_unlisted', 'child_preferred', 'table_missing')) {
    [void]$gapMd.AppendLine("## $type")
    [void]$gapMd.AppendLine('')
    [void]$gapMd.AppendLine('| 对象 | 字段 | 名称 | 建议 | 说明 |')
    [void]$gapMd.AppendLine('|------|------|------|------|------|')
    foreach ($g in @($fieldGaps | Where-Object { $_.gapType -eq $type })) {
        $reason = ([string]$g.reason) -replace '\|', '/'
        [void]$gapMd.AppendLine("| $($g.table) | $($g.field) | $($g.label) | $($g.kind) | $reason |")
    }
    [void]$gapMd.AppendLine('')
}
Write-Utf8NoBom (Join-Path $outDir 'field-gap.md') $gapMd.ToString()

$html = @"
<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8"><title>MEIS 只读扫描 $stamp</title>
<style>
body{font-family:Segoe UI,Microsoft YaHei,sans-serif;margin:24px;color:#222}
h1{font-size:20px} table{border-collapse:collapse;width:100%;margin:12px 0 24px}
th,td{border:1px solid #ddd;padding:6px 8px;font-size:13px;text-align:left}
th{background:#f5f7fa} .error{background:#fff1f0} .warn{background:#fffbe6} .info{background:#f6ffed}
.muted{color:#666}
</style></head><body>
<h1>MEIS 只读扫描报告</h1>
<p class="muted">生成时间 $($report.generatedAt)　健康 $(if($healthOk){'通过'}else{'未通过'})　菜单 $(@($menus).Count)　API $($apiResults.Count)（失败 $($report.apiFail)）　生命周期 $(if($lifeCheck.ok){'通过'}else{'未通过'})　问题 error=$errorCount warn=$warnCount info=$infoCount</p>
<p class="muted">DEMO-HIST-004 采购轴：$([string]$lifeCheck.message)</p>
<p class="muted">缺字段：库表缺失 $dbMissing　Schema 未挂 $schemaUnlisted　建议从表 $childPreferred　无对应表 $tableMissing。清单见 field-gap.md。</p>
<h2>问题清单</h2>
<table><thead><tr><th>级别</th><th>层面</th><th>代码</th><th>说明</th></tr></thead><tbody>
$rows
</tbody></table>
<h2>库表基线</h2>
<table><thead><tr><th>表</th><th>类型</th><th>说明</th></tr></thead><tbody>
$schemaRows
</tbody></table>
<h2>缺字段 / Schema 未挂</h2>
<table><thead><tr><th>对象</th><th>字段</th><th>名称</th><th>类型</th><th>建议</th><th>说明</th></tr></thead><tbody>
$gapRows
</tbody></table>
<h2>列表 API 冒烟</h2>
<table><thead><tr><th>结果</th><th>接口</th><th>本页条数</th><th>说明</th></tr></thead><tbody>
$apiRows
</tbody></table>
<p class="muted">只读扫描，不替代 Maven 单测。明细见同目录 report.json。</p>
</body></html>
"@
Write-Utf8NoBom (Join-Path $outDir 'report.html') $html

Write-Host "Scan finished: $outDir"
Write-Host "error=$errorCount warn=$warnCount info=$infoCount apiFail=$($report.apiFail) dbMissing=$dbMissing schemaUnlisted=$schemaUnlisted"
if ($errorCount -gt 0) { exit 2 } else { exit 0 }
