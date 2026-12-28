#!/bin/bash
# Publica o servidor das partidas do Cyber Chase no Google Cloud Run, em São Paulo.
# No Cloud Shell (shell.cloud.google.com), cole:
#   curl -fsSL https://raw.githubusercontent.com/brunomonstro346/ilha-das-engrenagens/main/servidor/google.sh | bash
set -euo pipefail
NOME=cyber-chase-salas REGIAO=southamerica-east1
diz() { echo; echo ">>> $*"; }
P=$(gcloud config get-value project 2>/dev/null || true)
if [ -z "$P" ] || [ "$P" = "(unset)" ]; then
  P=$(gcloud projects list --format='value(projectId)' --filter='lifecycleState=ACTIVE' | grep -i cyber | head -1 || true)
  [ -n "$P" ] || P=$(gcloud projects list --format='value(projectId)' --filter='lifecycleState=ACTIVE' --limit=1)
fi
[ -n "$P" ] || { diz "Não achei nenhum projeto nesta conta Google. Mande um print desta tela."; exit 1; }
gcloud config set project "$P" >/dev/null 2>&1
diz "Projeto: $P"
if [ "$(gcloud billing projects describe "$P" --format='value(billingEnabled)' 2>/dev/null)" != "True" ]; then
  C=$(gcloud billing accounts list --filter='open=true' --format='value(name)' --limit=1)
  [ -n "$C" ] || { diz "O teste grátis do Google ainda não está ativo nesta conta. Ative em https://cloud.google.com/free e rode de novo."; exit 1; }
  diz "Ligando o crédito grátis ao projeto"
  gcloud billing projects link "$P" --billing-account="$C" >/dev/null
fi
diz "Ligando os serviços (1 a 2 minutos)"
gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com --project "$P"
N=$(gcloud projects describe "$P" --format='value(projectNumber)')
# permissão para o próprio Google montar o servidor
for i in 1 2 3 4 5; do
  gcloud projects add-iam-policy-binding "$P" --member="serviceAccount:$N-compute@developer.gserviceaccount.com" --role=roles/run.builder --condition=None >/dev/null 2>&1 && break; sleep 8
done
T=$(mktemp -d); cd "$T"
for a in index.js package.json Dockerfile; do curl -fsSL "https://raw.githubusercontent.com/brunomonstro346/ilha-das-engrenagens/main/servidor/$a" -o "$a"; done
diz "Publicando em São Paulo (2 a 4 minutos)"
for i in 1 2 3; do
  # uma máquina no máximo: as salas ficam na memória dela, e assim o gasto nunca dispara
  gcloud run deploy "$NOME" --source . --region "$REGIAO" --project "$P" --allow-unauthenticated \
    --min-instances 0 --max-instances 1 --concurrency 1000 --timeout 3600 --cpu 1 --memory 512Mi \
    --set-env-vars REGIAO=sao-paulo --quiet && break
  [ "$i" = 3 ] && { diz "Não publicou. Mande um print desta tela."; exit 1; }
  diz "Tentando de novo em 20 s"; sleep 20
done
U=$(gcloud run services describe "$NOME" --region "$REGIAO" --project "$P" --format='value(status.url)')
diz "Conferindo"; curl -fsS "$U/saude"; echo
diz "PRONTO! Copie este endereço e mande no chat (não é senha):"; echo; echo "    $U"; echo
