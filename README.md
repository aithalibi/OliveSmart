# OliveSmart Maroc

*Transformer des signaux de terrain incomplets en une dose d'irrigation journalière explicable*

**EMSI Marrakech · SAI-7 · Sujet 2.8**

[![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Cloud Gateway](https://img.shields.io/badge/Spring%20Cloud%20Gateway-2023.0-6DB33F?logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud-gateway)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![React](https://img.shields.io/badge/React-18-61DAFB?logo=react&logoColor=black)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.5-3178C6?logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![Vite](https://img.shields.io/badge/Vite-5-646CFF?logo=vite&logoColor=white)](https://vitejs.dev/)
[![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-3-06B6D4?logo=tailwindcss&logoColor=white)](https://tailwindcss.com/)
[![FastAPI](https://img.shields.io/badge/FastAPI-0.115-009688?logo=fastapi&logoColor=white)](https://fastapi.tiangolo.com/)
[![scikit-learn](https://img.shields.io/badge/scikit--learn-1.10-F7931E?logo=scikitlearn&logoColor=white)](https://scikit-learn.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)](https://www.docker.com/)

---

## Vue d'ensemble

L'oléiculture marocaine consomme l'essentiel de son eau d'irrigation en période de pointe estivale,
alors que les relevés de sondes sont rares et que les prévisions météo locales sont peu fiables.
**OliveSmart** transforme ces signaux incomplets en une **dose d'irrigation journalière exploitable**,
accompagnée d'un intervalle de confiance et d'une traçabilité complète de la décision.

Le moteur scientifique implémente le travail de recherche
*« Water-Balance, Machine-Learning and Hybrid Models for Short-Term Olive Irrigation Dose
Recommendation: A Simulator-Based Comparison »* : bilan hydrique **FAO-56 Penman-Monteith**,
modèle **hybride** (FAO-56 + boosting résiduel sur quantiles conformes) et repli déterministe
lorsque l'inférence n'est pas disponible.

Le système est volontairement **résilient par conception** : aucune dépendance ne peut faire
échouer une recommandation. Une panne du worker Python dégrade la provenance
(`prediction_source = FAO_FALLBACK`) sans interrompre le service.

## Pourquoi OliveSmart ?

### Décision explicable
Chaque dose est le résultat d'une chaîne nommée
(`SignalCollector → Predictor → DoseGuardRails → Recommendation`), pas d'une boîte noire.

### Dégradation gracieuse
Modèle ML, repli FAO-56, et blocage explicite si la sonde est muette depuis plus de 3 jours
(règle issue du rapport de recherche).

### Garde-fous agronomiques
Plafond journalier, pluie significative, quota parcellaire, seuil de dose négligeable,
appliqués **dans un ordre sémantiquement significatif**.

### Multi-acteurs
Cinq espaces (Exploitant, Agronome, Planificateur, Admin, Moteur ML) filtrés par le rôle porté
dans le jeton, derrière une seule PWA.

### Sécurité centralisée
JWT RS256 validé une seule fois à la passerelle, identité propagée aux services internes par
en-têtes de confiance ; chaque service applique ses propres autorisations avec
`@EnableMethodSecurity`.

### Empreinte minimale
Neuf conteneurs seulement — pas d'annuaire de services, pas de plateforme d'orchestration :
un MVP que l'on peut lire, lancer et comprendre en une commande.

### Bus d'événements ciblé
RabbitMQ porte exactement deux événements métier d'audit, hors du chemin critique : une décision
ou une irrigation reste valide même broker éteint.

## Stack technique

![Java](https://img.shields.io/badge/Java_21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_3.3.5-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Cloud Gateway](https://img.shields.io/badge/Spring_Cloud_Gateway-6DB33F?style=for-the-badge&logo=spring&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ_3.13-FF6600?style=for-the-badge&logo=rabbitmq&logoColor=white)
![React](https://img.shields.io/badge/React_18-61DAFB?style=for-the-badge&logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript_5.5-3178C6?style=for-the-badge&logo=typescript&logoColor=white)
![Vite](https://img.shields.io/badge/Vite_5-646CFF?style=for-the-badge&logo=vite&logoColor=white)
![Tailwind CSS](https://img.shields.io/badge/Tailwind_CSS_3-06B6D4?style=for-the-badge&logo=tailwindcss&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&logo=fastapi&logoColor=white)
![scikit-learn](https://img.shields.io/badge/scikit--learn_1.10-F7931E?style=for-the-badge&logo=scikitlearn&logoColor=white)
![Docker](https://img.shields.io/badge/Docker_Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)

Versions et usage de chaque brique : [Stack technique détaillée](#stack-technique-détaillée).

---

## Architecture logicielle

![Architecture Docker d'OliveSmart : applications clientes, API Gateway, cinq services métier, Event Bus et bases PostgreSQL](docs/architecture-olivesmart.png)

Un point d'entrée unique, cinq services métier, et trois briques d'infrastructure pour servir les
applications clientes.

```
                     navigateur
                         │
              ┌──────────▼───────────┐
              │   web (nginx)   3000 │   PWA React
              └──────────┬───────────┘
                         │ /api
              ┌──────────▼───────────┐
              │  api-gateway    8080 │   JWT RS256, routage, X-User-*
              └──────────┬───────────┘
                         │
        ┌────────────────┼─────────────────┐
        │                │                 │
┌───────▼──────┐ ┌───────▼───────┐ ┌───────▼────────────┐
│ auth         │ │ farm          │ │ irrigation         │
│ 8082         │ │ 8083          │ │ 8089  (cœur)       │
│ authdb       │ │ farmdb        │ │ irrigdb            │
└──────────────┘ └───────┬───────┘ └───────┬────────────┘
                         │                 │ HTTP /v1/predict
                         │        ┌────────▼─────────────┐
                         │        │ ml-inference  8097   │
                         │        │ FastAPI + OLV-3      │
                         │        └──────────────────────┘
                         │                 │ AMQP (événements d'audit)
                         │        ┌────────▼─────────────┐
                         │        │ rabbitmq      5672   │
                         │        │ console      15672   │
                         │        └──────────────────────┘
                 ┌───────▼───────────────────────────────┐
                 │ postgres : authdb · farmdb · irrigdb  │
                 └───────────────────────────────────────┘
```

Les mesures terrain (relevés météo, sondes d'humidité, prévisions) ont été **absorbées par
`farm-service`** : elles sont le plus proche parent de la parcelle et évitent deux sauts réseau
sur le chemin critique de la recommandation.

| Module | Port | Rôle | Base de données |
|---|---|---|---|
| `auth-service` | 8082 | Comptes, rôles, émission JWT RS256, JWKS | `authdb` |
| `farm-service` | 8083 | Exploitations, parcelles, profil agronomique, affectations, **mesures terrain** | `farmdb` |
| `irrigation-service` | 8089 | **Cœur scientifique** : recommandation, décision, bilan hydrique, garde-fous | `irrigdb` |
| `ml-inference-service` | 8097 | Worker FastAPI servant les artefacts OLV-3 | — (`bundle.pkl`) |
| `rabbitmq` | 5672 / 15672 | Bus d'événements : publication et audit des décisions d'irrigation | — (`rabbitmq-data`) |
| `redis` | 6379 (interne) | Réservé (cache partagé), non branché par le code actuel | — (`redis-data`) |
| `api-gateway` | 8080 | Point d'entrée, routage, validation JWT | — |
| `web` | 3000 | PWA React (Exploitant / Agronome / Planificateur / Admin / ML) | — |
| `postgres` | 5432 (interne) | Instance unique hébergeant `authdb`, `farmdb`, `irrigdb` | — |

L'interface est entièrement en français. Les cinq espaces sont des **vues filtrées par rôle** d'une
seule PWA : il n'y a pas un front par rôle, ni un microservice par rôle.

### Captures d'écran

#### Connexion

![Page de connexion OliveSmart, avec les onglets Connexion et Créer un compte](docs/captures/01-login.png)

#### Tableau de bord de l'exploitant

![Tableau de bord : indicateurs, dernières doses recommandées, provenance des doses et planning 7 jours](docs/captures/02-dashboard-exploitant.png)

#### Espace exploitant : parcelles, bilan hydrique et mesures terrain

![Espace exploitant avec la parcelle sélectionnée, le bilan hydrique et les onglets de saisie](docs/captures/03-espace-exploitant.png)

#### Espace agronome : file de validation et traçabilité

![File de validation agronome avec les recommandations en attente et leur historique de décision](docs/captures/04-espace-agronome.png)

#### Espace planificateur : volumes de campagne

![Espace planificateur affichant les volumes par parcelle et le planning des tours d'eau](docs/captures/05-espace-planificateur.png)

#### Moteur ML : état du worker et variables utilisées

![Espace moteur ML affichant la version du modèle, sa source active et ses garde-fous](docs/captures/06-espace-ml.png)

#### Administration : exploitations et rôles

![Espace administration listant les exploitations avec leur propriétaire et les rôles du compte](docs/captures/07-espace-admin.png)

**Rôles applicatifs** : `EXPLOITANT`, `AGRONOME`, `PLANIFICATEUR`, `ML_ENGINEER`, `ADMIN`,
plus le rôle technique `SERVICE` réservé aux appels inter-services.

**Bibliothèques communes**

| Module | Contenu |
|---|---|
| `common-domain` | FAO-56 Penman-Monteith, `DoseGuardRails`, constantes agronomiques, textures de sol |
| `common-web` | Gestion d'erreurs RFC 7807, `TraceIdFilter`, filtre d'authentification passerelle |
| `common-messaging` | Événements métier, topologie RabbitMQ, publication tolérante aux pannes |

Les onze modules hors périmètre (`alert`, `analytics`, `forecast`, `monitoring`, `notification`,
`prediction`, `report`, `sensor`, `weather`, `discovery-server`) ont été supprimés du dépôt : le
MVP ne conserve que les neuf conteneurs décrits ci-dessus.

### Bus d'événements

OliveSmart reste majoritairement **synchrone** : le chemin critique (l'exploitant demande une
dose, il l'obtient) ne passe jamais par le bus. RabbitMQ ne transporte que deux **événements
d'audit**, publiés *après* la persistance de la transaction métier.

```
irrigation-service ──publish──▶ olivesmart.events (topic)
                                     │
              irrigation.recommandation.validee ──▶ olivesmart.irrigation.decisions
              irrigation.recommandation.rejetee ──▶     (1 consommateur)
              irrigation.application.declaree   ──▶ olivesmart.irrigation.applications
                                                        (1 consommateur)
```

| Élément | Valeur |
|---|---|
| Exchange | `olivesmart.events` (topic, durable) |
| Routing keys | `irrigation.recommandation.validee` · `irrigation.recommandation.rejetee` · `irrigation.application.declaree` |
| Files | `olivesmart.irrigation.decisions` · `olivesmart.irrigation.applications` |
| Sérialisation | JSON (`Jackson2JsonMessageConverter`) — jamais Java serialisé |
| Console | <http://localhost:15672> (`olive` / `olive_dev_pwd`) |

**Principe de conception** — un broker injoignable ne doit jamais faire échouer un cas d'usage.
`RabbitEventPublisher` intercepte `RuntimeException`, incrémente un compteur d'échecs et journalise
un avertissement ; la réponse HTTP reste `200`. Ce comportement est vérifié dans le plan de tests.

`interrupteur` — `olivesmart.messaging.enabled=false` remplace le publieur par un no-op et
n'enregistre aucune file. Le service démarre alors sans broker, ce qui protège les tests isolés
et les exécutions hors ligne.

---

## Sommaire

- [Vue d'ensemble](#vue-densemble)
- [Pourquoi OliveSmart ?](#pourquoi-olivesmart-)
- [Architecture logicielle](#architecture-logicielle)
  - [Captures d'écran](#captures-décran)
  - [Bus d'événements](#bus-dévénements)
- [Fonctionnalités](#fonctionnalités)
- [Moteur scientifique](#moteur-scientifique)
  - [Étude de machine learning](#étude-de-machine-learning)
- [Stack technique détaillée](#stack-technique-détaillée)
- [Structure du projet](#structure-du-projet)
- [Configuration Docker](#configuration-docker)
- [Démarrage](#démarrage)
- [API](#api)
- [Parcours de démonstration](#parcours-de-démonstration)
- [Front PWA](#front-pwa)
- [Tests](#tests)
- [Documents](#documents)
- [Contact](#contact)
- [Licence](#licence)

---

## Fonctionnalités

### Irrigation
- Recommandation de dose par parcelle et par horizon (`1–14` jours), avec intervalle de confiance.
- Bilan hydrique FAO-56 Penman-Monteith, ET₀ calculée puis convertie en déficit net.
- Provenance systématiquement enregistrée (`ML` ou `FAO_FALLBACK`) avec la cause du repli.
- Décision agronome (`VALIDEE` / `REJETEE`) obligatoire avant toute déclaration d'irrigation.
- Déclaration d'irrigation réelle (durée, débit) convertie en volume et en lame d'eau.

### Données terrain
- Exploitations, parcelles, profil agronomique (texture de sol, stade cultural, quota).
- Sondes d'humidité avec fraîcheur des mesures (`/freshness`) et blocage au-delà de 3 jours.
- Relevés météo journaliers et prévisions climatologiques déterministes du Haouz.

### Plateforme
- Inscription libre limitée au rôle `EXPLOITANT` (protection contre l'escalade de privilèges).
- Attribution des autres rôles par un administrateur.
- Erreurs normalisées **RFC 7807** (`application/problem+json`) avec un code métier stable.
- PWA installable, fonctionnant hors ligne pour la coquille applicative.
- Santé de la chaîne exposée : `/actuator/health` par service, `/api/v1/irrigation/model-status`.

---

## Moteur scientifique

```
SignalCollector  ──▶  Predictor  ──▶  DoseGuardRails  ──▶  Recommendation
 (agrégation         (bilan          (plafond, pluie,      (persistance
  résiliente)         hydrique        quota, seuil)         + événement)
                      FAO-56)
```

**1. Bilan hydrique** — `WaterBalancePredictor` calcule le déficit net sur l'horizon demandé à
partir de l'ET₀ et de la pluie efficace :

```
ETc = Kc × ET₀          avec Kc = 0.70 (doy 121–304, saison d'irrigation) sinon 0.65
Pe  = 0.8 × P           si P > 5 mm, sinon 0
Déficit = Σ ETc − Σ Pe
```

**2. Garde-fous** — `DoseGuardRails` applique quatre règles, **dans un ordre sémantiquement
significatif** :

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

> Le coefficient `0.77 × Rs` du rayonnement net courtes longueurs d'onde est **volontairement**
> conservé tel quel : il reproduit fidèlement le notebook de recherche d'origine.

**Extension ML** — `ml-inference-service` sert un **vrai modèle entraîné**. Le moteur hybride
(FAO-56 + boosting résiduel, quantiles conformes) est produit par
`OLV3_NOTEBOOK_UNIQUE_v2_remarques_corrige.ipynb` et exposé par un worker FastAPI.
`irrigation-service` projette les 32 variables d'entrée et appelle ce worker via REST ; s'il est
injoignable, il retombe sur le modèle FAO-56 local : le système ne tombe jamais en panne.

Détails, contrat HTTP, règles métier et procédure de réentraînement :
[docs/ML_INFERENCE.md](docs/ML_INFERENCE.md).

### Étude de machine learning

Le pipeline compare plusieurs familles de modèles sur le même jeu de test saisonnier (campagnes
2022–2024) afin de mesurer l'apport réel du machine learning par rapport au bilan hydrique seul.
La cible est la **dose nécessaire sur 7 jours (mm)** ; le protocole est décrit dans
[docs/ML_INFERENCE.md](docs/ML_INFERENCE.md).

| Modèle | Famille | Rôle dans le système |
|---|---|---|
| Climatologie naïve | Référence | Borne basse — moyenne saisonnière, aucun signal |
| FAO-56 sans sonde (bilan seul) | Déterministe | Repli hors ligne |
| FAO-56 + sonde (recalage) | Déterministe | Repli hors ligne, sonde disponible |
| Random Forest | ML pur | Comparaison |
| Gradient Boosting | ML pur | Comparaison |
| **Hybride FAO-56 + boosting résiduel** | Hybride | **Servi par `ml-inference-service`** |

Les métriques produites par le notebook pour chaque modèle, chaque graine et chaque horizon
(3, 7 et 14 jours) sont : `MAE`, `RMSE`, `R²`, leur variante restreinte à la saison d'irrigation,
le `Biais_saison`, le taux de **sous-irrigation risquée** (`Sous_irrig_%`, dose prédite inférieure
de plus de `1.5 × horizon` à la dose nécessaire) et la **sur-irrigation moyenne** (`Sur_irrig_mm`).

Les valeurs exactes par horizon sont figées dans le bundle servi, pas dans ce dépôt : elles
dépendent de la graine et de la version du jeu météo. Pour les afficher sur votre installation :

```bash
curl http://localhost:8080/api/v1/irrigation/model-status
```

La réponse expose la `version` du modèle (`olv3-1.0-seed42`), les hyperparamètres retenus, les
bornes conformes (`qLowMm`, `qHighMm`, `qSafetyMm`) et les métriques enregistrées à
l'entraînement. Un écart entre l'API et le notebook supérieur à `0.5 mm` de RMSE saisonnier
signale une désynchronisation des artefacts.

---

## Stack technique détaillée

#### Backend
| Technologie | Usage |
|---|---|
| Java 21 (Temurin) | Langage des quatre services et de la passerelle |
| Spring Boot 3.3.5 | Conteneur applicatif, configuration, actuator |
| Spring Cloud Gateway 2023.0 | Routage, validation JWT, propagation d'identité |
| Spring Security + `@EnableMethodSecurity` | Autorisations par rôle et par méthode |
| Spring Data JPA + Hibernate 6 | Persistance |
| Flyway | Migrations versionnées (`db/migration/`) |
| Maven 3.9 | Build multi-modules |
| JJWT (RS256) | Signature et validation des jetons |

#### Frontend
| Technologie | Usage |
|---|---|
| React 18 + TypeScript 5.5 | Interface |
| Vite 5 | Serveur de développement et build |
| TanStack Query | Cache et invalidation des appels API |
| Tailwind CSS 3 | Styles |
| `vite-plugin-pwa` | Manifest et service worker |

#### Données
| Technologie | Usage |
|---|---|
| PostgreSQL 16 | Trois bases logiques dans une instance unique |
| RabbitMQ 3.13 | Bus d'événements d'audit (`olivesmart.events`) |
| Docker Compose | Orchestration des neuf conteneurs |

#### Machine Learning
| Technologie | Usage |
|---|---|
| FastAPI + Uvicorn | Worker d'inférence (`services/ml-inference-service`) |
| scikit-learn 1.10 | Modèle hybride OLV-3 (`bundle.pkl`) |
| NumPy / pandas | Projection des 32 variables d'entrée |

---

## Structure du projet

```
OliveSmart/
├── pom.xml                          # POM parent (Spring Boot 3.3.5, Java 21)
├── common/
│   ├── common-domain/               # Science agronomique pure, sans Spring
│   ├── common-web/                  # Erreurs RFC 7807, trace, sécurité
│   └── common-messaging/            # Événements + topologie RabbitMQ
├── infrastructure/
│   ├── api-gateway/                 # Spring Cloud Gateway
│   └── docker/                      # docker-compose + Dockerfile + init SQL
├── services/
│   ├── auth-service/                # comptes, rôles, JWKS
│   ├── farm-service/                # exploitations, parcelles, mesures terrain
│   ├── irrigation-service/          # ★ cœur scientifique + client ML
│   └── ml-inference-service/        # worker FastAPI OLV-3
├── scripts/
│   └── demo-seed.ps1                # jeu de démonstration complet
├── web/                             # PWA React + Vite
├── start.sh                         # build + démarrage + attente de santé
└── docs/
    ├── architecture-olivesmart.png  # diagramme d'architecture
    ├── captures/                    # captures d'écran de la PWA
    ├── PLAN.md                      # Plan de réalisation détaillé
    └── ML_INFERENCE.md              # Contrat du worker Python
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

## Configuration Docker

Toute la plateforme — infrastructure, quatre applications Java, le worker ML et la PWA — se
lance d'une seule commande. Les images sont construites sur place :
`infrastructure/docker/Dockerfile` compile les modules Maven (multi-étapes JDK → JRE Alpine),
`web/Dockerfile` produit le bundle Vite servi par nginx.

### `infrastructure/docker/docker-compose.yml`

Extrait des services applicatifs ; le fichier complet déclare aussi `postgres`, `farm-service`,
`ml-inference-service`, `rabbitmq`, `redis`, le réseau `olivesmart` et les volumes `pg-data`,
`rabbitmq-data` et `redis-data`.

```yaml
name: olivesmart

x-app: &app
  restart: unless-stopped
  networks:
    - olivesmart
  volumes:
    - ../common-config:/config:ro

services:

  postgres:
    image: postgres:16-alpine
    container_name: olivesmart-postgres
    environment:
      POSTGRES_USER: olive
      POSTGRES_PASSWORD: olive_dev_pwd
      POSTGRES_DB: postgres
    volumes:
      - pg-data:/var/lib/postgresql/data
      - ./init/core:/docker-entrypoint-initdb.d:ro   # crée authdb, farmdb, irrigdb
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U olive -d postgres"]

  auth-service:
    <<: *app
    build:
      context: ../..
      dockerfile: infrastructure/docker/Dockerfile
      args:
        MODULE: services/auth-service
    environment:
      SERVER_PORT: 8082
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/authdb
      SPRING_DATASOURCE_USERNAME: auth_svc
      SPRING_DATASOURCE_PASSWORD: auth_dev_pwd
    depends_on:
      postgres:
        condition: service_healthy

  irrigation-service:
    <<: *app
    build:
      context: ../..
      dockerfile: infrastructure/docker/Dockerfile
      args:
        MODULE: services/irrigation-service
    environment:
      SERVER_PORT: 8089
      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/irrigdb
      SPRING_DATASOURCE_USERNAME: irrig_svc
      SPRING_DATASOURCE_PASSWORD: irrig_dev_pwd
      FARM_SERVICE_URL: http://farm-service:8083
      ML_INFERENCE_URL: http://ml-inference-service:8097
      ML_SERVICE_TOKEN: ${ML_SERVICE_TOKEN:-}
      RABBITMQ_HOST: rabbitmq
      RABBITMQ_PORT: 5672
      RABBITMQ_USERNAME: olive
      RABBITMQ_PASSWORD: olive_dev_pwd
    depends_on:
      rabbitmq:
        condition: service_healthy

  rabbitmq:
    image: rabbitmq:3.13-management-alpine
    container_name: olivesmart-rabbitmq
    <<: *app
    environment:
      RABBITMQ_DEFAULT_USER: olive
      RABBITMQ_DEFAULT_PASS: olive_dev_pwd
    ports:
      - "15672:15672"          # console de gestion, 5672 reste interne
    volumes:
      - rabbitmq-data:/var/lib/rabbitmq
    healthcheck:
      test: ["CMD", "rabbitmq-diagnostics", "-q", "ping"]

  redis:
    image: redis:7-alpine
    container_name: olivesmart-redis
    <<: *app
    command: ["redis-server", "--appendonly", "yes"]
    volumes:
      - redis-data:/data
    healthcheck:
      test: ["CMD", "redis-cli", "ping"]

  api-gateway:
    <<: *app
    build:
      context: ../..
      dockerfile: infrastructure/docker/Dockerfile
      args:
        MODULE: infrastructure/api-gateway
    environment:
      SERVER_PORT: 8080
      OLIVESMART_GATEWAY_JWKS_URI: http://auth-service:8082/api/v1/auth/.well-known/jwks.json
      AUTH_SERVICE_URL: http://auth-service:8082
      FARM_SERVICE_URL: http://farm-service:8083
      IRRIGATION_SERVICE_URL: http://irrigation-service:8089
    ports:
      - "8080:8080"
    depends_on:
      redis:
        condition: service_healthy

  web:
    build:
      context: ../../web
      dockerfile: Dockerfile
    ports:
      - "3000:80"
```

### `infrastructure/docker/Dockerfile`

Un seul Dockerfile paramétré par `MODULE` construit les quatre applications Java et la passerelle.

```dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml .
COPY common/common-domain/pom.xml common/common-domain/pom.xml
COPY common/common-web/pom.xml common/common-web/pom.xml
COPY infrastructure/api-gateway/pom.xml infrastructure/api-gateway/pom.xml
COPY services/auth-service/pom.xml services/auth-service/pom.xml
COPY services/farm-service/pom.xml services/farm-service/pom.xml
COPY services/irrigation-service/pom.xml services/irrigation-service/pom.xml

RUN mvn -B -q -T1C dependency:go-offline -DskipTests || true

COPY common common
COPY infrastructure infrastructure
COPY services services

ARG MODULE
RUN mvn -B -T1C -pl ${MODULE} -am -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache curl && addgroup -S olive && adduser -S olive -G olive
USER olive

ARG MODULE
COPY --from=build /workspace/${MODULE}/target/*.jar /app/app.jar

ENV SPRING_PROFILES_ACTIVE=docker \
    SPRING_CONFIG_ADDITIONAL_LOCATION=optional:file:/config/ \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC"

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=6 \
    CMD curl -fsS http://localhost:${SERVER_PORT:-8080}/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
```

### Ce qui est automatisé

- **Bases et rôles** — `infrastructure/docker/init/core/01-databases.sql` crée `authdb`, `farmdb`,
  `irrigdb` et leurs rôles (`auth_svc`, `farm_svc`, `irrig_svc`) au premier démarrage du volume.
- **Datasources** — injectées par service via `SPRING_DATASOURCE_URL` dans le compose.
- **Schémas** — Flyway migre chaque base au démarrage du service.
- **Santé** — healthchecks sur `postgres`, `rabbitmq` et sur chaque application ; la passerelle et
  `irrigation-service` attendent que leurs dépendances soient saines.
- **Ordre** — postgres + rabbitmq → services → passerelle → nginx.

### Exposition réseau

| Adresse | Contenu |
|---|---|
| <http://localhost:3000> | PWA OliveSmart (nginx, qui relaie `/api` vers la passerelle) |
| <http://localhost:8080> | API Gateway (accès direct, utile pour `curl`) |
| <http://localhost:8080/actuator/health> | Santé de la passerelle |
| <http://localhost:15672> | Console RabbitMQ (`olive` / `olive_dev_pwd`) |

`ml-inference-service` (8097), `postgres` (5432) et le port AMQP de `rabbitmq` (5672) ne publient
**aucun port** sur l'hôte : ils ne sont joignables que depuis le réseau Compose.

---

## Démarrage

### Prérequis

- **Docker** avec Compose v2, et ~4 Go de RAM libre
- **Git** pour récupérer le code
- Un navigateur

JDK, Maven, Node.js et les bibliothèques Python sont installés **dans les images Docker** : rien
d'autre n'est nécessaire pour lancer la plateforme.

### Installation

1. **Cloner le dépôt**

   ```bash
   git clone https://github.com/aithalibi/OliveSmart.git
   cd OliveSmart
   ```

2. **Construire et démarrer**

   ```bash
   sh start.sh
   ```

Le script génère un `.env` avec des secrets aléatoires, régénère `models/bundle.pkl` s'il est
absent, construit les images, attend la santé des neuf conteneurs, puis vérifie que la passerelle
répond. Le premier lancement télécharge les dépendances Maven et peut prendre plusieurs minutes.

> **Windows.** `start.sh` s'exécute sous Git Bash ou WSL. Sinon, utiliser la séquence Docker
> manuelle ci-dessous.

```bash
cd OliveSmart/infrastructure/docker
docker compose up -d --build
```

Si le port 3000 est déjà pris : `PORT_APP=8090 sh start.sh`. Pour arrêter en conservant les
données : `sh start.sh --down`.

### Usage

1. **Ouvrir l'application**

   - PWA : <http://localhost:3000>
   - API Gateway : <http://localhost:8080>
   - Console RabbitMQ : <http://localhost:15672> (`olive` / `olive_dev_pwd`)

2. **État des conteneurs**

   ```bash
   cd infrastructure/docker
   docker compose ps
   ```

3. **Journaux d'un service**

   ```bash
   docker compose logs -f --tail 100 irrigation-service
   ```

4. **Reconstruire un seul service après une modification**

   ```bash
   docker compose up -d --build irrigation-service
   ```

5. **Vérifier la chaîne de bout en bout**

   ```bash
   powershell -ExecutionPolicy Bypass -File ./scripts/demo-seed.ps1
   ```

6. **Arrêter**

   ```bash
   docker compose down            # les volumes sont conservés
   docker compose down -v         # repartir de bases vides
   ```

### Comptes de démonstration

`scripts/demo-seed.ps1` crée un compte multi-rôles et un scénario complet. Les comptes suivants
sont disponibles après exécution du script et/ou du bootstrap :

| Rôle | Adresse e-mail | Mot de passe |
|---|---|---|
| Administrateur (tous les espaces) | `admin@olivesmart.ma` | valeur générée dans `.env` |
| Exploitant | `exploitant@olivesmart.ma` | `Exploitant2026!` |
| Agronome | `agronome@olivesmart.ma` | `Agronome2026!` |
| Démonstration (multi-rôles) | `demo.prof@olivesmart.ma` | `DemoOLIVE2026!` |

Les rôles `PLANIFICATEUR` et `ML_ENGINEER` s'obtiennent en attribuant le rôle depuis l'espace
Administration, ou directement avec `POST /api/v1/auth/users/{id}/roles`.

> **Attention** — l'écran « Rôles du compte » de l'espace Administration modifie le compte
> **connecté**. Retirer `ADMIN` à ce compte vous ferme l'accès à l'administration.

> **Pourquoi l'administrateur porte aussi `EXPLOITANT` ?** `BootstrapAdmin` attribue le couple
> `{ADMIN, EXPLOITANT}` : l'administration est ainsi utilisable dès le premier démarrage, même sur
> une base vide, sans devoir s'auto-inscrire d'abord. `ADMIN` figure déjà dans les rôles autorisés
> de chacun des cinq espaces, donc ce second rôle n'ajoute aucun droit : il sert uniquement de
> repli. L'interface affiche pour cette raison « Administrateur (tous les espaces) » au lieu de la
> liste brute des rôles.

> **Le `.env` est à la racine du dépôt, pas dans `infrastructure/docker`.** Compose ne lit par
> défaut que le `.env` placé à côté du fichier compose : en lançant `docker compose` à la main
> depuis `infrastructure/docker`, il faut ajouter `--env-file ../../.env`, sinon
> `BOOTSTRAP_ADMIN_PASSWORD` arrive vide et aucun administrateur n'est créé. `start.sh` s'en
> charge déjà.

> **Un administrateur existant n'est jamais remplacé.** Si un `ADMIN` est déjà en base avec un
> autre mot de passe, `BootstrapAdmin` ne fait rien et `start.sh` affiche « mot de passe :
> inconnu ». Pour repartir d'un compte neuf : `sh start.sh --down`, puis
> `docker compose --env-file .env -f infrastructure/docker/docker-compose.yml down -v`, puis
> `sh start.sh`.

### Construction Java seule

Pour compiler et tester hors Docker :

```bash
mvn clean install -DskipTests
```

Produit six modules : `common-domain`, `common-web`, `common-messaging`, `api-gateway`,
`auth-service`, `farm-service`, `irrigation-service`.

### Lancement local (hors conteneurs)

Il n'y a ni Eureka ni bus obligatoire : l'ordre de démarrage n'importe pas. Démarrer PostgreSQL
(`docker compose up -d postgres`), puis dans quatre terminaux :

```bash
java -jar infrastructure/api-gateway/target/api-gateway-1.0.0.jar          # 8080
java -jar services/auth-service/target/auth-service-1.0.0.jar              # 8082
java -jar services/farm-service/target/farm-service-1.0.0.jar              # 8083
java -jar services/irrigation-service/target/irrigation-service-1.0.0.jar  # 8089
```

> **Port PostgreSQL.** Le service `postgres` du Compose ne publie aucun port sur l'hôte : ses
> valeurs par défaut (`localhost:5432`) ne sont donc joignables qu'après avoir exposé le port
> vous-même, par exemple en ajoutant `ports: ["5432:5432"]` au service `postgres` (ou un fichier
> d'override local). Sur un poste où PostgreSQL tourne déjà, surchargez plutôt chaque datasource —
> `AUTH_DB_URL`, `FARM_DB_URL`, `IRRIG_DB_URL` — vers l'hôte et le port réels.

Puis le front :

```bash
cd web && npm install && npm run dev    # http://localhost:5173
```

Le worker ML se lance séparément (voir [docs/ML_INFERENCE.md](docs/ML_INFERENCE.md)) ; sans lui,
`irrigation-service` fonctionne en repli FAO-56.

### Compte administrateur initial

`BootstrapAdmin` crée un compte `ADMIN` au démarrage de `auth-service`, **uniquement** si aucun
administrateur n'existe encore et si un mot de passe a été fourni. Aucune valeur par défaut n'est
livrée avec le code :

```bash
export BOOTSTRAP_ADMIN_EMAIL=admin@olivesmart.ma
export BOOTSTRAP_ADMIN_PASSWORD='<mot de passe de 10 caracteres minimum>'
```

Sans ces variables, le service démarre normalement mais ne crée aucun compte. `start.sh` les
renseigne automatiquement à partir du `.env` qu'il génère, puis vérifie la connexion et recrée
`auth-service` au besoin. Les inscriptions libres (`POST /api/v1/auth/register`) ne peuvent
porter que le rôle `EXPLOITANT` ; les autres rôles s'attribuent ensuite par un administrateur via
`POST /api/v1/auth/users/{id}/roles`.

> **Jetons après redémarrage.** Faute de `olivesmart.auth.private-key-path`, `auth-service`
> génère une paire RSA éphémère à chaque démarrage : les jetons déjà émis deviennent invalides et
> `api-gateway` doit être redémarré aussi pour recharger le JWKS.

### Modèle ML

`services/ml-inference-service/models/bundle.pkl` (36 Mo) est **exclu de git** par `.gitignore`.
Sur un clone neuf, le régénérer avant le premier `docker compose up --build` :

```bash
cd services/ml-inference-service
python build_models.py
```

### Arrêt

```bash
docker compose down            # les volumes sont conservés
docker compose down -v         # repartir de bases vides
```

---

## API

Toutes les requêtes passent par la passerelle sur **`http://localhost:8080`**.

### Authentification

```bash
# Inscription : le rôle est toujours EXPLOITANT, toute valeur envoyée est ignorée
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"exploitant@olivesmart.ma","password":"Secret123!","fullName":"Yassine B."}'

# Connexion → { "accessToken": "...", "refreshToken": "..." }
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"exploitant@olivesmart.ma","password":"Secret123!"}'
```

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
  "doseMm": 4.2,
  "doseM3Ha": 42.0,
  "intervalLowMm": 3.2,
  "intervalHighMm": 5.3,
  "horizonDays": 7,
  "status": "EN_ATTENTE_VALIDATION",
  "modelCode": "olv3-hybride-fao56",
  "modelVersion": "olv3-1.0-seed42",
  "predictionSource": "ML",
  "fallbackReason": null,
  "inputMeasuredAt": "2026-07-15T05:00:00Z",
  "issuedAt": "2026-07-15T06:00:00Z"
}
```

`predictionSource` vaut `ML` quand le worker a répondu, `FAO_FALLBACK` sinon — `fallbackReason`
précise alors la cause (worker injoignable, timeout, feature manquante…).

### Déclaration d'irrigation

```bash
curl -X POST http://localhost:8080/api/v1/irrigation/applications \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"parcelId":"<uuid>","recommendationId":"<uuid>",
       "durationMin":180,"flowM3h":3.0,
       "appliedAt":"2026-07-16T05:00:00Z","note":""}'
```

Le service calcule `volumeM3` et `mmEquivalent`. La recommandation référencée doit être au statut
`VALIDEE`, sinon l'API renvoie `422 RECOMMANDATION_STATUT_INVALIDE`.

### Provenance et santé du modèle

```bash
curl http://localhost:8080/api/v1/irrigation/model-status -H "Authorization: Bearer $TOKEN"
# { "workerReachable": true, "modelVersion": "olv3-1.0-seed42",
#   "featureCount": 32, "activeSource": "ML", "detail": "…" }
```

### Autres points d'entrée

| Méthode | Chemin | Service |
|---|---|---|
| `GET` / `POST` | `/api/v1/auth/register`, `/api/v1/auth/login` | auth |
| `GET` | `/api/v1/auth/users/{id}` | auth |
| `POST` | `/api/v1/auth/users/{id}/roles` | auth (ADMIN) |
| `GET` | `/api/v1/auth/.well-known/jwks.json` | auth |
| `GET` / `POST` | `/api/v1/farms`, `/api/v1/parcels` | farm |
| `GET` / `POST` | `/api/v1/parcels/{id}/context` | farm |
| `POST` / `GET` | `/api/v1/sensors`, `/api/v1/sensors/parcels/{id}` | farm |
| `GET` | `/api/v1/sensors/parcels/{id}/freshness` | farm |
| `POST` / `GET` | `/api/v1/readings` | farm |
| `PUT` / `GET` | `/api/v1/weather/parcels/{id}/observations` | farm |
| `GET` | `/api/v1/forecasts/parcels/{id}` | farm |
| `GET` | `/api/v1/forecasts/parcels/{id}/rain-sum` | farm |
| `GET` / `POST` | `/api/v1/irrigation/recommendations` | irrigation |
| `POST` | `/api/v1/irrigation/recommendations/{id}/decision` | irrigation (AGRONOME/ADMIN) |
| `POST` | `/api/v1/irrigation/applications` | irrigation |
| `GET` | `/api/v1/irrigation/water-balance/**` | irrigation |
| `GET` | `/api/v1/irrigation/model-status` | irrigation |

Les erreurs suivent **RFC 7807** (`application/problem+json`) avec un `code` métier stable.

---

## Parcours de démonstration

Pour recréer des comptes dotés de tous les rôles ainsi qu'un scénario complet (exploitation,
parcelle, sonde, mesures, recommandation) :

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\demo-seed.ps1
```

Identifiants produits : `demo.prof@olivesmart.ma` / `DemoOLIVE2026!`.

Boucle complète, vérifiée de bout en bout :

| Étape | Acteur | Appel |
|---|---|---|
| 1 | Exploitant | `POST /api/v1/farms` puis `POST /api/v1/parcels` |
| 2 | Exploitant | `PUT /api/v1/weather/parcels/{id}/observations` — relevé météo du jour |
| 3 | Exploitant | `POST /api/v1/sensors` puis `POST /api/v1/sensors/{sensorId}/readings` |
| 4 | Exploitant | `POST /api/v1/irrigation/recommendations` → statut `EN_ATTENTE_VALIDATION` |
| 5 | Agronome | `POST /api/v1/irrigation/recommendations/{id}/decision` → `VALIDEE` |
| 6 | Exploitant | `POST /api/v1/irrigation/applications` → volume et lame d'eau calculés |
| 7 | Tous | `GET /api/v1/irrigation/recommendations/parcels/{id}` — historique et provenance |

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

> Le proxy de développement est implémenté dans `web/vite-api-proxy.ts` (plugin `node:http` sur
> mesure) plutôt que par `server.proxy` : il neutralise les en-têtes `host`, `connection` et
> `expect`, qui désynchronisent le flux côté Spring Cloud Gateway.

Espaces disponibles, filtrés selon le rôle porté par le jeton :

| Espace | Rôle | Fonctions |
|---|---|---|
| Exploitant | `EXPLOITANT` | Créer son exploitation et ses parcelles, saisir les mesures, demander une recommandation, déclarer l'irrigation |
| Agronome | `AGRONOME` | File de validation, décision `VALIDEE` / `REJETEE`, traçabilité |
| Planificateur | `PLANIFICATEUR` | Bilan hydrique par parcelle, volumes de campagne |
| Moteur ML | `ML_ENGINEER` | État du worker, version du modèle, variables utilisées, source active |
| Administration | `ADMIN` | Exploitations de la plateforme, attribution des rôles |

---

## Tests

```bash
mvn test                                        # tout
mvn -pl services/irrigation-service test        # un module
```

Couverture actuelle des tests unitaires (**82 tests**, tous verts) :

| Module | Tests |
|---|---|
| `common-domain` | 34 |
| `common-web` | 1 |
| `common-messaging` | 5 |
| `auth-service` | 4 |
| `farm-service` | 10 |
| `irrigation-service` | 28 |

Le front se vérifie avec `cd web; npm run build` (`tsc -b` sous `noUnusedLocals` + `vite build`).

---

## Documents

| Document | Contenu | Emplacement |
|---|---|---|
| Rapport de recherche | *Water-Balance, Machine-Learning and Hybrid Models for Short-Term Olive Irrigation Dose Recommendation: A Simulator-Based Comparison* | à déposer dans `docs/rapport/` |
| Notebook d'entraînement | Features, réglage des hyperparamètres, métriques par horizon, quantiles conformes | `services/ml-inference-service/` |
| Contrat du worker ML | Entrées, sorties, règles métier, procédure de réentraînement | [docs/ML_INFERENCE.md](docs/ML_INFERENCE.md) |
| Plan de réalisation | Découpage en phases, critères d'acceptation, tests de non-régression | [docs/PLAN.md](docs/PLAN.md) |
| Diagramme d'architecture | Applications clientes, API Gateway, cinq services métier, Event Bus, bases PostgreSQL | [docs/architecture-olivesmart.png](docs/architecture-olivesmart.png) |
| Captures d'écran | Les cinq espaces de la PWA | [docs/captures/](docs/captures/) |

---

## Contribution

1. Créer une branche depuis `main` : `git checkout -b feat/ma-fonctionnalite`.
2. Respecter la découpe en couches de chaque service et la sémantique des rôles.
3. Ajouter un test qui échoue sans le changement, puis le faire passer.
4. Vérifier `mvn test` (ou le module touché) et `cd web; npm run build`.
5. Ouvrir une pull request en décrivant le comportement attendu.

---

## Contact

**Dépôt** — <https://github.com/aithalibi/OliveSmart>
**Suivi** — ouvrir une *issue* sur le dépôt pour tout bug ou demande.

**Équipe**

- Yasmine Ait Halibi ([@aithalibi](https://github.com/aithalibi))
- Chaima Qchiine
- Zakaria Ait Elhaj

**Encadrement :** EMSI Marrakech — filière SAI-7.

---

## Licence

Projet académique — usage de recherche.

---

**OliveSmart** — Transformer des signaux de terrain incomplets en une dose d'irrigation journalière
explicable

