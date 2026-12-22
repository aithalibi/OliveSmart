# OliveSmart Maroc

Plateforme microservices pour la **recommandation de dose d'irrigation oléicole à court terme** au Maroc.

Le moteur scientifique implémente le travail de recherche *« Water-Balance, Machine-Learning and Hybrid Models for Short-Term Olive Irrigation Dose Recommendation: A Simulator-Based Comparison »* : bilan hydrique FAO-56, garde-fous agronomiques et prévision climatologique déterministe du Haouz.

---

## Sommaire

- [Architecture](#architecture)
- [Services](#services)
- [Moteur scientifique](#moteur-scientifique)
- [Prérequis](#prérequis)
- [Démarrage](#démarrage)
- [Docker](#docker)
- [Front PWA](#front-pwa)
- [API](#api)
- [Tests](#tests)
- [Structure du projet](#structure-du-projet)

---

## Architecture

```
                        ┌──────────────────┐
                        │  api-gateway     │  8080  (JWT, routage, sécurité)
                        └────────┬─────────┘
                                 │
        ┌────────────────────────┼────────────────────────┐
        │                        │                        │
   ┌────▼─────┐          ┌───────▼────────┐        ┌──────▼──────┐
   │  auth    │          │     farm       │        │  weather    │
   │  8082    │          │     8083       │        │  8084       │
   └──────────┘          └───────┬────────┘        └─────────────┘
                                 │
   ┌──────────┐   ┌──────────────▼──┐   ┌──────────────────┐
   │ sensor   │   │   forecast      │   │   irrigation     │
   │ 8087     │   │   8086          │──▶│   8089  (cœur)   │
   └──────────┘   └─────────────────┘   └────────┬─────────┘
                                                 │
                          ┌──────────────────────┼──────────────────────┐
                          │                      │                      │
                 ┌────────▼──────┐   ┌───────────▼────┐   ┌─────────────▼─────┐
                 │  prediction   │   │   analytics    │   │   notification    │
                 │    8094       │   │     8095       │   │       8096        │
                 └───────────────┘   └────────────────┘   └───────────────────┘

                    ┌────────────────────────────┬────────────────┐
                    │                            │                │
             ┌──────▼──────┐          ┌──────────▼──┐  ┌──────────▼──┐
             │   alert     │          │ report      │  │ monitoring  │
             │   8092      │          │ 8093        │  │ 8090        │
             └─────────────┘          └─────────────┘  └─────────────┘

                    discovery-server 8761 (Eureka)  ·  RabbitMQ 5672
```

L'authentification est centralisée : la passerelle valide le JWT (RS256, JWKS de `auth-service`) puis propage l'identité aux services internes via des en-têtes de confiance. Chaque service est **stateless** et applique ses propres autorisations avec `@EnableMethodSecurity`.

La communication inter-services est **résiliente par conception** : si `forecast-service` ou `sensor-service` est indisponible, `irrigation-service` ne renvoie pas d'erreur mais dégrade la recommandation (drapeaux `WEATHER_STALE` / `SENSOR_STALE`). Une sonde muette depuis plus de 3 jours **bloque** en revanche la recommandation (règle du rapport de recherche).

---

## Services

| Module | Port | Rôle | Base de données |
|---|---|---|---|
| `auth-service` | 8082 | Comptes, rôles, émission JWT RS256, JWKS | `authdb` (PostgreSQL) |
| `farm-service` | 8083 | Exploitations, parcelles, profil agronomique, affectations | `farmdb` (PostGIS) |
| `weather-service` | 8084 | Relevés météo, calcul ET₀ Penman-Monteith | `weatherdb` (TimescaleDB) |
| `forecast-service` | 8086 | Prévision de pluie / ET₀ à horizon *n* jours | `forecastdb` (TimescaleDB) |
| `sensor-service` | 8087 | Capteurs d'humidité du sol, fraîcheur des mesures | `sensordb` (TimescaleDB) |
| `irrigation-service` | 8089 | **Cœur scientifique** : recommandation, décision, bilan hydrique | `irrigdb` (PostgreSQL) |
| `prediction-service` | 8094 | Catalogue de modèles, versions, prédiction de dose, calibrations | `predictiondb` (PostgreSQL) |
| `ml-inference-service` | 8097 | Worker FastAPI servant les artefacts OLV-3 (hybride FAO-56 + boosting) | — (charges `bundle.pkl`) |
| `analytics-service` | 8095 | Qualité du modèle, dérive KS, alertes, indicateurs agro | `analyticsdb` (PostgreSQL) |
| `notification-service` | 8096 | Abonnements, gabarits, envois EMAIL / SMS / WHATSAPP | `notificationdb` (PostgreSQL) |
| `monitoring-service` | 8090 | Supervision, couverture capteurs, heartbeat | `monitoringdb` (TimescaleDB) |
| `alert-service` | 8092 | Alertes agronomiques, sévérité, acquittement | `alertdb` (PostgreSQL) |
| `report-service` | 8093 | Lecture CQRS : journal d'irrigation et d'alertes | `reportdb` (PostgreSQL) |
| `discovery-server` | 8761 | Annuaire Eureka | — |
| `api-gateway` | 8080 | Point d'entrée, routage, validation JWT | — |
| `web` | 5173 | PWA React (espaces Exploitant / Agronome / Planificateur / Admin) | — |

**Rôles applicatifs** : `EXPLOITANT`, `AGRONOME`, `PLANIFICATEUR`, `ML_ENGINEER`, `ADMIN`, plus le rôle technique `SERVICE` réservé aux appels inter-services.

**Bibliothèques communes**

| Module | Contenu |
|---|---|
| `common-domain` | FAO-56 Penman-Monteith, `DoseGuardRails`, constantes agronomiques, textures de sol |
| `common-web` | Gestion d'erreurs RFC 7807, `TraceIdFilter`, filtre d'authentification passerelle |
| `common-messaging` | `DomainEvent`, topologie RabbitMQ, 18 payloads d'événements |

---

## Moteur scientifique

Le calcul d'une recommandation suit une chaîne explicite et testée :

```
SignalCollector  ──▶  Predictor  ──▶  DoseGuardRails  ──▶  Recommendation
 (agrégation         (bilan          (plafond, pluie,      (persistance
  résiliente)         hydrique        quota, seuil)         + événement)
                      FAO-56)
```

**1. Bilan hydrique** — `WaterBalancePredictor` calcule le déficit net sur l'horizon demandé à partir de l'ET₀ et de la pluie efficace :

```
ETc = Kc × ET₀          avec Kc = 0.70 (doy 121–304, saison d'irrigation) sinon 0.65
Pe  = 0.8 × P           si P > 5 mm, sinon 0
Déficit = Σ ETc − Σ Pe
```

**2. Garde-fous** — `DoseGuardRails` applique quatre règles, **dans un ordre sémantiquement significatif** :

| Ordre | Règle | Effet |
|---|---|---|
| 1 | Plafond journalier | dose ≤ 9 mm/j |
| 2 | Pluie significative | si pluie ≥ 15 mm → dose divisée par 2 |
| 3 | Quota parcellaire | dose contrainte au quota (m³/ha) |
| 4 | Dose négligeable | si dose < 2 mm → 0 (éviter l'irrigation marginale) |

Le résultat est arrondi au dixième.

**3. Intervalle de confiance** — ±25 % par défaut, **doublé** lorsque les signaux sont dégradés.

**Fixtures ET₀ vérifiées** (lat 31.63, doy/rH/u2/Rs donnés) :

| Cas | ET₀ attendu |
|---|---|
| doy 200, 28/38/19 °C, RH 45 %, u2 3.0, Rs 28 | **8.533441 mm** |
| doy 20 | **1.850970 mm** |
| doy 120 | **5.769417 mm** |
| doy 210 | **11.015229 mm** |

> Le coefficient `0.77 × Rs` du rayonnement net courtes longueurs d'onde est **volontairement** conservé tel quel : il reproduit fidèlement le notebook de recherche d'origine.

**Extension ML** — `prediction-service` sert un **vrai modèle entraîné**. Le moteur
hybride (FAO-56 + boosting résiduel, quantiles conformes) est produit par
`OLV3_NOTEBOOK_UNIQUE_v2_remarques_corrige.ipynb` et exposé par un worker Python,
`ml-inference-service`. `MlDoseModel` appelle ce worker via REST et retombe sur
`Fao56DoseModel` s'il est injoignable : le système ne tombe jamais en panne.

```bash
# dose en mm avec intervalle conforme, servie par le modèle entraîné
POST /api/v1/predictions
{ "parcelId": "…", "horizonDays": 7, "et0SumMm": 52, "etcSumMm": 36, … }
→ { "modelCode": "hybrid-h7", "modelVersion": "olv3-step1-42",
    "doseMm": 63.0, "lowMm": 60.13, "highMm": 72.78,
    "strategy": "CONFORMAL_GLISSANT", "degraded": false }

# état de la liaison au worker
GET /api/v1/models/inference
→ { "reachable": true, "modelVersion": "olv3-step1-42", "featureCount": 32, … }
```

Détails, contrat HTTP, règles métier et procédure de réentraînement :
[docs/ML_INFERENCE.md](docs/ML_INFERENCE.md).

---

## Prérequis

- **JDK 21** (Temurin)
- **Maven 3.9+**
- **Docker** + Docker Compose
- ~4 Go de RAM pour l'ensemble des conteneurs + services

---

## Démarrage

### 1. Infrastructure

```bash
cd infrastructure/docker
docker compose up -d
```

Lance 5 conteneurs : PostgreSQL core, PostGIS, TimescaleDB, RabbitMQ, Redis. Les bases et rôles applicatifs sont créés automatiquement par les scripts de `infrastructure/docker/init/`.

### 2. Construction

```bash
mvn clean install -DskipTests
```

### 3. Ordre de démarrage

L'ordre importe : Eureka d'abord, puis la passerelle, puis les services.

```bash
java -jar infrastructure/discovery-server/target/*.jar          # 8761
java -jar infrastructure/api-gateway/target/*.jar               # 8080
java -jar services/auth-service/target/*.jar                    # 8082
java -jar services/farm-service/target/*.jar                  # 8083
java -jar services/weather-service/target/*.jar                 # 8084
java -jar services/forecast-service/target/*.jar                # 8086
java -jar services/sensor-service/target/*.jar                  # 8087
java -jar services/irrigation-service/target/*.jar          # 8089
java -jar services/monitoring-service/target/*.jar              # 8090
java -jar services/alert-service/target/*.jar                   # 8092
java -jar services/report-service/target/*.jar                  # 8093
java -jar services/prediction-service/target/*.jar              # 8094
java -jar services/analytics-service/target/*.jar               # 8095
java -jar services/notification-service/target/*.jar             # 8096
```

Console Eureka : <http://localhost:8761>

---

## Docker

Toute la plateforme — infrastructure, 12 applications et la PWA — se lance d'une seule commande.
Les images sont construites sur place : `infrastructure/docker/Dockerfile` compile chaque module
Maven (multi-étapes : JDK → JRE Alpine), `web/Dockerfile` produit le bundle Vite servi par nginx.

```bash
cd infrastructure/docker
docker compose up -d --build
```

| Adresse | Contenu |
|---|---|
| <http://localhost> | PWA OliveSmart (nginx, qui relaie `/api` vers la passerelle) |
| <http://localhost:8080> | API Gateway (accès direct, utile pour `curl`) |
| <http://localhost:8761> | Console Eureka |
| <http://localhost:15672> | Console RabbitMQ (`olive` / `olive_dev_pwd`) |

Reconstruire un seul service après une modification :

```bash
docker compose up -d --build irrigation-service
```

Suivre les journaux : `docker compose logs -f --tail 100 analytics-service`.

### Ce qui est automatisé

- **Bases et rôles** : les scripts de `infrastructure/docker/init/` créent les 3 serveurs
  (PostgreSQL core, PostGIS pour `farm-service`, TimescaleDB) et les 11 bases métier au premier
  démarrage du volume.
- **Hôtes** : le profil Spring `docker` (dans `infrastructure/common-config/application-docker.yml`,
  monté en lecture seule sur `/config`) remplace `localhost` par les noms de services Compose
  (`rabbitmq`, `redis`, `discovery-server`, `auth-service`…).
- **Datasources** : surchargées par service via `SPRING_DATASOURCE_URL` dans le compose.
- **Santé** : healthchecks sur les bases, RabbitMQ, Redis, la passerelle et la PWA ; les services
  attendent le démarrage d'Eureka et la santé de leur base avant de se lancer.
- **Ordre** : Eureka → services → passerelle → nginx.

### Infrastructure seule (développement Java local)

Pour garder les services lancés par `java -jar` sur la machine et ne conteneuriser que
l'infrastructure :

```bash
docker compose up -d postgres-core postgres-farm timescaledb rabbitmq redis
```

Les ports exposés (5433, 5434, 5435, 5672, 6379) sont ceux attendus par les `application.yml` locaux.
Ajouter `kafka` au besoin : `docker compose --profile full up -d`.

### Arrêt

```bash
docker compose down            # les volumes sont conservés
docker compose down -v         # repartir de bases vides
```

---

## Front PWA

Application React 18 + TypeScript + Vite + TanStack Query + Tailwind, installable (manifest et
service worker générés par `vite-plugin-pwa`). Elle parle à l'API exclusivement via `/api`, donc
la même image fonctionne derrière nginx ou en développement.

```bash
cd web
npm install
npm run dev      # http://localhost:5173, proxy /api -> http://localhost:8080
npm run build    # tsc -b + vite build -> web/dist
```

Un seul build suffit pour Docker : `docker compose build web`.

Espaces disponibles, filtrés selon le rôle porté par le jeton :

| Espace | Rôle | Fonctions |
|---|---|---|
| Exploitant | `EXPLOITANT` | Déclarer une parcelle, demander une recommandation, suivre les statuts |
| Agronome | `AGRONOME` | File de validation, décision `VALIDEE` / `REJETEE`, traçabilité |
| Planificateur | `PLANIFICATEUR` | Bilan hydrique par parcelle, volumes de campagne |
| Modèles & qualité | `ML_ENGINEER` | Catalogue, promotion de version, RMSE/biais/couverture, dérive KS, alertes |
| Administration | `ADMIN` | Exploitations de la plateforme |

---

## API

Toutes les requêtes passent par la passerelle sur **`http://localhost:8080`**.

### Authentification

```bash
# Inscription (mot de passe : 10 caracteres minimum, roles obligatoires)
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"agronome@olivesmart.ma","password":"Secret123!","fullName":"Yasmine A.","roles":["AGRONOME"]}'

# Connexion → { "accessToken": "...", "refreshToken": "..." }
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"agronome@olivesmart.ma","password":"Secret123!"}'
```

> Les comptes de demonstration dotes de tous les roles (`ADMIN`, `EXPLOITANT`,
> `AGRONOME`, `PLANIFICATEUR`, `ML_ENGINEER`) n'existent plus en base.
> Pour en recreer un et remplir un scenario complet (exploitation, parcelle,
> sonde, mesure, recommandation), executez :
>
> ```powershell
> powershell -ExecutionPolicy Bypass -File .\scripts\demo-seed.ps1
> ```
>
> Identifiants produits : `demo.prof@olivesmart.ma` / `DemoOLIVE2026!`.

### Recommandation

```bash
curl -X POST http://localhost:8080/api/v1/irrigation/recommendations \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"parcelId":"<uuid>","horizonDays":7}'
```

Réponse :

```json
{
  "id": "…",
  "parcelId": "…",
  "recommendedDoseMm": 4.2,
  "intervalLowMm": 3.2,
  "intervalHighMm": 5.3,
  "horizonDays": 7,
  "modelCode": "hybrid-fao56",
  "modelVersion": "1.0.0",
  "flags": [],
  "degraded": false,
  "issuedAt": "2026-07-15T06:00:00Z"
}
```

### Autres points d'entrée

| Méthode | Chemin | Service |
|---|---|---|
| `GET` / `POST` | `/api/v1/farms` | farm |
| `GET` / `POST` | `/api/v1/parcels` | farm |
| `GET` | `/api/v1/weather/**` | weather |
| `GET` | `/api/v1/forecasts/parcels/{id}` | forecast |
| `GET` | `/api/v1/sensors/parcels/{id}/freshness` | sensor |
| `GET` | `/api/v1/irrigation/recommendations/parcels/{id}` | recommendation |
| `GET` | `/api/v1/predictions` | prediction |
| `GET` | `/api/v1/analytics/quality` | analytics |
| `GET` | `/api/v1/notifications` | notification |
| `GET` | `/api/v1/alerts` | alert |
| `GET` | `/api/v1/monitoring/**` | monitoring |
| `GET` | `/api/v1/reports/**` | report |

Les erreurs suivent **RFC 7807** (`application/problem+json`) avec un `code` métier stable.

---

## Tests

```bash
mvn test                                        # tout
mvn -pl services/irrigation-service test    # un module
```

Couverture actuelle des tests unitaires (**121 tests**, tous verts) :

| Module | Tests |
|---|---|
| `common-domain` | 34 |
| `auth-service` | 4 |
| `farm-service` | 7 |
| `weather-service` | 5 |
| `forecast-service` | 3 |
| `sensor-service` | 7 |
| `irrigation-service` | 28 |
| `prediction-service` | 5 |
| `analytics-service` | 6 |
| `notification-service` | 5 |
| `alert-service` | 8 |
| `monitoring-service` | 6 |
| `report-service` | 7 |

---

## Structure du projet

```
OliveSmart/
├── pom.xml                          # POM parent (Spring Boot 3.3.5, Java 21)
├── common/
│   ├── common-domain/               # Science agronomique pure, sans Spring
│   ├── common-web/                  # Erreurs RFC 7807, trace, sécurité
│   └── common-messaging/            # Contrats d'événements, topologie AMQP
├── infrastructure/
│   ├── discovery-server/            # Eureka
│   ├── api-gateway/                 # Spring Cloud Gateway
│   └── docker/                      # docker-compose + scripts d'init
├── services/
│   ├── auth-service/
│   ├── farm-service/
│   ├── weather-service/
│   ├── forecast-service/
│   ├── sensor-service/
│   ├── irrigation-service/          # ★ cœur scientifique
│   ├── prediction-service/          # catalogue de modèles, versions, calibrations
│   ├── analytics-service/           # qualité, dérive KS, indicateurs agro
│   ├── notification-service/        # envois EMAIL / SMS / WHATSAPP
│   ├── alert-service/
│   ├── monitoring-service/
│   └── report-service/
└── docs/
    └── PLAN.md                      # Plan de réalisation détaillé
```

Chaque service suit la même organisation en couches :

```
ma.olivesmart.<service>/
├── api/              # Contrôleurs REST + DTO
├── application/      # Cas d'usage, orchestration
├── domain/           # Entités, agrégats, règles métier
├── infrastructure/   # Persistance, adaptateurs, messagerie
└── config/           # Sécurité, propriétés, beans
```

Le front `web/` suit lui aussi une découpe par responsabilité :

```
web/src/
├── api/              # Client HTTP, types, endpoints
├── auth/             # Session JWT, contexte React
├── components/       # Coquille applicative, composants d'interface
├── pages/            # Connexion, tableau de bord, compte
└── spaces/           # Exploitant, Agronome, Planificateur, Admin, ML
```

---

## Licence

Projet académique — usage de recherche.
