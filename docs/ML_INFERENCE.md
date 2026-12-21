# Service d'inference OLV-3

Le modele de dose d'irrigation retenu par le projet est **hybride** : un bilan
hydrique FAO-56 auquel s'ajoute un modele de boosting entraine par le notebook
`OLV3_NOTEBOOK_UNIQUE_v2_remarques_corrige.ipynb`. Ce modele n'existe que sous
forme d'artefacts Python (scikit-learn / XGBoost / joblib) : on ne peut pas
l'executer dans la JVM sans le reecrire.

D'ou `services/ml-inference-service` : un worker FastAPI qui charge les
artefacts et expose un contrat HTTP stable. `prediction-service` reste le
proprietaire de la decision metier ; il appelle le worker et retombe sur FAO-56
pur si celui-ci est indisponible.

```
web ──► api-gateway ──► prediction-service ──HTTP──► ml-inference-service
                              │                            │
                              │                            └── bundle.pkl
                              └──► predictiondb                 olv3_models.json
                                   (modele, version_modele, calibration_conforme)
```

## Contrat HTTP

| Methode | Chemin                | Role                                              |
|---------|-----------------------|---------------------------------------------------|
| GET     | `/health`             | vivacite, version du modele, nombre de variables  |
| GET     | `/v1/model`           | liste des variables, quantiles conformes, params  |
| POST    | `/v1/predict`         | une dose + intervalle conforme + statut           |
| POST    | `/v1/predict/batch`   | le meme calcul sur une liste de parcelles         |

Le champ `SERVICE_TOKEN`, s'il est defini, exige l'en-tete
`x-service-token` sur tous les appels.

## Regles metier

Le worker applique les regles de la cellule 86 du notebook, dans cet ordre :

| Code                     | Effet                                                     |
|--------------------------|-----------------------------------------------------------|
| `PLAFOND_DEBIT_SYSTEME`  | dose plafonnee a `9 mm/j`                                 |
| `PLUIE_PREVUE_DOSE_REDUITE` | pluie >= 15 mm : la dose est ramenee a 0                 |
| `QUOTA_EAU_ATTEINT`      | quota d'eau epuise : la dose est ramenee a 0               |
| `DOSE_NEGLIGEABLE`       | dose < 2 mm : arrondie a 0                                 |

`prediction-service` applique ensuite `DoseBounds.clamp`, qui borne la dose a
`[0 ; 9 x horizon] mm` et reconstruit l'intervalle.

## Degradation

Le worker compare l'age du releve de sonde a `PROBE_MAX_AGE_DAYS = 3`.

- sonde fraiche : variables construites depuis `fao_probe_H` ;
- sonde perimee ou absente : `fao_H` + `q_safe` (quantile conformel safe), et
  le statut passe a `DEGRADED`.

Si le worker est injoignable, `MlDoseModel` journalise un WARN et appelle
`Fao56DoseModel`. La reponse porte alors `degraded: true` et
`strategy: CONFORMAL_DEGRADE` : le systeme ne tombe jamais en panne.

## Variables attendues

Le modele consomme 32 variables : saisonnalite (`doy_sin`, `doy_cos`), meteo
(`tmean`, `tmax`, `tmin`, `rh`, `u2`, `rs`, `p`), lissage ET0 et pluie
(`et0_m3` a `p_s30`), previsions (`fc_*`), sonde (`probe_dr`, `probe_age`),
humidite du sol (`sm07_lag5`, `sm728_lag5`) et les grandeurs physiques
`fao_dr`, `fao_H`, `fao_probe_H`.

L'API de prediction accepte un bloc `weather` facultatif. S'il est fourni, ces
variables sont utilisees telles quelles. Sinon `MlDoseModel` les reconstruit a
partir de ET0 et d'un profil saisonnier figé (doy = 180) : les variables
physiques restent exactes, les autres sont des approximations plausibles.

## Reentrainer et regenerer les artefacts

```bash
cd services/ml-inference-service
python -m venv .venv && .venv/Scripts/activate    # Windows
pip install -r requirements.txt

# Rejoue les cellules 3-93 du notebook puis exporte (compte ~26 minutes).
python build_models.py

# Reconstruit uniquement les exports depuis olv3_models.joblib deja entraine.
python build_models.py --replay
```

Les artefacts sont ecrits dans `models/` :

| Fichier              | Contenu                                                     |
|----------------------|-------------------------------------------------------------|
| `bundle.pkl`         | modeles entraines + quantiles conformes + liste des variables |
| `olv3_models.joblib` | sortie brute du notebook                                     |
| `olv3_models.json`   | metadonnees lisibles (version, variables, metriques)         |

Ces fichiers sont **versionnes en exclu** : ils pesent ~36 Mo, sont
regenerables, et `.gitignore` les exclut. En Docker ils sont copies dans
l'image par le `COPY models ./models` du Dockerfile.

## Deploiement

```bash
docker compose -f infrastructure/docker/docker-compose.yml up -d ml-inference-service
```

Le service ecoute sur `8097` et publie le meme port sur l'hote. Il rejoint le
reseau `olivesmart`, donc `prediction-service` l'atteint via
`http://ml-inference-service:8097`.

Cote Java, la liaison est configuree par :

```yaml
olivesmart:
  ml:
    enabled: true
    base-url: http://ml-inference-service:8097
    service-token: ""
    timeout: 900ms
```

`GET /api/v1/models/inference` expose l'etat de cette liaison (joignable ou
non, version servie, nombre de variables). La console web l'affiche dans
l'espace ML, rafraichi toutes les 60 s.

## Limites connues

- Le modele a ete entraine sur **une seule campagne** (2011). La RMSE saisonniere
  sur 5 graines vaut 6,33 mm pour l'hybride, contre 13,60 mm pour FAO-56 pur :
  le gain est reel mais l'incertitude reste large.
- Les previsions meteo ne sont reelles que si l'appelant renseigne `weather`.
  Le front ne le fait pas encore : la console affiche donc des doses issues de
  variables reconstituees.
- Un seul modele est reellement servi. `lstm-h7` et `tcn-h7` existent en base
  et tombent sur l'heuristique `ResidualDoseModel`, pas sur un reseau entraine.
