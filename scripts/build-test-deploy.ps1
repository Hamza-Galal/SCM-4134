
[CmdletBinding()]
param(
    [string]$Version = '1.0.0',
    [string]$ClusterName = 'scm-4134'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$namespace = 'scm-4134'
$repoRoot = Split-Path -Parent $PSScriptRoot
$logDirectory = Join-Path $repoRoot 'evidence/pipeline'
$enrolmentImage = "scm-4134-enrolment-service:$Version"
$capacityImage = "scm-4134-seat-capacity-service:$Version"
$failed = $false

function Write-Step([string]$Message) {
    Write-Host ''
    Write-Host "=== $Message ==="
}

function Invoke-Native {
    $command = $args[0]
    $arguments = $args[1..($args.Count - 1)]
    & $command @arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Command failed with exit code ${LASTEXITCODE}: $($args -join ' ')"
    }
}

New-Item -ItemType Directory -Force -Path $logDirectory | Out-Null
$logFile = Join-Path $logDirectory ('pipeline-{0}.log' -f (Get-Date -Format 'yyyyMMdd-HHmmss'))
Start-Transcript -Path $logFile | Out-Null
Push-Location $repoRoot

try {
    Write-Step 'Check prerequisites'
    foreach ($tool in 'git', 'mvn', 'docker', 'kind', 'kubectl') {
        if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
            throw "Required tool not found on PATH: $tool"
        }
    }
    if ([string]::IsNullOrEmpty($env:JWT_SECRET)) {
        throw 'The JWT_SECRET environment variable is not set.'
    }

    Write-Step 'Record the Git commit this run is based on'
    Invoke-Native git rev-parse HEAD
    Invoke-Native git log -1 --pretty=format:%s
    Invoke-Native git status --short

    Write-Step 'Run all automated tests (mvn clean verify)'
    Invoke-Native mvn -B clean verify

    Write-Step "Build Docker images (version $Version)"
    Invoke-Native docker build -t $capacityImage service-b-seat-capacity
    Invoke-Native docker build -t $enrolmentImage service-a-enrolment

    Write-Step "Make sure the kind cluster '$ClusterName' exists"
    $clusters = kind get clusters
    if ($clusters -notcontains $ClusterName) {
        Invoke-Native kind create cluster --name $ClusterName
    }
    Invoke-Native kubectl config use-context "kind-$ClusterName"

    Write-Step 'Load the images into the cluster'
    Invoke-Native kind load docker-image $capacityImage --name $ClusterName
    Invoke-Native kind load docker-image $enrolmentImage --name $ClusterName

    Write-Step 'Deploy to Kubernetes'
    Invoke-Native kubectl apply -f (Join-Path $repoRoot 'k8s/namespace.yaml')

    $secretManifest = (Get-Content (Join-Path $repoRoot 'k8s/secret-template.yaml') -Raw).Replace('REPLACE_WITH_JWT_SECRET', $env:JWT_SECRET)
    $secretManifest | kubectl apply -f -
    if ($LASTEXITCODE -ne 0) { throw 'Applying the Secret failed.' }

    Invoke-Native kubectl apply -f (Join-Path $repoRoot 'k8s/service-b-deployment.yaml') -f (Join-Path $repoRoot 'k8s/service-b-service.yaml')
    Invoke-Native kubectl apply -f (Join-Path $repoRoot 'k8s/service-a-deployment.yaml') -f (Join-Path $repoRoot 'k8s/service-a-service.yaml')

    Invoke-Native kubectl -n $namespace set image deployment/seat-capacity-service "seat-capacity-service=$capacityImage"
    Invoke-Native kubectl -n $namespace set image deployment/enrolment-service "enrolment-service=$enrolmentImage"

    Write-Step 'Wait for the rollouts'
    Invoke-Native kubectl -n $namespace rollout status deployment/seat-capacity-service --timeout=180s
    Invoke-Native kubectl -n $namespace rollout status deployment/enrolment-service --timeout=180s

    Write-Step 'Deployment state'
    Invoke-Native kubectl -n $namespace get pods,svc

    Write-Host ''
    Write-Host "PIPELINE SUCCEEDED (version $Version)"
}
catch {
    Write-Host ''
    Write-Host "PIPELINE FAILED: $($_.Exception.Message)"
    $failed = $true
}
finally {
    Pop-Location
    Stop-Transcript | Out-Null
}

if ($failed) {
    exit 1
}