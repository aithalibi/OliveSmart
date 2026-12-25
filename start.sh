#!/usr/bin/env sh
# Demarre OliveSmart de bout en bout : build des images, attente de la sante
# de chaque conteneur, puis creation du compte administrateur initial.
#
#   sh start.sh              # tout demarrer
#   PORT=8090 sh start.sh    # si 3000 est deja occupe
#   sh start.sh --down       # tout arreter (les volumes sont conserves)
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
COMPOSE_DIR="$ROOT/infrastructure/docker"
ENV_FILE="$ROOT/.env"

PORT_APP=${PORT_APP:-3000}
PORT_API=${PORT_API:-8080}
TIMEOUT=${TIMEOUT:-600}

# Compose charge par defaut le .env du dossier du fichier compose, alors que
# start.sh ecrit les secrets a la racine du depot : on impose donc le fichier.
compose() {
  docker compose --env-file "$ENV_FILE" "$@"
}

if [ "${1:-}" = "--down" ]; then
  cd "$COMPOSE_DIR"
  compose down
  echo "Arrete. Les volumes sont conserves ; 'docker compose down -v' les supprime."
  exit 0
fi

need() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "Dependance manquante : $1" >&2
    exit 1
  }
}
need docker
docker compose version >/dev/null 2>&1 || {
  echo "Docker Compose v2 est requis (docker compose, pas docker-compose)." >&2
  exit 1
}

# 1. Secrets locaux. Le fichier n'est cree qu'une fois et n'est jamais commite.
if [ ! -f "$ENV_FILE" ]; then
  ADMIN_PASSWORD="Admin$(od -An -N6 -tx1 /dev/urandom 2>/dev/null | tr -d ' \n' || date +%s)"
  ML_TOKEN=$(od -An -N16 -tx1 /dev/urandom 2>/dev/null | tr -d ' \n' || date +%s%N)
  cat >"$ENV_FILE" <<EOF
# Genere par start.sh -- ne pas commiter.
ADMIN_EMAIL=admin@olivesmart.ma
ADMIN_PASSWORD=$ADMIN_PASSWORD
ML_SERVICE_TOKEN=$ML_TOKEN
EOF
  echo "Secrets crees dans .env (compte administrateur : admin@olivesmart.ma / $ADMIN_PASSWORD)"
fi

# shellcheck disable=SC1090
. "$ENV_FILE"

# 2. Le bundle ML (36 Mo) est exclu de git : le regenerer avant le premier build.
if [ ! -f "$ROOT/services/ml-inference-service/models/bundle.pkl" ]; then
  if command -v python3 >/dev/null 2>&1; then
    echo "Artefacts ML absents : generation de bundle.pkl (peut prendre quelques minutes)..."
    (cd "$ROOT/services/ml-inference-service" && python3 build_models.py)
  else
    echo "Attention : models/bundle.pkl manquant et python3 introuvable." >&2
    echo "Le service demarrera mais irrigation-service basculera en repli FAO-56." >&2
  fi
fi

# 3. Build et demarrage.
cd "$COMPOSE_DIR"
echo "Construction des images (le premier build telecharge les dependances Maven)..."
compose build

echo "Demarrage des conteneurs..."
compose up -d

# 4. Attente de la sante de chaque conteneur.
echo "Attente de la disponibilite des services (timeout ${TIMEOUT}s)..."
elapsed=0
while :; do
  unhealthy=$(compose ps --format '{{.Name}} {{.State}}' 2>/dev/null \
    | awk '$2 != "running" { print $1 }' || true)
  health=$(compose ps --format '{{.Name}} {{.Health}}' 2>/dev/null \
    | awk '$2 == "starting" || $2 == "unhealthy" { print $1 }' || true)
  if [ -z "$unhealthy" ] && [ -z "$health" ]; then
    break
  fi
  if [ "$elapsed" -ge "$TIMEOUT" ]; then
    echo "Delai depasse. Conteneurs encore en cours :" >&2
    compose ps >&2
    echo "Consultez les journaux : docker compose --env-file ../../.env -f docker-compose.yml logs -f --tail 100" >&2
    exit 1
  fi
  sleep 5
  elapsed=$((elapsed + 5))
done

# 5. Verification applicative de bout en bout.
printf "Verification de la passerelle... "
i=0
while [ "$i" -lt 30 ]; do
  if curl -fsS "http://localhost:$PORT_API/actuator/health" >/dev/null 2>&1; then
    echo "OK"
    break
  fi
  i=$((i + 1))
  sleep 2
done

# 6. Compte administrateur : BootstrapAdmin ne s'execute qu'au demarrage du service,
#    et seulement si aucun administrateur n'existe encore.
ADMIN_STATE="absent"
if [ -n "${ADMIN_PASSWORD:-}" ] && [ -n "${ADMIN_EMAIL:-}" ]; then
  login_status() {
    curl -sS -o /dev/null -w '%{http_code}' \
      -X POST "http://localhost:$PORT_API/api/v1/auth/login" \
      -H 'Content-Type: application/json' \
      -d "{\"email\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}" 2>/dev/null || echo 000
  }

  status=$(login_status)
  if [ "$status" = "200" ]; then
    ADMIN_STATE="ok"
    echo "Compte administrateur operationnel : $ADMIN_EMAIL"
  else
    echo "Relance de auth-service pour creer le compte administrateur..."
    BOOTSTRAP_ADMIN_EMAIL="$ADMIN_EMAIL" \
    BOOTSTRAP_ADMIN_PASSWORD="$ADMIN_PASSWORD" \
      compose up -d --force-recreate auth-service >/dev/null
    i=0
    while [ "$i" -lt 30 ]; do
      sleep 2
      status=$(login_status)
      if [ "$status" = "200" ]; then break; fi
      i=$((i + 1))
    done
    if [ "$status" = "200" ]; then
      ADMIN_STATE="ok"
      echo "Compte administrateur cree : $ADMIN_EMAIL"
    else
      # Un ADMIN existe deja avec un autre mot de passe : BootstrapAdmin ne le
      # remplace pas (c'est voulu, il ne doit jamais ecraser un compte existant).
      ADMIN_STATE="existant"
    fi
  fi
fi

cat <<EOF

OliveSmart est pret.

  PWA          http://localhost:$PORT_APP
  API Gateway  http://localhost:$PORT_API
  RabbitMQ     http://localhost:15672  (olive / olive_dev_pwd)

Compte administrateur : ${ADMIN_EMAIL:-non configure}
EOF

case "$ADMIN_STATE" in
  ok)
    echo "Mot de passe          : ${ADMIN_PASSWORD:-voir .env}"
    ;;
  existant)
    cat <<EOF
Mot de passe          : inconnu -- un administrateur existait deja dans la base
                        avec un autre mot de passe. BootstrapAdmin ne remplace
                        jamais un compte existant.
                        Repartir d'une base vide :
                          docker compose --env-file .env -f infrastructure/docker/docker-compose.yml down -v
                        puis sh start.sh.
EOF
    ;;
  *)
    echo "Mot de passe          : non configure (definir ADMIN_PASSWORD dans .env)"
    ;;
esac

cat <<EOF

Jeu de demonstration complet :
  powershell -ExecutionPolicy Bypass -File ./scripts/demo-seed.ps1

Journaux : docker compose --env-file .env -f infrastructure/docker/docker-compose.yml logs -f --tail 100
Arret    : sh start.sh --down
EOF
