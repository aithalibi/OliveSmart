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
   │  auth    │          │   parcel       │        │  weather    │
   │  8082    │          │   8083         │        │  8084       │
   └──────────┘          └───────┬────────┘        └─────────────┘
                                 │
   ┌──────────┐   ┌──────────────▼──┐   ┌──────────────────┐
   │ sensor   │   │   forecast      │   │  recommendation  │
   │ 8087     │   │   8086          │──▶│  8089  (cœur)    │
   └──────────┘   └─────────────────┘   └────────┬─────────┘
                                                 │
                    ┌────────────────────────────┼────────────┐
                    │                            │            │
             ┌──────▼──────┐          ┌──────────▼──┐  ┌──────▼──────┐
             │   alert     │          │ report      │  │ monitoring  │
             │   8092      │          │ 8093        │  │ 8090        │
             └─────────────┘          └─────────────┘  └─────────────┘

                    discovery-server 8761 (Eureka)  ·  RabbitMQ 5672
```

L'authentification est centralisée : la passerelle valide le JWT (RS256, JWKS de `auth-service`) puis propage l'identité aux services internes via des en-têtes de confiance. Chaque service est **stateless** et applique ses propres autorisations avec `@EnableMethodSecurity`.

La communication inter-services est **résiliente par conception** : si `forecast-service` ou `sensor-service` est indisponible, `recommendation-service` ne renvoie pas d'erreur mais dégrade la recommandation (drapeaux `WEATHER_STALE` / `SENSOR_STALE`, intervalle de confiance élargi ×2).

---

## Services

| Module | Port | Rôle | Base de données |
|---|---|---|---|
| `auth-service` | 8082 | Comptes, rôles, émission JWT RS256, JWKS | `authdb` (PostgreSQL) |
| `parcel-service` | 8083 | Parcelles, texture de sol, TAW/RAW, géométrie | `parceldb` (PostGIS) |
| `weather-service` | 8084 | Relevés météo, calcul ET₀ Penman-Monteith | `weatherdb` (TimescaleDB) |
| `forecast-service` | 8086 | Prévision de pluie / ET₀ à horizon *n* jours | `forecastdb` (TimescaleDB) |
| `sensor-service` | 8087 | Capteurs d'humidité du sol, fraîcheur des mesures | `sensordb` (TimescaleDB) |
| `recommendation-service` | 8089 | **Cœur scientifique** : dose d'irrigation | `recodb` (PostgreSQL) |
| `monitoring-service` | 8090 | Supervision, couverture capteurs, heartbeat | `monitoringdb` (TimescaleDB) |
| `alert-service` | 8092 | Alertes agronomiques, sévérité, acquittement | `alertdb` (PostgreSQL) |
| `report-service` | 8093 | Lecture CQRS : journal d'irrigation et d'alertes | `reportdb` (PostgreSQL) |
| `discovery-server` | 8761 | Annuaire Eureka | — |
| `api-gateway` | 8080 | Point d'entrée, routage, validation JWT | — |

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

**Extension ML** — `Predictor` est une interface. L'implémentation actuelle est purement Java (FAO-56). Un modèle entraîné (ONNX/LSTM) s'y branche sans toucher au reste du service.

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
java -jar services/parcel-service/target/*.jar                  # 8083
java -jar services/weather-service/target/*.jar                 # 8084
java -jar services/forecast-service/target/*.jar                # 8086
java -jar services/sensor-service/target/*.jar                  # 8087
java -jar services/recommendation-service/target/*.jar          # 8089
java -jar services/monitoring-service/target/*.jar              # 8090
java -jar services/alert-service/target/*.jar                   # 8092
java -jar services/report-service/target/*.jar                  # 8093
```

Console Eureka : <http://localhost:8761>

---

## API

Toutes les requêtes passent par la passerelle sur **`http://localhost:8080`**.

### Authentification

```bash
# Inscription
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"agronome@olivesmart.ma","password":"Secret123!","fullName":"Yasmine A."}'

# Connexion → { "accessToken": "...", "refreshToken": "..." }
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"agronome@olivesmart.ma","password":"Secret123!"}'
```

### Recommandation

```bash
curl -X POST http://localhost:8080/api/v1/recommendations \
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
| `GET` / `POST` | `/api/v1/parcels` | parcel |
| `GET` | `/api/v1/weather/**` | weather |
| `GET` | `/api/v1/forecasts/parcels/{id}` | forecast |
| `GET` | `/api/v1/sensors/parcels/{id}/freshness` | sensor |
| `GET` | `/api/v1/recommendations/parcels/{id}` | recommendation |
| `GET` | `/api/v1/alerts` | alert |
| `GET` | `/api/v1/monitoring/**` | monitoring |
| `GET` | `/api/v1/reports/**` | report |

Les erreurs suivent **RFC 7807** (`application/problem+json`) avec un `code` métier stable.

---

## Tests

```bash
mvn test                                        # tout
mvn -pl services/recommendation-service test    # un module
```

Couverture actuelle des tests unitaires (**99 tests**, tous verts) :

| Module | Tests |
|---|---|
| `common-domain` | 34 |
| `auth-service` | 4 |
| `parcel-service` | 3 |
| `weather-service` | 5 |
| `forecast-service` | 3 |
| `sensor-service` | 7 |
| `recommendation-service` | 22 |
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
│   ├── parcel-service/
│   ├── weather-service/
│   ├── forecast-service/
│   ├── sensor-service/
│   ├── recommendation-service/      # ★ cœur scientifique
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

---

## Licence

Projet académique — usage de recherche.
