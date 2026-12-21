# Starts the local services (MongoDB Atlas, Ollama, Open WebUI) and makes sure the models are installed.
#
# The models are read from src/main/resources/application.yaml (spring.ai.ollama.chat.model and
# spring.ai.ollama.embedding.model), so there is a single place to change them. They are pulled from
# Hugging Face (hf.co/...) only when missing, then checked: the chat model must support tools.
#
# Usage, from any folder:  .\run-docker-compose.ps1
#
# Errors are detected through $LASTEXITCODE: with $ErrorActionPreference = 'Stop', Windows PowerShell 5.1
# turns the stderr of native commands (docker) into errors and would stop on harmless messages.

Set-Location $PSScriptRoot

function Stop-WithError([string] $message) {
    Write-Host $message -ForegroundColor Red
    exit 1
}

# 1. Validate compose.yaml
docker compose config --quiet
if ($LASTEXITCODE -ne 0) { Stop-WithError 'compose.yaml is not valid' }

# 2. Start every service, Open WebUI included, and wait until they are healthy
docker compose --profile tools up -d --wait
if ($LASTEXITCODE -ne 0) { Stop-WithError 'docker compose up failed: check Docker Desktop and "docker compose logs"' }

# 3. Read the model names from application.yaml (first = chat model, second = embedding model)
$models = @(Select-String -Path 'src\main\resources\application.yaml' -Pattern '^\s+model:\s*(\S+)' |
        ForEach-Object { $_.Matches[0].Groups[1].Value })
if ($models.Count -eq 0) { Stop-WithError 'No "model:" found in application.yaml' }
$chatModel = $models[0]

# 4. Pull only the missing models ('ollama show' exits with an error when a model is not installed)
foreach ($model in $models) {
    docker compose exec ollama ollama show $model *> $null
    if ($LASTEXITCODE -eq 0) {
        Write-Host "Model already installed: $model" -ForegroundColor Green
        continue
    }
    Write-Host "Pulling $model ..." -ForegroundColor Cyan
    docker compose exec ollama ollama pull $model
    if ($LASTEXITCODE -ne 0) { Stop-WithError "Pull failed for $model" }
}

# 5. The chat model must support tools, otherwise the agent cannot call MCP tools
$details = docker compose exec ollama ollama show $chatModel | Out-String
if ($details -match '(?m)^\s+tools\s*$') {
    Write-Host "Chat model supports tools: $chatModel" -ForegroundColor Green
} else {
    Write-Host "WARNING: chat model does not list 'tools' in its capabilities: $chatModel" -ForegroundColor Yellow
}

# 6. Summary
docker compose exec ollama ollama list
Write-Host 'Open WebUI: http://localhost:3000' -ForegroundColor Cyan
