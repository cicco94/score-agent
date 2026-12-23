# Builds the score-agent image FROM THIS FOLDER (your local code, committed or not), pushes it to Google
# Artifact Registry and deploys it on Cloud Run with the "cloud" profile (Claude via API, no Ollama).
# Usage, in PowerShell:   .\deploy.ps1
# Needs: Docker Desktop running and `gcloud init` done once (same project as score-manager).
#
# Secrets never go into the repo or the image. The script ASKS for them and stores them in Google
# Secret Manager; Cloud Run reads them from there at startup:
# - "score-agent-mongodb-uri"  -> SCORE_AGENT_MONGODB_BASE_URI (Atlas connection string, no ?options)
# - "anthropic-api-key"        -> ANTHROPIC_API_KEY
# Press Enter without typing anything to keep the value already stored (after the first deploy).
#
# frontend yet. Call it with an identity token (see the check at the end) or `gcloud run services proxy`.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$Project    = 'score-manager-516407'
$Region     = 'europe-west1'
$Registry   = "$Region-docker.pkg.dev/$Project/nextnstream"   # same repository as score-manager
$Service    = 'score-agent'
$Image      = "$Registry/${Service}:latest"
# Secret Manager name -> environment variable read by Spring (see application.yaml / application-cloud.yaml)
# Secrets created elsewhere and only linked here (never asked): Grafana Cloud token, shared with score-manager
$LinkedSecrets = [ordered]@{
    'grafana-otlp-auth' = 'GRAFANA_OTLP_AUTH'
}
$Secrets    = [ordered]@{
    'score-agent-mongodb-uri' = 'SCORE_AGENT_MONGODB_BASE_URI'
    'anthropic-api-key'       = 'ANTHROPIC_API_KEY'
}

function Invoke-Step([string]$Title, [scriptblock]$Command) {
    Write-Host "`n==> $Title" -ForegroundColor Cyan
    & $Command
    if ($LASTEXITCODE -ne 0) { throw "Step failed: $Title" }
}

# --- Required tools: stop now rather than after a long build ---
foreach ($tool in 'docker', 'gcloud', 'curl.exe') {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        $hint = @{
            'docker'   = 'install and start Docker Desktop'
            'gcloud'   = 'install the Google Cloud CLI: winget install --id Google.CloudSDK -e, reopen the terminal, then run gcloud init'
            'curl.exe' = 'it ships with Windows 10/11: check that C:\Windows\System32 is on the PATH'
        }[$tool]
        throw "'$tool' not found: $hint"
    }
}

function Test-Secret([string]$Name) {
    $ErrorActionPreference = 'Continue'   # "not found" is an expected answer here, not an error
    gcloud secrets describe $Name --project $Project 2>&1 | Out-Null
    return ($LASTEXITCODE -eq 0)
}

# Asks for a value without showing it. Empty answer = keep the stored one (if there is one).
# Returns the value, or $null to keep the current version.
function Read-SecretValue([string]$Name, [string]$Prompt, [scriptblock]$Validate) {
    $exists = Test-Secret $Name
    $suffix = if ($exists) { ' (Enter = keep the current one)' } else { '' }
    $secure = Read-Host "$Prompt$suffix" -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try   { $value = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr).Trim() }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
    if (-not $value) {
        if ($exists) { return $null }
        throw "Secret '$Name' does not exist yet: a value is required on the first deploy"
    }
    $problem = & $Validate $value
    if ($problem) { throw "${Prompt}: $problem" }
    return $value
}

# Creates the secret, or adds a new version. The value goes through a temporary file written WITHOUT
# a trailing newline (piping a string to gcloud in PowerShell would add one and break the key).
function Write-SecretValue([string]$Name, [string]$Value) {
    $tmp = New-TemporaryFile
    try {
        [IO.File]::WriteAllText($tmp.FullName, $Value)
        if (Test-Secret $Name) {
            Invoke-Step "New version of secret $Name" {
                gcloud secrets versions add $Name --data-file $tmp.FullName --project $Project | Out-Null
            }
        } else {
            Invoke-Step "Create secret $Name" {
                gcloud secrets create $Name --replication-policy automatic --data-file $tmp.FullName --project $Project | Out-Null
            }
        }
    } finally {
        Remove-Item $tmp.FullName -Force
    }
}

# --- Secrets: asked now, before the long build ---
Invoke-Step 'Enable Secret Manager' { gcloud services enable secretmanager.googleapis.com --project $Project }

$mongoUri = Read-SecretValue 'score-agent-mongodb-uri' 'MongoDB Atlas URI (mongodb+srv://user:password@host/score-agent)' {
    param($v)
    if ($v -notmatch '^mongodb(\+srv)?://[^/@]+@[^/]+/[^/?]+$') {
        'expected mongodb+srv://user:password@host/database, without ?options (application.yaml appends them); encode special characters in the password'
    }
}
$anthropicKey = Read-SecretValue 'anthropic-api-key' 'Anthropic API key (sk-ant-...)' {
    param($v)
    if ($v -notlike 'sk-ant-*') { 'it should start with sk-ant-' }
}
if ($mongoUri)     { Write-SecretValue 'score-agent-mongodb-uri' $mongoUri }
if ($anthropicKey) { Write-SecretValue 'anthropic-api-key' $anthropicKey }
Remove-Variable mongoUri, anthropicKey

# Cloud Run runs as the default compute service account: it must be allowed to read the secrets.
# Adding a binding that already exists changes nothing, so this is safe on every run.
$projectNumber = gcloud projects describe $Project --format 'value(projectNumber)'
$runAccount = "$projectNumber-compute@developer.gserviceaccount.com"
# Metrics to Grafana Cloud: on only if the Grafana secret exists (see docs/observability.md)
$metricsOn = Test-Secret 'grafana-otlp-auth'
if (-not $metricsOn) {
    Write-Warning "Secret 'grafana-otlp-auth' not found: deploying WITHOUT metrics export (see docs/observability.md)"
    $LinkedSecrets.Clear()
}
$allSecrets = [ordered]@{}
foreach ($m in $Secrets, $LinkedSecrets) { foreach ($k in $m.Keys) { $allSecrets[$k] = $m[$k] } }

foreach ($name in $allSecrets.Keys) {
    Invoke-Step "Let $runAccount read $name" {
        gcloud secrets add-iam-policy-binding $name --project $Project `
            --member "serviceAccount:$runAccount" --role roles/secretmanager.secretAccessor --condition None | Out-Null
    }
}

Write-Host "Building from: $PSScriptRoot" -ForegroundColor Yellow

# Cloud Run starts with SPRING_PROFILES_ACTIVE=cloud: Spring loads application.yaml + application-cloud.yaml.
# An active profile replaces spring.profiles.default (dev), so application-dev.yaml (Ollama) is NOT loaded.
$cloudYaml = 'src/main/resources/application-cloud.yaml'
if (-not (Test-Path $cloudYaml)) { throw "$cloudYaml not found: the cloud profile would be empty" }
Write-Host "Profile: cloud ($cloudYaml)" -ForegroundColor Yellow

# Every config file that goes into the image (application-local.yaml is excluded by .dockerignore)
foreach ($yaml in Get-ChildItem 'src/main/resources/application*.yaml' | Where-Object Name -ne 'application-local.yaml') {
    if (Select-String -Path $yaml -Pattern 'mongodb\+srv://[^<]', 'sk-ant-' -Quiet) {
        throw "$yaml contains a real connection string or API key: it would be inside the image. Use environment variables instead."
    }
}

# --- Artifact Registry (created automatically the first time) ---
Invoke-Step 'Enable Artifact Registry' { gcloud services enable artifactregistry.googleapis.com --project $Project }
$ErrorActionPreference = 'Continue'
gcloud artifacts repositories describe nextnstream --location $Region --project $Project 2>&1 | Out-Null
$repoExists = ($LASTEXITCODE -eq 0)
$ErrorActionPreference = 'Stop'
if (-not $repoExists) {
    Invoke-Step 'Create the Docker repository "nextnstream" in Artifact Registry' {
        gcloud artifacts repositories create nextnstream --repository-format docker --location $Region --project $Project --description 'NextNStream images'
    }
}
Invoke-Step 'Let Docker push to Artifact Registry' { gcloud auth configure-docker "$Region-docker.pkg.dev" --quiet }

Invoke-Step "Build $Image" { docker build -t $Image -f Dockerfile . }
Invoke-Step "Push $Image" { docker push $Image }

# Secrets are passed by reference (name:latest): their values never appear in the service config.
# --max-instances 1: caps cost, and keeps the in-memory @RateLimit consistent (one JVM).
# LOGGING_STRUCTURED_FORMAT_CONSOLE + SCORE_AGENT_GCP_PROJECT = JSON logs linked to the Cloud Run request log (traceId).
# --memory 1Gi: Spring Boot + Spring AI need more than the 512Mi default.
Invoke-Step 'Deploy on Cloud Run' {
    gcloud run deploy $Service --image $Image --region $Region --project $Project `
        --allow-unauthenticated `
        --memory 1Gi --max-instances 1 `
        --update-env-vars "SPRING_PROFILES_ACTIVE=cloud,GRAFANA_OTLP_ENABLED=$($metricsOn.ToString().ToLower()),LOGGING_STRUCTURED_FORMAT_CONSOLE=com.nextnstream.score_agent.logging.CloudLoggingFormatter,SCORE_AGENT_GCP_PROJECT=$Project" `
        --update-secrets (($allSecrets.GetEnumerator() | ForEach-Object { "$($_.Value)=$($_.Key):latest" }) -join ',')
}

# --- Check that the new revision is up (private service: an identity token is needed) ---
$Url = gcloud run services describe $Service --region $Region --project $Project --format 'value(status.url)'
$token = gcloud auth print-identity-token
Write-Host "`n==> Health check on $Url" -ForegroundColor Cyan
$health = curl.exe -s -H "Authorization: Bearer $token" "$Url/actuator/health"
if ($health -match '"status"\s*:\s*"UP"') {
    Write-Host "  UP" -ForegroundColor Green
} else {
    Write-Warning "Health check failed: $health. Logs: gcloud run services logs read $Service --region $Region --project $Project"
}

Write-Host "`nDeployed $Image at $Url" -ForegroundColor Green
Write-Host "Try it:" -ForegroundColor Yellow
Write-Host "  `$t = gcloud auth print-identity-token"
Write-Host "  Invoke-RestMethod -Method Post -Uri $Url/chat -Headers @{Authorization = `"Bearer `$t`"} -ContentType 'application/json' -Body '{`"message`":`"Who is first in game 1?`"}'"
