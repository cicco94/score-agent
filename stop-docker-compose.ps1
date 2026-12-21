# Stops the local services, Open WebUI included.
#
# 'stop' keeps containers and volumes: the downloaded models stay in the 'ollama-models' volume.
# To delete the containers too, use 'docker compose --profile tools down' (volumes are kept unless
# you add -v, which also deletes the models).
#
# Usage, from any folder:  .\stop-docker-compose.ps1

Set-Location $PSScriptRoot

docker compose --profile tools stop
if ($LASTEXITCODE -ne 0) {
    Write-Host 'docker compose stop failed' -ForegroundColor Red
    exit 1
}
