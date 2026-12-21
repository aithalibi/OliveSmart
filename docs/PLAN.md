# OliveSmart Maroc — Plan d'implémentation des 9 microservices

> ⚠️ **Document de planification historique.** Les noms de services, ports et bases ont évolué
> pendant l'implémentation. **La référence à jour est [README.md](../README.md)** et
> [infrastructure/docker/docker-compose.yml](../infrastructure/docker/docker-compose.yml).
>
> Écarts principaux à connaître en lisant ce qui suit :
>
> | Dans ce document | Réalité livrée |
> |---|---|
> | `parcel-service` | `farm-service` (port 8083, base `farmdb`) |
> | `recommendation-service` | `irrigation-service` (port 8089, base `irrigdb`) |
> | — | `prediction-service` (8094), `analytics-service` (8095), `notification-service` (8096) |
> | `parceldb`, `recodb` | `farmdb`, `irrigdb` |
> | `DOSE_MAX = 25 mm` | dose plafonnée à `9 mm/j`, soit `[0 ; 9·H] mm` pour un horizon `H` |
>
> La règle d'or n°1 reste valable : chaque service possède sa base et n'accède aux données
> des autres que par appel HTTP.

> **Objectif** : coder la plateforme décrite dans `Reponses_Taches_Sprints_1_et_2.pdf`,
> dont le moteur scientifique est `OLV3_NOTEBOOK_UNIQUE_v2_remarques_corrige.ipynb`.
>
> **Moteur d'inférence retenu (ta décision)** : 100 % JVM.
> LSTM et TCN exportés en **ONNX** et exécutés par **ONNX Runtime Java** ; les arbres
> (Random Forest, XGBoost, CatBoost, hybride) chargés via **XGBoost4j / PMML**.
> Aucun service Python en production. Le notebook reste l'outil de recherche.

---

## 0. Règles d'or (à relire avant chaque phase)

1. **Une base par service.** Jamais deux services sur le même schéma. `recommendation-service`
   n'accède jamais à `parceldb` : il appelle Feign.
2. **Le graphe synchrone est acyclique** dans cet ordre : `auth, parcel, weather, sensor, monitoring`
   (niveau 0) → `forecast, report` (niveau 1) → `recommendation` (niveau 2) → `alert` (niveau 3).
   **On code dans cet ordre**, sinon on développe contre des mocks qui n'existent pas encore.
3. **Le domaine est du Java pur.** Aucune annotation Spring dans `domain/`. Vérifié par ArchUnit.
4. **Chaque endpoint a son test de contrat** (`@WebMvcTest` + `MockMvc`).
5. **Les seuils agronomiques sont des invariants du domaine, pas des constantes éparpillées** :
   `TAW ∈ [65,110]`, `RAW = 0.5 × TAW`, dose plafonnée à `9 mm/j`, sonde périmée > 3 j.

---

## Phase 0 — Geler le moteur scientifique (2 jours)

Cette phase conditionne tout. Sans artefacts figés, `recommendation-service` ne peut pas être testé.

### Étape 0.1 — Produire le run de référence

Dans le notebook : `Kernel → Restart Kernel and Run All`.

À la fin, récupère le dossier `outputs/run_<timestamp>/`. Il doit contenir :

| Fichier | Rôle pour la plateforme |
|---|---|
| `models/olv3_models.joblib` | `rf`, `hybrid`, `boosting`, `clim`, `feature_list`, `ml_features`, `q_lo`, `q_hi`, `q_safe`, `version` |
| `config.json` | `feature_list`, `ml_features`, `version`, `weather_source`, versions des libs |
| `results.json` | scores de référence → **base des tests de non-régression** |
| `comparaison_complete_5graines_3horizons.csv` | **table de décision horizon → modèle** |

**Comment vérifier** : le notebook exporte déjà ce dict à la cellule 93
(`joblib.dump(dict(rf=..., hybrid=..., feature_list=W0["HYB"], ml_features=W0["ML"], q_lo=..., q_hi=..., q_safe=..., version=...))`).
Ouvre-le une fois en Python et affiche les clés — tu dois retrouver exactement ces 10 clés.

### Étape 0.2 — Extraire la table de décision

Depuis `comparaison_complete_5graines_3horizons.csv`, calcule pour chaque horizon (3, 7, 14)
le modèle de RMSE saisonnier minimal, avec la graine médiane.

Livrable : un petit CSV `model_routing.csv` à 3 lignes.

```
horizon_days,model_code,rmse_season
3,lstm,<valeur du run>
7,lstm,<valeur du run>
14,tcn,<valeur du run>
```

> C'est ce fichier qui alimentera le catalogue `GET /api/v1/models` et le routage du service.
> Vérifie-le contre `results.json` : les valeurs doivent être identiques.

### Étape 0.3 — Convertir les modèles en artefacts JVM

C'est **l'étape la plus risquée du projet**. Fais-la maintenant, pas à la phase 3.

```powershell
# dans un venv dédié (hors production, juste pour la conversion)
py -3.12 -m venv .venv-export
.\.venv-export\Scripts\Activate.ps1
pip install onnx onnxruntime skl2onnx torch joblib xgboost numpy
```

Puis un script `export/export_onnx.py` qui :

1. recharge `models/olv3_models.joblib` ;
2. réexporte le **LSTM** et le **TCN** en ONNX (`torch.onnx.export`, `opset_version=17`,
   entrée `[batch, window, n_features]`) ;
3. convertit le **Random Forest** (`skl2onnx.convert_sklearn`) ;
4. exporte **XGBoost** en `.ubj` natif (natif, pas ONNX : plus rapide et plus fidèle).

Livrable : `models/olv3/lstm.onnx`, `tcn.onnx`, `rf.onnx`, `xgb.ubj`, `hybrid.ubj`.

**Test de fidélité obligatoire** : sur 200 lignes du jeu de test, compare
`onnxruntime.InferenceSession(...).run(...)` à `model.predict(...)` du notebook.
Écart maximum accepté : `< 1e-4`. **Si l'écart dépasse, ne continue pas** — cherche `opset_version` ou change de stratégie d'export.

### Étape 0.4 — Geler les métriques de référence

Crée `models/olv3/baseline_metrics.json` :

```json
{
  "horizon": 7,
  "rmse_season": 0.0,
  "mae_season": 0.0,
  "coverage_90": 0.0,
  "feature_list_version": "olv3-<version du run>"
}
```

Ces valeurs deviendront des **tests JUnit de non-régression** en phase 6. Sans elles, tu ne
sauras jamais si ton portage Java est fidèle.

---

## Phase 1 — Socle technique (3 jours)

### Étape 1.1 — Arborescence Maven multi-modules

```
olivesmart/
├── pom.xml                       <-- parent, packaging pom
├── docker-compose.yml
├── common/
│   ├── common-domain/            <-- value objects partagés
│   └── common-test/              <-- Testcontainers, fixtures
├── infrastructure/
│   ├── config-server/
│   ├── discovery-server/
│   └── api-gateway/
├── services/
│   ├── auth-service/
│   ├── parcel-service/
│   ├── weather-service/
│   ├── forecast-service/
│   ├── sensor-service/
│   ├── recommendation-service/
│   ├── alert-service/
│   ├── monitoring-service/
│   └── report-service/
└── frontend/
```

**Comment coder** : `File → New Project → Maven` avec `spring-boot-starter-parent:3.3.x`,
`java.version: 21`. Modifie le `pom.xml` parent pour déclarer les 9 modules dans `<modules>`
et toutes les dépendances communes dans `<dependencyManagement>` (versions uniques, jamais
de version dans les `pom.xml` enfants).

> **Piège** : ne mets **pas** `spring-boot-maven-plugin` dans le parent. Mets-le uniquement
> dans chaque service, sinon les modules `common` seront empaquetés en fat-jar et
> l'inclusion échouera.

### Étape 1.2 — `docker-compose.yml`

Services à déclarer :

| Conteneur | Image | Port | Usage |
|---|---|---|---|
| `postgres` | `postgres:16` | 5432 | authdb, parceldb, recodb, alertdb, reportdb |
| `postgis` | `postgis/postgis:16-3.4` | 5433 | parceldb (géométrie) |
| `timescaledb` | `timescale/timescaledb:latest-pg16` | 5434 | weatherdb, forecastdb, sensordb, monitoringdb |
| `rabbitmq` | `rabbitmq:3.13-management` | 5672 / 15672 | événements métier |
| `kafka` | `confluentinc/cp-kafka:7.6` | 9092 | flux haute fréquence |
| `redis` | `redis:7` | 6379 | compteurs de l'API Gateway |
| `keycloak` | `quay.io/keycloak/keycloak:25` | 8080 | (optionnel, cf. 1.4) |

**Comment coder** : un seul conteneur Postgres peut héberger plusieurs bases — crée-les au
démarrage avec `docker-entrypoint-initdb.d/01-databases.sql` :

```sql
CREATE DATABASE authdb;
CREATE DATABASE parceldb;
CREATE DATABASE recodb;
CREATE DATABASE alertdb;
CREATE DATABASE reportdb;
```

**Vérification** : `docker compose up -d`, puis `docker compose ps` → tout `healthy`.
Connecte-toi à chaque base avec DBeaver pour confirmer.

### Étape 1.3 — `discovery-server` (Eureka)

**Comment coder** : projet Spring Initializr, dépendance `Eureka Server`, une ligne dans le
main (`@EnableEurekaServer`), et dans `application.yml` :

```yaml
server.port: 8761
eureka.client.register-with-eureka: false
eureka.client.fetch-registry: false
```

**Vérification** : `http://localhost:8761` s'ouvre. Aucune instance listée pour l'instant.

### Étape 1.4 — `auth-service` en premier (il est au niveau 0)

Ordre des fichiers à écrire :

1. `domain/model/User.java` — agrégat, `email`, `passwordHash`, `Role` (enum `FARMER`,
   `AGRONOMIST`, `ADMIN`, `RESEARCHER`, `SERVICE`), méthode `changeRole()` qui lève
   `DomainException` si on retire le dernier `ADMIN`.
2. `domain/repository/UserRepository.java` — **interface**, pas d'annotation.
3. `infrastructure/persistence/JpaUserRepository.java` — implémente l'interface.
4. `application/RegisterUserService.java`, `LoginService.java`, `RefreshTokenService.java`.
5. `api/AuthController.java` — 7 endpoints du PDF (`/register`, `/login`, `/refresh`,
   `/logout`, `/me`, `/admin/users`, `/admin/users/{id}/roles`).
6. `api/error/GlobalExceptionHandler.java` — traduit toute exception en **RFC 7807** :

```java
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(DomainException.class)
    ProblemDetail handleDomain(DomainException ex) {
        var pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        pd.setType(URI.create("https://olivesmart.ma/errors/" + ex.code()));
        pd.setTitle(ex.code());
        return pd;
    }
}
```

7. `config/SecurityConfig.java` — JWT **RS256**, `.well-known/jwks.json`, filtre de validation.
8. `config/ObservabilityConfig.java` — Micrometer + Actuator `/health`, `/prometheus`.

**Vérification** : `POST /api/v1/auth/login` renvoie un JWT ; `GET /.well-known/jwks.json`
expose la clé publique ; un appel sans jeton renvoie **401** au format problem+json.

> Fais ce service **avant** les autres : tous les autres valident le même jeton et ont besoin
> de la clé publique. Gagne du temps en générant la paire RSA une seule fois dans
> `config-server` et en la partageant.

### Étape 1.5 — `config-server` et `api-gateway`

`config-server` : backend Git (un dépôt `olivesmart-config`), sert `application.yml` commun
(logs, Micrometer, RabbitMQ) et un fichier par service.

`api-gateway` : routes `/api/v1/auth/**`, `/api/v1/parcels/**`, … avec `StripPrefix`, plus :

```yaml
spring.cloud.gateway.routes:
  - id: parcel-service
    uri: lb://parcel-service
    predicates: [ Path=/api/v1/parcels/** ]
    filters:
      - name: CircuitBreaker
        args: { name: parcelCircuit, fallbackUri: forward:/fallback/parcel }
```

**Vérification** : `curl http://localhost:8080/api/v1/parcels -H "Authorization: Bearer <jwt>"`
est routé vers le service et renvoie 200 (ou 404 si la parcelle n'existe pas).

---

## Phase 2 — Services de données (6 jours)

Ordre : `parcel` → `weather` → `forecast` → `sensor`. Respecte-le : `forecast` appelle
`parcel` et `weather` ; `sensor` publie l'événement que `recommendation` consomme.

### Étape 2.1 — `parcel-service`

**Entités** (schéma `parceldb`, PostGIS) :

| Entité | Attributs | Invariants |
|---|---|---|
| `Parcel` | `id` UUID, `ownerId`, `name`, `geometry Polygon`, `areaHa`, `variety`, `status` | `areaHa > 0`, géométrie valide (`ST_IsValid`) |
| `SoilProfile` | `tawMm` 65–110, `rawMm` = 0.5×TAW, `rootDepthMm`, `texture` | **`tawMm ∈ [65,110]`**, `rawMm` **calculé**, jamais saisi |
| `PhenologyStage` | `stage`, `kc`, `startDate`, `endDate` | recouvrement interdit |

**Le point clé** : la règle `RAW = 0.5 × TAW` doit vivre dans l'entité, pas dans le service :

```java
public record SoilProfile(double tawMm, double rootDepthMm, SoilTexture texture) {
    public SoilProfile {
        if (tawMm < 65 || tawMm > 110)
            throw new DomainException("SOIL_TAW_OUT_OF_RANGE", "TAW doit être dans [65,110] mm");
    }
    public double rawMm() { return 0.5 * tawMm; }   // jamais stocké, jamais saisi
}
```

**Endpoints** : `POST/GET/PUT/DELETE /api/v1/parcels`, `GET /api/v1/parcels/{id}/soil`,
`PUT /api/v1/parcels/{id}/phenology`, et l'endpoint **interne** `GET /internal/v1/parcels/{id}/config`.

**Événements** : publie `ParcelCreated`, `ParcelUpdated`, `ParcelArchived` sur `parcel.events`.

**Vérification** : un `POST` avec `tawMm=200` renvoie **400** problem+json avec le code
`SOIL_TAW_OUT_OF_RANGE`. Un `GET /internal/.../config` sans mTLS renvoie **403**.

### Étape 2.2 — `weather-service`

C'est ici que tu **portes le notebook en Java**. La cellule 7 du notebook est ta spécification :

```java
// domain/service/PenmanMonteith.java
public double et0(double tmean, double tmax, double tmin, double rh,
                  double u2, double rs, int doy, double lat, double elev) {
    double p = 101.3 * Math.pow((293 - 0.0065 * elev) / 293, 5.26);
    double gamma = 0.000665 * p;
    double es = (esKpa(tmax) + esKpa(tmin)) / 2;
    double ea = esKpa(tmean) * rh / 100;
    double delta = 4098 * esKpa(tmean) / Math.pow(tmean + 237.3, 2);
    double ra = raMj(doy, lat);
    double rso = (0.75 + 2e-5 * elev) * ra;
    double rn = 0.77 * rs
        - 4.903e-9 * ((Math.pow(tmax + 273.16, 4) + Math.pow(tmin + 273.16, 4)) / 2)
          * (0.34 - 0.14 * Math.sqrt(ea))
          * (1.35 * Math.min(Math.max(rs / rso, 0.3), 1.0) - 0.35);
    double num = 0.408 * delta * rn + gamma * 900 / (tmean + 273) * u2 * (es - ea);
    return Math.max(num / (delta + gamma * (1 + 0.34 * u2)), 0);
}
```

**Test JUnit obligatoire** : reprends 10 lignes du DataFrame du notebook (les valeurs `et0`
calculées), mets-les en dur dans un test paramétré, et exige l'égalité à `1e-6`. C'est ton
garde-fou contre une faute de portage.

**Clients externes** : `NasaPowerClient` et `OpenMeteoClient` avec `WebClient` + Resilience4j
(retry 4 tentatives, backoff 2/5/8 s comme la cellule 11 du notebook), `@Cacheable` 6 h.

**Stockage** : hypertable TimescaleDB `weather_daily(time, lat, lon, tmean, et0, p, ...)`,
chunk mensuel, rétention 5 ans.

**Événement** : publie `Et0Computed` sur `weather.et0` (Kafka), clé = `gridCell`.

### Étape 2.3 — `forecast-service`

- Consomme `Et0Computed` + `ParcelUpdated` (invalidation de cache).
- Expose `GET /api/v1/forecasts?parcelId=&horizon=3|7|14`.
- Renvoie `forecastSkill` (facteur 0,75–1,25) et le détail J+1…J+14.
- Stocke dans `forecastdb`, **rétention 90 jours** (les prévisions sont volatiles).
- Endpoint interne `GET /internal/v1/parcels/{id}/phenology-current` consommé par le calcul du Kc.

### Étape 2.4 — `sensor-service`

- Hypertable `sensor_reading(sensor_id, parcel_id, measured_at, depth_mm, humidity_pct)`,
  chunk journalier.
- **Déduplication** sur la contrainte unique `(sensor_id, measured_at)` + `ON CONFLICT DO NOTHING`.
- Endpoint `POST /api/v1/sensors/readings` + réception **MQTT** en parallèle.
- Détection de péremption : job `@Scheduled(cron = "0 0 * * * *")` qui publie `SensorStale`
  si `now() - last_reading > 72 h`.
- Endpoints internes `I4` (`/by-parcel/{id}/latest`) et `I5` (`/{id}/staleness`).

**Vérification** : envoyer deux fois le même relevé → une seule ligne en base, et l'API
renvoie 200 deux fois (idempotent, sans doublon).

---

## Phase 3 — `recommendation-service` : le cœur (10 jours)

C'est **le** service du projet. Il porte la valeur scientifique. Prends ton temps ici.

### Étape 3.1 — Le catalogue des 9 méthodes

Table `model_catalog` dans `recodb` :

| `code` | Nom | Type d'artefact | Horizon conseillé |
|---|---|---|---|
| `fao56` | FAO-56 sans sonde | Java pur | tous |
| `fao56_probe` | FAO-56 avec sonde | Java pur | tous |
| `climatology` | Climatologie naïve | Java pur | tous |
| `random_forest` | Random Forest | ONNX | 7 |
| `xgboost` | XGBoost | `.ubj` | 7 |
| `catboost` | CatBoost | ONNX | 7 |
| `lstm` | LSTM | ONNX | 3, 7 |
| `tcn` | TCN | ONNX | 14 |
| `hybrid_fao_xgb` | Hybride FAO-56 + XGBoost résiduel | `.ubj` + Java | tous (latence) |

**Comment coder** : une interface commune, une implémentation par famille.

```java
public interface DosePredictor {
    String code();
    Prediction predict(FeatureVector features);   // Prediction = doseMm + q90
}
```

- `Fao56Predictor` : pur Java, réutilise `PenmanMonteith` de `weather-service` (déplace-la
  dans `common-domain` pour éviter la duplication).
- `OnnxPredictor` : une `InferenceSession` par modèle, chargée au démarrage, `float[]` en entrée.
- `XgbPredictor` : `Booster` de XGBoost4j.

> **Piège Java/ONNX** : la `feature_list` doit être **exactement** dans l'ordre du notebook.
> Persiste cet ordre dans `config.json` et construis le `float[]` par cet ordre, jamais par
> `map.values()`. Une inversion produit des prédictions silencieusement fausses.

### Étape 3.2 — Le feature builder (le plus délicat)

Porte `daily_features` et `build_dataset(H)` (cellules 17 et suivantes). Ce sont les features
qu'il faut absolument reproduire :

| Groupe | Colonnes |
|---|---|
| Calendrier | `doy_sin`, `doy_cos` |
| Météo brute | `tmean, tmax, tmin, rh, u2, rs, p, et0` |
| Fenêtres ET₀ | `et0_m3`, `et0_m7`, `et0_m14` |
| Fenêtres pluie | `p_s3`, `p_s7`, `p_s14`, `p_s30` |
| Sécheresse | `dry_days` (compteur de jours consécutifs sans pluie > 5 mm) |
| Sonde | `probe_dr`, `probe_age` |
| Baseline | `fao_H`, `fao_probe_H`, `fao_dr` |
| Prévisions | `fc_et0_sum`, `fc_p_sum`, `fc_et0_s3`, `fc_p_s3`, `fc_etc_std_sum` |
| ERA5-Land | `et0_om_lag5`, `sm07_lag5`, `sm728_lag5` |

**Méthode de travail** : écris `FeatureBuilderTest` **d'abord**, avec 50 lignes exportées du
notebook en CSV (`src/test/resources/features_golden.csv`). Le test compare les 30 features.
Tant qu'il est rouge, ne passe pas à la suite. C'est la seule façon fiable de valider un
portage de pipeline de features.

### Étape 3.3 — Les garde-fous (dans cet ordre exact)

C'est la cellule 86 du notebook. L'ordre compte :

```java
public record BusinessContext(double maxMmPerDay, double rainForecastMm,
                              double rainSkipMm, Double waterQuotaM3Ha,
                              double minDoseMm) {}

public DoseOutcome applyRules(double dose, int horizon, BusinessContext ctx) {
    double d = dose;
    List<String> flags = new ArrayList<>();

    double cap = ctx.maxMmPerDay() * horizon;                 // 1. plafond système 9 mm/j
    if (d > cap) { d = cap; flags.add("PLAFOND_DEBIT_SYSTEME"); }

    if (ctx.rainForecastMm() >= ctx.rainSkipMm()) {           // 2. pluie prévue >= 15 mm
        d *= 0.5; flags.add("PLUIE_PREVUE_DOSE_REDUITE");
    }

    if (ctx.waterQuotaM3Ha() != null && d * 10 > ctx.waterQuotaM3Ha()) {
        d = ctx.waterQuotaM3Ha() / 10;                        // 3. quota (1 mm = 10 m³/ha)
        flags.add("QUOTA_EAU_ATTEINT");
    }

    if (d < ctx.minDoseMm()) { d = 0; flags.add("DOSE_NEGLIGEABLE"); } // 4. dose < 2 mm

    return new DoseOutcome(d, flags);
}
```

**Tests** : les 4 cas du notebook (Nominal, Sonde périmée 5 j, Quota 150 m³/ha,
Débit 4 mm/j) deviennent 4 tests JUnit.

### Étape 3.4 — Le mode dégradé

```
sonde valide (age <= 3 j)  ->  fao_probe_H + hybrid.predict(HYB)          -> NOMINAL
sonde périmée / absente    ->  fao_H + hybrid_noprobe.predict() + q90    -> DEGRADED (SENSOR_STALE)
météo indisponible         ->  repli 503 -> le service appelle fao56     -> DEGRADED (WEATHER_STALE)
modèle dégradé             ->  CoverageDegraded reçu                    -> DEGRADED (MODEL_DEGRADED)
```

**Comment coder** : un `ReliabilityResolver` qui reçoit les drapeaux et renvoie
`(status, degraded, degradedReason)`. Ne mets **jamais** cette logique dans le contrôleur.

### Étape 3.5 — Intervalles conformes

Les quantiles `q_lo`, `q_hi`, `q_safe` sortent du `.joblib` (déjà exportés à la cellule 93).
Réutilise-les tels quels :

```
lowMm       = max(0, dose + q_lo)
highMm      = dose + q_hi
safetyDose  = dose + q_safe          (le q90 utilisé en mode dégradé)
```

### Étape 3.6 — L'API

7 endpoints du PDF. Le contrat principal, à respecter au caractère près :

```
POST /api/v1/recommendations
  { parcelId: UUID, horizonDays: 3|7|14, mode: PRECISION|LOW_LATENCY|EXPLAINABLE }

201 Created
  { id, parcelId, horizonDays, doseMm, doseM3Ha, intervalLowMm, intervalHighMm,
    modelCode, modelVersion, reliability: NOMINAL|DEGRADED, degraded: boolean,
    degradedReason: SENSOR_STALE|WEATHER_STALE|MODEL_DEGRADED|null,
    issuedAt: ISO-8601 }
```

Codes : **400** horizon invalide, **403** parcelle d'un autre utilisateur, **404** parcelle
inconnue, **409** recommandation identique déjà émise dans la fenêtre d'idempotence,
**503** météo indisponible (circuit ouvert).

**Idempotence** : clé = `hash(parcelId, horizonDays, issuedAt.date())`. Un second appel le
même jour renvoie **409** avec la recommandation existante dans le header `Location`.

**Orchestration** : `RecommendationOrchestrator` fait 4 appels Feign en **parallèle**
(`CompletableFuture.allOf`) vers `parcel`, `weather`, `forecast`, `sensor`. C'est ce qui
tient la latence cible.

**Vérification** : la latence hybride doit rester autour de **7,7 ms / 1 000 prédictions**
(mesure du notebook). Fais un test JMH ou un `@RepeatedTest`.

---

## Phase 4 — Intelligence & support (6 jours)

### Étape 4.1 — `alert-service`

- Consomme `RecommendationIssued`, `SensorStale`, `DoseCapped`, `CoverageDegraded`.
- Table `rules(code, condition, threshold, windowDays)` modifiable via l'API.
- Notifications **idempotentes** : contrainte unique `(alert_id, channel)` — un rejeu ne
  renvoie jamais deux SMS.
- Escalade : job qui, après 24 h sans acquittement, relance ou notifie l'agronome.
- 6 endpoints : lister, détail, `acknowledge`, lister/créer/modifier des règles.

### Étape 4.2 — `monitoring-service`

- Consomme `RecommendationIssued`, `RecommendationOverridden`, `Et0Computed`, `SensorReadingIngested`.
- Recalcule **bi-hebdomadairement** :
  - couverture des intervalles à 90 % → si `< 0.85`, publie `CoverageDegraded` ;
  - test **KS** sur les 7 variables suivies → si `p < 0.05` sur ≥ 4 variables, publie `ModelDriftDetected` ;
  - biais et MAE par horizon ; latence par modèle.
- `monitoringdb` en TimescaleDB, chunk hebdomadaire.
- 6 endpoints du PDF.

**Comment coder le KS** : Apache Commons Math `KolmogorovSmirnovTest`. Échantillon de
référence = distribution d'entraînement figée à la phase 0 (stocke moyenne/écart-type/quantiles
dans `config.json`), échantillon courant = 30 derniers jours.

### Étape 4.3 — `report-service` (read-model CQRS)

- **Ne produit aucune donnée propre** : projette les événements dans `irrigation_journal`.
- KPI : volume m³/ha, jours de stress, **productivité de l'eau** (kg/m³).
- Export CSV et **PDF via OpenPDF**.
- **Pseudonymisation** des parcelles dans les exports (BNF-09) : remplace `parcelId` par
  `P-001`, `P-002`… avec une correspondance stockée séparément.

---

## Phase 5 — Frontend (7 jours)

### Étape 5.1 — Structure

React 18 + Vite + TypeScript + TanStack Query + Tailwind. **PWA** (l'agriculteur est sur mobile).

4 espaces, un par rôle :

| Rôle | Écran principal |
|---|---|
| `FARMER` | Carte parcelle + **dose du jour en mm et m³/ha** + intervalle + bouton « J'ai irrigué » |
| `AGRONOMIST` | File de recommandations à valider, avec motif obligatoire ; courbe de la sonde |
| `RESEARCHER` | Comparaison des 9 méthodes, couverture, dérive |
| `ADMIN` | Parcelles, sondes, règles d'alerte, DLQ |

**Comment coder** : génère le client TypeScript depuis les contrats OpenAPI de chaque service
(`openapi-generator-cli generate -i http://localhost:8080/v3/api-docs -g typescript-fetch`).
Ne tape **jamais** les DTO à la main : ils divergeront.

### Étape 5.2 — Détails qui font la différence

- Afficher **toujours** `reliability` : un badge orange `DEGRADED` avec la raison
  (`SENSOR_STALE`) quand la sonde est périmée. C'est une exigence du PDF, pas un détail.
- Afficher l'intervalle `[lowMm, highMm]` sous forme de bande, pas seulement la dose.
- Un bouton « Pourquoi cette dose ? » qui appelle les valeurs de Shapley.
- Mode hors-ligne : mettre en cache la dernière recommandation (service worker).

---

## Phase 6 — Validation (4 jours)

### Étape 6.1 — Non-régression scientifique

Rejoue le protocole du notebook **via l'API** : 200 dates du jeu de test, appel
`POST /api/v1/recommendations`, compare à `baseline_metrics.json`.

Critère : `|RMSE_api - RMSE_notebook| < 0.5 mm` et couverture à 90 % à ±2 points.
**Si ça échoue, le portage est faux** — c'est le seul test qui compte vraiment.

### Étape 6.2 — Tests obligatoires par service

| Type | Outil | Exigence |
|---|---|---|
| Contrat d'API | `@WebMvcTest` + MockMvc | 100 % des endpoints |
| Domaine | JUnit 5 | tous les invariants (TAW, RAW, cap, quota) |
| Architecture | **ArchUnit** | `domain` ne dépend de rien ; `api` ne dépend pas de `infrastructure` |
| Intégration | **Testcontainers** | Postgres, Timescale, RabbitMQ réels |
| Sécurité | MockMvc + `@WithMockUser` | 401/403 sur chaque route |
| Charge | k6 / Gatling | p95 < 100 ms sur `POST /recommendations` |

### Étape 6.3 — Observabilité de bout en bout

- Micrometer + Prometheus + Grafana (dashboard par service).
- **Trace d'inférence** : `traceId` propagé de la Gateway jusqu'à la réponse, avec
  `modelCode`, `modelVersion`, `latencyMs`. Le PDF l'exige (`traceId` dans la réponse).
- Alarmes : couverture < 85 %, DLQ non vide, circuit ouvert, latence p95 > 200 ms.

### Étape 6.4 — Scénarios de dégradation

4 tests de bout en bout à écrire :

1. Sonde périmée 5 j → réponse `DEGRADED` + `SENSOR_STALE`, dose calculée sans sonde.
2. Météo indisponible → **503** puis repli FAO-56, statut `DEGRADED`.
3. Quota 150 m³/ha → `QUOTA_EAU_ATTEINT`, dose = 15 mm.
4. Worker/moteur indisponible → `DEGRADED` avec repli FAO-56 + sonde.

---

## Récapitulatif du calendrier

| Phase | Contenu | Durée | Livrable de sortie |
|---|---|---|---|
| 0 | Geler le moteur + export ONNX | 2 j | `models/olv3/*.onnx`, `baseline_metrics.json`, `model_routing.csv` |
| 1 | Socle, Eureka, Config, Gateway, auth | 3 j | `docker compose up` vert + JWT fonctionnel |
| 2 | parcel, weather, forecast, sensor | 6 j | 4 services + événements publiés |
| 3 | **recommendation-service** | 10 j | `/api/v1/recommendations` conforme + golden features vertes |
| 4 | alert, monitoring, report | 6 j | 3 services + notifications + rapports |
| 5 | Frontend PWA 4 rôles | 7 j | Application mobile-first |
| 6 | Validation, charge, dégradation | 4 j | Non-régression < 0,5 mm, tous tests verts |
| | **Total** | **38 j** | |

---

## Ordre de démarrage concret (cette semaine)

1. **Jour 1** : Phase 0.1 → 0.2 (run de référence + `model_routing.csv`).
2. **Jour 2** : Phase 0.3 → 0.4 (**export ONNX + test de fidélité 1e-4**). C'est le point de
   non-retour : si l'export échoue, il faut changer de stratégie maintenant, pas dans 3 semaines.
3. **Jour 3** : Phase 1.1 → 1.2 (arborescence Maven + docker-compose qui démarre).
4. **Jour 4–5** : Phase 1.4 (`auth-service` complet, JWT RS256 vérifié).

Ne commence **jamais** `recommendation-service` avant que `auth`, `parcel`, `weather`,
`forecast` et `sensor` répondent réellement. Sans eux, tu coderais le cœur contre des mocks
qui te feraient perdre du temps.
