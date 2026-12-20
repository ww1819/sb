# MEIS write API smoke on tenant_test only.
# Login -> create draft -> read -> update -> soft delete for dept / purchase plan / device / repair draft.
# Writes reports/write-e2e-<timestamp>/report.json and report.html
param(
    [string]$GatewayUrl = 'http://127.0.0.1:8080',
    [string]$TenantCode = 'test',
    [string]$Username = 'admin',
    [string]$Password = 'admin123',
    [string]$Schema = 'tenant_test'
)

$ErrorActionPreference = 'Continue'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$outDir = Join-Path $root "reports\write-e2e-$stamp"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$issues = New-Object System.Collections.Generic.List[object]
$cases = New-Object System.Collections.Generic.List[object]
$created = @{
    repairIds = New-Object System.Collections.Generic.List[string]
    planIds   = New-Object System.Collections.Generic.List[string]
    deviceIds = New-Object System.Collections.Generic.List[string]
    deptIds   = New-Object System.Collections.Generic.List[string]
}

function Add-Issue($Severity, $Area, $Code, $Message) {
    $issues.Add([pscustomobject]@{ severity = $Severity; area = $Area; code = $Code; message = $Message })
}

function Add-Case($Name, $Ok, $Detail) {
    $cases.Add([pscustomobject]@{ name = $Name; ok = [bool]$Ok; detail = [string]$Detail })
    if (-not $Ok) { Add-Issue 'error' 'e2e' $Name $Detail }
}

function Write-Utf8NoBom([string]$Path, [string]$Text) {
    [System.IO.File]::WriteAllText($Path, $Text, [Text.UTF8Encoding]::new($false))
}

function ConvertTo-MeisJson($Obj) {
    if ($null -eq $Obj) { return $null }
    if ($Obj -is [string]) { return [string]$Obj }
    $json = ConvertTo-Json -InputObject $Obj -Depth 12 -Compress
    if ([string]::IsNullOrWhiteSpace($json)) { return $json }
    # PowerShell 5 may unwrap a single-element array into an object.
    $m = [regex]::Match($json, '"items"\s*:\s*\{')
    if ($m.Success) {
        $start = $m.Index + $m.Length - 1
        $depth = 0
        $end = -1
        for ($i = $start; $i -lt $json.Length; $i++) {
            $ch = $json[$i]
            if ($ch -eq '{') { $depth++ }
            elseif ($ch -eq '}') {
                $depth--
                if ($depth -eq 0) { $end = $i; break }
            }
        }
        if ($end -ge 0) {
            $json = $json.Substring(0, $m.Index) + '"items":[' + $json.Substring($start, $end - $start + 1) + ']' + $json.Substring($end + 1)
        }
    }
    return $json
}

function Invoke-Json {
    param($Method, $Url, $Headers, $Body)
    $req = $null
    $resp = $null
    try {
        $req = [System.Net.HttpWebRequest]::Create($Url)
        $req.Method = $Method
        $req.Timeout = 30000
        $req.Accept = 'application/json'
        if ($Headers) {
            foreach ($k in @($Headers.Keys)) {
                if ($k -eq 'Content-Type') { continue }
                $req.Headers[$k] = [string]$Headers[$k]
            }
        }
        if ($null -ne $Body -and [string]$Body -ne '') {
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
        if ([string]::IsNullOrWhiteSpace($text)) { return @{ success = $true; code = 0 } }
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

function Test-ApiOk($Resp) {
    if ($null -eq $Resp) { return $false }
    if ($Resp.__error) { return $false }
    if ($null -ne $Resp.code -and [int]$Resp.code -ne 0) { return $false }
    if ($null -ne $Resp.success -and -not [bool]$Resp.success) { return $false }
    return $true
}

function Get-ApiError($Resp) {
    if ($null -eq $Resp) { return 'empty response' }
    if ($Resp.__error) { return [string]$Resp.__error }
    if ($Resp.message) { return [string]$Resp.message }
    return 'request failed'
}

function Invoke-Api {
    param($Method, $Path, $Body)
    $json = $null
    if ($PSBoundParameters.ContainsKey('Body')) {
        try {
            $json = ConvertTo-MeisJson $Body
        } catch {
            return @{ __error = "JSON serialize failed: $($_.Exception.Message)" }
        }
        if ([string]::IsNullOrWhiteSpace($json)) {
            return @{ __error = 'JSON serialize produced empty body' }
        }
    }
    return Invoke-Json $Method "$GatewayUrl/api$Path" $authHeaders $json
}

function Get-PageRecords($Resp) {
    if (-not (Test-ApiOk $Resp)) { return @() }
    $data = $Resp.data
    if ($null -eq $data) { return @() }
    if ($null -ne $data.records) { return @($data.records) }
    if ($null -ne $data.list) { return @($data.list) }
    if ($data -is [System.Array]) { return @($data) }
    return @()
}

function Test-Gone($Resp) {
    if ($Resp.__error) {
        $status = 0
        if ($Resp.__status) { $status = [int]$Resp.__status }
        if ($status -eq 404) { return $true }
        $text = [string]$Resp.__error
        if ($text -match 'not found|不存在|404') { return $true }
        return $false
    }
    if ($null -ne $Resp.code -and [int]$Resp.code -eq 404) { return $true }
    if ((Test-ApiOk $Resp) -and ($null -eq $Resp.data)) { return $true }
    return $false
}

function Write-ReportAndExit([int]$Code) {
    $errorCount = @($issues | Where-Object { $_.severity -eq 'error' }).Count
    $passCount = @($cases | Where-Object { $_.ok }).Count
    $failCount = @($cases | Where-Object { -not $_.ok }).Count
    $report = [ordered]@{
        generatedAt = (Get-Date).ToString('s')
        tenantCode  = $TenantCode
        schema      = $Schema
        gatewayUrl  = $GatewayUrl
        cases       = $cases
        issues      = $issues
        summary     = @{ error = $errorCount; pass = $passCount; fail = $failCount }
    }
    Write-Utf8NoBom (Join-Path $outDir 'report.json') ($report | ConvertTo-Json -Depth 8)
    function HtmlEnc([string]$s) {
        if ($null -eq $s) { return '' }
        return ($s -replace '&', '&amp;' -replace '<', '&lt;' -replace '>', '&gt;')
    }
    $caseRows = ($cases | ForEach-Object {
            $st = if ($_.ok) { 'PASS' } else { 'FAIL' }
            "<tr class='$st'><td>$st</td><td>$(HtmlEnc $_.name)</td><td>$(HtmlEnc $_.detail)</td></tr>"
        }) -join "`n"
    $issueRows = ($issues | ForEach-Object {
            "<tr class='$($_.severity)'><td>$(HtmlEnc $_.severity)</td><td>$(HtmlEnc $_.area)</td><td>$(HtmlEnc $_.code)</td><td>$(HtmlEnc $_.message)</td></tr>"
        }) -join "`n"
    $html = @"
<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8"><title>MEIS 写操作冒烟 $stamp</title>
<style>body{font-family:sans-serif;margin:24px} table{border-collapse:collapse;width:100%;margin:12px 0} td,th{border:1px solid #ccc;padding:6px 8px;text-align:left} .FAIL,.error{background:#fdecea} .PASS{background:#e8f5e9}</style>
</head><body>
<h1>MEIS 测试租户 API 写冒烟</h1>
<p>时间 $($report.generatedAt)　租户 $TenantCode / $Schema　通过 $passCount　失败 $failCount　错误 $errorCount</p>
<h2>用例</h2>
<table><tr><th>结果</th><th>用例</th><th>说明</th></tr>
$caseRows
</table>
<h2>问题</h2>
<table><tr><th>级别</th><th>区域</th><th>代码</th><th>说明</th></tr>
$issueRows
</table>
</body></html>
"@
    Write-Utf8NoBom (Join-Path $outDir 'report.html') $html
    Write-Host "Write E2E report: $outDir  pass=$passCount fail=$failCount error=$errorCount"
    exit $Code
}

if ($TenantCode -ne 'test' -or $Schema -ne 'tenant_test') {
    Add-Issue 'error' 'guard' 'TENANT_GUARD' "写冒烟只允许 tenant_test，当前 TenantCode=$TenantCode Schema=$Schema"
    Write-ReportAndExit 1
}

$loginBody = (@{ tenantCode = $TenantCode; username = $Username; password = $Password } | ConvertTo-Json -Compress)
$login = Invoke-Json POST "$GatewayUrl/api/auth/login" @{} $loginBody
if (-not $login.data.token) {
    Add-Issue 'error' 'api' 'LOGIN_FAIL' "登录失败: $($login.message) $($login.__error)"
    Write-ReportAndExit 1
}
if ([string]$login.data.schemaName -ne 'tenant_test') {
    Add-Issue 'error' 'guard' 'SCHEMA_GUARD' "登录 Schema 不是 tenant_test: $($login.data.schemaName)"
    Write-ReportAndExit 1
}

$authHeaders = @{
    Authorization     = "Bearer $($login.data.token)"
    'X-Tenant-Id'     = [string]$login.data.tenantId
    'X-Tenant-Schema' = [string]$login.data.schemaName
    'X-User-Id'       = [string]$login.data.userId
    'X-Username'      = [string]$login.data.username
}
$userId = [string]$login.data.userId

function Get-AllPlanRows {
    $all = New-Object System.Collections.Generic.List[object]
    $page = 1
    while ($true) {
        $resp = Invoke-Api GET "/purchase/plan/page?page=$page&size=200"
        $rows = @(Get-PageRecords $resp)
        foreach ($r in $rows) { $all.Add($r) }
        if ($rows.Count -lt 200) { break }
        $page++
        if ($page -gt 20) { break }
    }
    return $all.ToArray()
}

function Remove-E2eLeftovers([string]$Phase) {
    $repairResp = Invoke-Api GET '/repair/workorder/page?page=1&size=200&keyword=E2E-'
    if (-not (Test-ApiOk $repairResp)) {
        Add-Case "$Phase-repair-list" $false (Get-ApiError $repairResp)
    } else {
        foreach ($row in @(Get-PageRecords $repairResp)) {
            $mark = ([string]$row.fault_description) + ' ' + ([string]$row.device_code) + ' ' + ([string]$row.device_name)
            if ($mark -notmatch 'E2E-') { continue }
            if ([string]$row.status -ne 'draft') {
                Add-Case "$Phase-repair-nondraft" $false "残留报修不是草稿: $($row.wo_no) status=$($row.status)"
                continue
            }
            $del = Invoke-Api DELETE "/repair/workorder/$($row.id)"
            if (-not (Test-ApiOk $del)) {
                Add-Case "$Phase-repair-delete" $false "清理报修失败 $($row.id): $(Get-ApiError $del)"
            }
        }
    }

    foreach ($row in @(Get-AllPlanRows)) {
        $mark = ([string]$row.remark) + ' ' + ([string]$row.device_name) + ' ' + ([string]$row.justification)
        if ($mark -notmatch 'E2E-') { continue }
        $del = Invoke-Api DELETE "/purchase/purchase_plan/$($row.id)"
        if (-not (Test-ApiOk $del)) {
            Add-Case "$Phase-plan-delete" $false "清理采购申请失败 $($row.id): $(Get-ApiError $del)"
        }
    }

    $devResp = Invoke-Api GET '/asset/device/page?page=1&size=200&device_code=E2E-'
    if (-not (Test-ApiOk $devResp)) {
        Add-Case "$Phase-device-list" $false (Get-ApiError $devResp)
    } else {
        foreach ($row in @(Get-PageRecords $devResp)) {
            if ([string]$row.device_code -notlike 'E2E-*') { continue }
            $del = Invoke-Api DELETE "/asset/device/$($row.id)"
            if (-not (Test-ApiOk $del)) {
                Add-Case "$Phase-device-delete" $false "清理台账失败 $($row.device_code): $(Get-ApiError $del)"
            }
        }
    }

    $deptResp = Invoke-Api GET '/system/departments'
    if (-not (Test-ApiOk $deptResp)) {
        Add-Case "$Phase-dept-list" $false (Get-ApiError $deptResp)
    } else {
        foreach ($row in @($deptResp.data)) {
            $code = [string]$row.dept_code
            $name = [string]$row.dept_name
            if ($code -ne 'E2E' -and $name -notlike 'E2E-*') { continue }
            $del = Invoke-Api DELETE "/system/departments/$($row.id)"
            if (-not (Test-ApiOk $del)) {
                Add-Case "$Phase-dept-delete" $false "清理科室失败 $($row.id): $(Get-ApiError $del)"
            }
        }
    }
}

function Invoke-CreatedCleanup {
    foreach ($id in @($created.repairIds)) {
        $null = Invoke-Api DELETE "/repair/workorder/$id"
    }
    foreach ($id in @($created.planIds)) {
        $null = Invoke-Api DELETE "/purchase/purchase_plan/$id"
    }
    foreach ($id in @($created.deviceIds)) {
        $null = Invoke-Api DELETE "/asset/device/$id"
    }
    foreach ($id in @($created.deptIds)) {
        $null = Invoke-Api DELETE "/system/departments/$id"
    }
}

Remove-E2eLeftovers 'preclean'
Add-Case 'preclean' (@($issues | Where-Object { $_.code -like 'preclean*' }).Count -eq 0) '已清理上次 E2E 残留'

$campusResp = Invoke-Api GET '/system/campuses'
$campusId = $null
if (Test-ApiOk $campusResp) {
    $campus = @($campusResp.data) | Select-Object -First 1
    if ($campus) { $campusId = [string]$campus.id }
}
if (-not $campusId) {
    Add-Case 'fixture-campus' $false 'tenant_test 缺少院区，无法建科室/申请'
}

$deptList = Invoke-Api GET '/system/departments'
$seedDept = $null
if (Test-ApiOk $deptList) {
    $seedDept = @($deptList.data) | Where-Object { [string]$_.dept_code -eq '001' } | Select-Object -First 1
    if (-not $seedDept) { $seedDept = @($deptList.data) | Select-Object -First 1 }
}
if (-not $seedDept) {
    Add-Case 'fixture-dept' $false 'tenant_test 缺少可用科室'
}
$seedDeptId = if ($seedDept) { [string]$seedDept.id } else { $null }

# --- 科室 ---
$deptId = $null
if ($campusId) {
    $deptBody = @{
        dept_code   = 'E2E'
        dept_name   = 'E2E-测试科室'
        campus_id   = $campusId
        is_clinical = $false
        is_active   = $true
        sort_order  = 99
        client      = 'web'
    }
    $deptCreate = Invoke-Api POST '/system/departments' $deptBody
    if (-not (Test-ApiOk $deptCreate) -or -not $deptCreate.data.id) {
        Add-Case 'dept-create' $false (Get-ApiError $deptCreate)
    } else {
        $deptId = [string]$deptCreate.data.id
        $created.deptIds.Add($deptId)
        Add-Case 'dept-create' $true "id=$deptId"
        $deptReadList = Invoke-Api GET '/system/departments'
        $deptRead = @($deptReadList.data) | Where-Object { [string]$_.id -eq $deptId } | Select-Object -First 1
        if (-not $deptRead -or [string]$deptRead.dept_name -ne 'E2E-测试科室') {
            Add-Case 'dept-read' $false '读回科室名称不符或列表未见该行'
        } else {
            Add-Case 'dept-read' $true ([string]$deptRead.dept_name)
        }
        $deptUpdBody = @{
            dept_code   = 'E2E'
            dept_name   = 'E2E-测试科室-已改'
            campus_id   = $campusId
            is_clinical = $false
            is_active   = $true
            sort_order  = 99
            client      = 'web'
        }
        $deptUpd = Invoke-Api PUT "/system/departments/$deptId" $deptUpdBody
        if (-not (Test-ApiOk $deptUpd) -or [string]$deptUpd.data.dept_name -ne 'E2E-测试科室-已改') {
            Add-Case 'dept-update' $false (Get-ApiError $deptUpd)
        } else {
            Add-Case 'dept-update' $true 'E2E-测试科室-已改'
        }
        $deptDel = Invoke-Api DELETE "/system/departments/$deptId"
        if (-not (Test-ApiOk $deptDel)) {
            Add-Case 'dept-delete' $false (Get-ApiError $deptDel)
        } else {
            $after = Invoke-Api GET '/system/departments'
            $still = @($after.data) | Where-Object { [string]$_.id -eq $deptId }
            if ($still) {
                Add-Case 'dept-delete' $false '软删后科室列表仍可见'
            } else {
                Add-Case 'dept-delete' $true '软删后列表不可见'
                $created.deptIds.Remove($deptId) | Out-Null
            }
        }
    }
}

# --- 采购申请草稿 ---
$planId = $null
if ($seedDeptId) {
    $planBody = @{
        campus_id     = $campusId
        dept_id       = $seedDeptId
        applicant_id  = $userId
        plan_type     = 'annual'
        fill_date     = (Get-Date -Format 'yyyy-MM-dd')
        remark        = 'E2E-PLAN-SMOKE'
        justification = 'E2E-申请冒烟'
        device_name   = 'E2E-申请设备'
        client        = 'web'
        items         = @(
            @{
                device_name     = 'E2E-申请设备'
                specification   = 'E2E-SPEC'
                quantity        = 1
                estimated_price = 1000
            }
        )
    }
    $planCreate = Invoke-Api POST '/purchase/plan' $planBody
    if (-not (Test-ApiOk $planCreate) -or -not $planCreate.data.id) {
        Add-Case 'plan-create' $false (Get-ApiError $planCreate)
    } else {
        $planId = [string]$planCreate.data.id
        $created.planIds.Add($planId)
        $planCode = [string]$planCreate.data.plan_code
        if ([string]$planCreate.data.approval_status -ne 'draft') {
            Add-Case 'plan-create' $false "新建申请状态不是草稿: $($planCreate.data.approval_status)"
        } else {
            Add-Case 'plan-create' $true "id=$planId code=$planCode"
        }
        $planRead = Invoke-Api GET "/purchase/plan/$planId"
        if (-not (Test-ApiOk $planRead) -or [string]$planRead.data.remark -ne 'E2E-PLAN-SMOKE') {
            Add-Case 'plan-read' $false (Get-ApiError $planRead)
        } else {
            Add-Case 'plan-read' $true ([string]$planRead.data.remark)
        }
        $itemId = $null
        if ($planRead.data.items) { $itemId = [string](@($planRead.data.items)[0].id) }
        $planUpdBody = @{
            id            = $planId
            version       = $planRead.data.version
            campus_id     = $campusId
            dept_id       = $seedDeptId
            applicant_id  = $userId
            plan_type     = 'annual'
            fill_date     = [string]$planRead.data.fill_date
            remark        = 'E2E-PLAN-SMOKE-已改'
            justification = 'E2E-申请冒烟'
            device_name   = 'E2E-申请设备'
            client        = 'web'
            items         = @(
                @{
                    id              = $itemId
                    device_name     = 'E2E-申请设备'
                    specification   = 'E2E-SPEC'
                    quantity        = 1
                    estimated_price = 1000
                }
            )
        }
        $planUpd = Invoke-Api POST '/purchase/plan' $planUpdBody
        if (-not (Test-ApiOk $planUpd) -or [string]$planUpd.data.remark -ne 'E2E-PLAN-SMOKE-已改') {
            Add-Case 'plan-update' $false (Get-ApiError $planUpd)
        } else {
            Add-Case 'plan-update' $true 'E2E-PLAN-SMOKE-已改'
        }
        $planDel = Invoke-Api DELETE "/purchase/purchase_plan/$planId"
        if (-not (Test-ApiOk $planDel)) {
            Add-Case 'plan-delete' $false (Get-ApiError $planDel)
        } else {
            $gone = Invoke-Api GET "/purchase/plan/$planId"
            if (-not (Test-Gone $gone)) {
                Add-Case 'plan-delete' $false '软删后采购申请仍可读'
            } else {
                Add-Case 'plan-delete' $true '软删后读接口不可见'
                $created.planIds.Remove($planId) | Out-Null
            }
        }
    }
}

# --- 资产台账 ---
$deviceId = $null
$deviceCode = 'E2E-DEV-SMOKE'
if ($seedDeptId) {
    $devBody = @{
        device_code   = $deviceCode
        device_name   = 'E2E-冒烟台账'
        specification = 'E2E-SPEC'
        device_status = 'normal'
        dept_id       = $seedDeptId
        campus_id     = $campusId
        client        = 'web'
    }
    $devCreate = Invoke-Api POST '/asset/medical_device' $devBody
    if (Test-ApiOk $devCreate) {
        if ($devCreate.data.id) { $deviceId = [string]$devCreate.data.id }
        if (-not $deviceId) {
            $found = Invoke-Api GET "/asset/device/page?page=1&size=20&device_code=$deviceCode"
            $hit = @(Get-PageRecords $found) | Where-Object { [string]$_.device_code -eq $deviceCode } | Select-Object -First 1
            if ($hit) { $deviceId = [string]$hit.id }
        }
    }
    if (-not $deviceId) {
        Add-Case 'device-create' $false (Get-ApiError $devCreate)
    } else {
        $created.deviceIds.Add($deviceId)
        Add-Case 'device-create' $true "id=$deviceId"
        $devRead = Invoke-Api GET "/asset/medical_device/$deviceId"
        if (-not (Test-ApiOk $devRead) -or [string]$devRead.data.device_name -ne 'E2E-冒烟台账') {
            Add-Case 'device-read' $false (Get-ApiError $devRead)
        } else {
            Add-Case 'device-read' $true ([string]$devRead.data.device_name)
        }
        $devUpd = Invoke-Api PUT "/asset/medical_device/$deviceId" @{
            device_name   = 'E2E-冒烟台账-已改'
            specification = 'E2E-SPEC'
            device_status = 'normal'
            dept_id       = $seedDeptId
            campus_id     = $campusId
            client        = 'web'
        }
        $devRead2 = Invoke-Api GET "/asset/medical_device/$deviceId"
        if (-not (Test-ApiOk $devUpd) -or [string]$devRead2.data.device_name -ne 'E2E-冒烟台账-已改') {
            Add-Case 'device-update' $false "$(Get-ApiError $devUpd) name=$($devRead2.data.device_name)"
        } else {
            Add-Case 'device-update' $true 'E2E-冒烟台账-已改'
        }
    }
}

# --- 报修草稿（挂本批台账） ---
$woId = $null
if ($deviceId) {
    $woBody = @{
        device_id         = $deviceId
        device_code       = $deviceCode
        device_name       = 'E2E-冒烟台账-已改'
        reporter_id       = $userId
        report_dept_id    = $seedDeptId
        fault_description = 'E2E-报修冒烟'
        urgency_level     = 'normal'
        client            = 'web'
        report_method     = 'web'
    }
    $woCreate = Invoke-Api POST '/repair/workorder' $woBody
    if (-not (Test-ApiOk $woCreate) -or -not $woCreate.data.id) {
        Add-Case 'repair-create' $false (Get-ApiError $woCreate)
    } else {
        $woId = [string]$woCreate.data.id
        $created.repairIds.Add($woId)
        if ([string]$woCreate.data.status -ne 'draft') {
            Add-Case 'repair-create' $false "新建报修状态不是草稿: $($woCreate.data.status)"
        } else {
            Add-Case 'repair-create' $true "id=$woId"
        }
        $woRead = Invoke-Api GET "/repair/workorder/$woId"
        if (-not (Test-ApiOk $woRead) -or [string]$woRead.data.fault_description -ne 'E2E-报修冒烟') {
            Add-Case 'repair-read' $false (Get-ApiError $woRead)
        } else {
            Add-Case 'repair-read' $true ([string]$woRead.data.fault_description)
        }
        $woUpd = Invoke-Api PUT "/repair/workorder/$woId" @{
            device_id         = $deviceId
            device_code       = $deviceCode
            device_name       = 'E2E-冒烟台账-已改'
            fault_description = 'E2E-报修冒烟-已改'
            urgency_level     = 'normal'
            client            = 'web'
        }
        if (-not (Test-ApiOk $woUpd) -or [string]$woUpd.data.fault_description -ne 'E2E-报修冒烟-已改') {
            Add-Case 'repair-update' $false (Get-ApiError $woUpd)
        } else {
            Add-Case 'repair-update' $true 'E2E-报修冒烟-已改'
        }
        $woDel = Invoke-Api DELETE "/repair/workorder/$woId"
        if (-not (Test-ApiOk $woDel)) {
            Add-Case 'repair-delete' $false (Get-ApiError $woDel)
        } else {
            $gone = Invoke-Api GET "/repair/workorder/$woId"
            if (-not (Test-Gone $gone)) {
                Add-Case 'repair-delete' $false '软删后报修仍可读'
            } else {
                Add-Case 'repair-delete' $true '软删后读接口不可见'
                $created.repairIds.Remove($woId) | Out-Null
            }
        }
    }
} else {
    Add-Case 'repair-create' $false '无本批台账，跳过报修草稿冒烟'
}

if ($deviceId) {
    $devDel = Invoke-Api DELETE "/asset/device/$deviceId"
    if (-not (Test-ApiOk $devDel)) {
        Add-Case 'device-delete' $false (Get-ApiError $devDel)
    } else {
        $gone = Invoke-Api GET "/asset/medical_device/$deviceId"
        if (-not (Test-Gone $gone)) {
            Add-Case 'device-delete' $false '软删后台账仍可读'
        } else {
            Add-Case 'device-delete' $true '软删后读接口不可见'
            $created.deviceIds.Remove($deviceId) | Out-Null
        }
    }
}

Invoke-CreatedCleanup
Remove-E2eLeftovers 'cleanup'

$errorCount = @($issues | Where-Object { $_.severity -eq 'error' }).Count
if ($errorCount -gt 0) { Write-ReportAndExit 1 }
Write-ReportAndExit 0
