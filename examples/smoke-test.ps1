param([string]$BaseUrl = 'http://localhost:8080')
$ErrorActionPreference = 'Stop'

function Wait-Execution([string]$Id, [string]$Expected) {
    $deadline = [DateTime]::UtcNow.AddSeconds(15)
    do {
        $execution = Invoke-RestMethod "$BaseUrl/api/v1/executions/$Id"
        if ($execution.status -eq $Expected) { return $execution }
        if ($execution.status -in @('SUCCESS', 'FAILED')) {
            throw "Expected $Expected but execution $Id became $($execution.status)"
        }
        Start-Sleep -Milliseconds 100
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "Execution $Id did not reach $Expected within 15 seconds"
}

function New-DemoJob([string]$Handler, [hashtable]$Parameters, [bool]$Enabled) {
    $body = @{
        name = "Smoke test $Handler"
        handlerName = $Handler
        cronExpression = '*/2 * * * * *'
        timezone = 'Europe/Berlin'
        parameters = $Parameters
        enabled = $Enabled
    } | ConvertTo-Json
    Invoke-RestMethod "$BaseUrl/api/v1/jobs" -Method Post -ContentType 'application/json' -Body $body
}

$created = @()
try {
    if ((Invoke-RestMethod "$BaseUrl/health").status -ne 'UP') { throw 'Application not ready' }
    $log = New-DemoJob 'log' @{message = 'TaskManager smoke test'} $true
    $created += $log.id
    $manual = Invoke-RestMethod "$BaseUrl/api/v1/jobs/$($log.id)/trigger" -Method Post
    $null = Wait-Execution $manual.id 'SUCCESS'
    $deadline = [DateTime]::UtcNow.AddSeconds(15)
    do {
        $history = Invoke-RestMethod "$BaseUrl/api/v1/jobs/$($log.id)/executions"
        $scheduled = @($history.content | Where-Object { $_.triggerType -eq 'SCHEDULED' -and $_.status -eq 'SUCCESS' })
        if ($scheduled.Count -gt 0) { break }
        Start-Sleep -Milliseconds 100
    } while ([DateTime]::UtcNow -lt $deadline)
    if ($scheduled.Count -eq 0) { throw 'No successful scheduled execution observed' }

    $null = Invoke-RestMethod "$BaseUrl/api/v1/jobs/$($log.id)/disable" -Method Post
    $before = (Invoke-RestMethod "$BaseUrl/api/v1/jobs/$($log.id)/executions").totalElements
    $deadline = [DateTime]::UtcNow.AddSeconds(3)
    do {
        if ((Invoke-RestMethod "$BaseUrl/api/v1/jobs/$($log.id)/executions").totalElements -ne $before) {
            throw 'Disabled job received another scheduled execution'
        }
        Start-Sleep -Milliseconds 100
    } while ([DateTime]::UtcNow -lt $deadline)

    $failure = New-DemoJob 'delay' @{durationMs = 0; shouldFail = $true} $false
    $created += $failure.id
    $failedRun = Invoke-RestMethod "$BaseUrl/api/v1/jobs/$($failure.id)/trigger" -Method Post
    $failed = Wait-Execution $failedRun.id 'FAILED'

    $health = New-DemoJob 'healthCheck' @{target = 'self'} $false
    $created += $health.id
    $healthRun = Invoke-RestMethod "$BaseUrl/api/v1/jobs/$($health.id)/trigger" -Method Post
    $healthy = Wait-Execution $healthRun.id 'SUCCESS'
    [pscustomobject]@{
        scheduled = 'SUCCESS'
        manual = 'SUCCESS'
        disabled = 'No new scheduled executions'
        failure = $failed.errorMessage
        healthCheck = $healthy.result
        jobIds = $created -join ', '
    }
} finally {
    foreach ($id in $created) {
        $null = Invoke-RestMethod "$BaseUrl/api/v1/jobs/$id/disable" -Method Post
    }
}
