"""Regenere les modeles entraines d'OLV-3 a partir du notebook de reference.

Le notebook `OLV3_NOTEBOOK_UNIQUE_v2_remarques_corrige` est la source de verite
scientifique. Il n'exporte que `olv3_models.joblib`, insuffisant pour servir
l'API : ce script rejoue exactement les memes cellules puis produit

  * `models/olv3_models.joblib`  - artefact brut du notebook (inchange) ;
  * `models/olv3_models.json`    - parametres et metadonnees lisibles par tout langage ;
  * `models/bundle.pkl`          - objets scikit-learn/xgboost prets a predire.

Les cellules de graphiques sont ignorees : on ne calcule que ce qui sert a
entrainer et exporter les modeles.

Usage :
    python build_models.py               # execution complete (~10-20 min avec Internet)
    OLV3_QUICK=1 python build_models.py  # recherche d'hyperparametres reduite (debogage)
    OLV3_REQUIRE_REAL=0 python build_models.py  # climat synthetique, hors ligne
"""

from __future__ import annotations

import json
import os
import sys
import time
from pathlib import Path

os.environ.setdefault("MPLBACKEND", "Agg")

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt

# Le notebook appelle plt.show() a chaque figure ; en mode headless on neutralise.
plt.show = lambda *a, **k: None

HERE = Path(__file__).resolve().parent
NB_EXTRACT = HERE / "_notebook_extract.py"
MODELS_DIR = HERE / "models"
MODELS_DIR.mkdir(exist_ok=True)

# Cellules de code a rejouer : tout jusqu'a l'export du notebook inclus.
FIRST_CELL = 3
LAST_CELL = 93


def cells_to_run(extract: str) -> str:
    """Ne conserve que les cellules [FIRST_CELL, LAST_CELL] du script extrait."""
    kept: list[str] = []
    keep = False
    for line in extract.splitlines():
        if line.startswith("# ---- cell ") and line.endswith(" ----"):
            num = int(line.split()[3])
            keep = FIRST_CELL <= num <= LAST_CELL
        if keep:
            kept.append(line)
    return "\n".join(kept)


def export(ns: dict, models_dir: Path) -> None:
    """Ajoute les exports manquants au notebook (JSON + bundle pickle)."""
    import joblib

    required = ["S0", "W0", "pool_lo", "pool_hi", "safe_q", "SEED", "H_MAIN", "HORIZONS"]
    missing = [name for name in required if name not in ns]
    if missing:
        raise RuntimeError(f"Variables absentes du notebook : {missing}")

    s0 = ns["S0"]
    w0 = ns["W0"]
    raw_path = models_dir / "olv3_models.joblib"
    if not raw_path.exists():
        raise RuntimeError(f"Le notebook n'a pas produit {raw_path}")

    # 1. Parametres lisibles : tout ce que le service Java a besoin de verifier.
    params = {
        "version": f"olv3-1.0-seed{ns['SEED']}",
        "seed": int(ns["SEED"]),
        "horizonDays": int(ns["H_MAIN"]),
        "horizons": [int(h) for h in ns["HORIZONS"]],
        "efficiency": float(ns["EFF"]),
        "targetDeficitMm": float(ns["D_TARGET"]),
        "maxDoseMm": float(ns["DOSE_MAX"]),
        "weatherSource": ns.get("WEATHER_SOURCE", "inconnue"),
        "trainedOn": f"{ns.get('START')} -> {ns.get('END')}",
        "trainEnd": ns.get("TRAIN_END"),
        "validationEnd": ns.get("VAL_END"),
        "hyperparameters": ns.get("HYPERPARAMETERS", {}),
        "conformal": {
            "level": 0.90,
            "method": "conformal_rolling_asymmetric",
            "qLowMm": float(ns["pool_lo"]),
            "qHighMm": float(ns["pool_hi"]),
            "qSafetyMm": float(ns["safe_q"]),
        },
        "features": {
            "hybrid": list(w0["HYB"]),
            "ml": list(w0["ML"]),
        },
        "models": {
            "hybrid": {"kind": "fao56_residual_boosting", "family": "HYBRID"},
            "boosting": {"kind": "gradient_boosting", "family": "GBM"},
            "randomForest": {"kind": "random_forest", "family": "RF"},
        },
        "metrics": _metrics(ns),
    }
    (models_dir / "olv3_models.json").write_text(
        json.dumps(params, indent=2, ensure_ascii=False), encoding="utf-8"
    )

    # 2. Bundle pret a predire.
    joblib.dump(
        {
            "hybrid": s0["hy"].m,
            "boosting": s0["gb"].m,
            "random_forest": s0["rf"],
            "climatology": s0["clim"],
            "feature_list_hybrid": list(w0["HYB"]),
            "feature_list_ml": list(w0["ML"]),
            "q_lo": float(ns["pool_lo"]),
            "q_hi": float(ns["pool_hi"]),
            "q_safe": float(ns["safe_q"]),
            "version": params["version"],
        },
        models_dir / "bundle.pkl",
    )

    print("\n=== Exports ===")
    for path in sorted(models_dir.iterdir()):
        print(f"  {path.name:24s} {path.stat().st_size / 1024:8.1f} Ko")


def replay_from_joblib(models_dir: Path) -> int:
    """Reconstruit `olv3_models.json` et `bundle.pkl` depuis l'artefact du notebook.

    Utile quand l'entrainement a deja tourne : evite 25 minutes de calcul.
    """
    import joblib

    raw_path = models_dir / "olv3_models.joblib"
    if not raw_path.exists():
        print(f"Artefact absent : {raw_path}", file=sys.stderr)
        return 1
    raw = joblib.load(raw_path)

    class _Wrapper:
        """Le notebook stocke un objet a attribut `.m` ; on accepte les deux formes."""

        def __init__(self, m):
            self.m = m

    def _m(value):
        return value.m if hasattr(value, "m") else value

    ns = {
        "SEED": 42,
        "H_MAIN": 7,
        "HORIZONS": [3, 7, 14],
        "EFF": 0.9,
        "D_TARGET": 20.0,
        "DOSE_MAX": 25.0,
        "pool_lo": raw["q_lo"],
        "pool_hi": raw["q_hi"],
        "safe_q": raw["q_safe"],
        "S0": {
            "hy": _Wrapper(_m(raw["hybrid"])),
            "gb": _Wrapper(_m(raw["boosting"])),
            "rf": raw["rf"],
            "clim": raw["clim"],
        },
        "W0": {"HYB": raw["feature_list"], "ML": raw["ml_features"]},
        "RESULTS": {},
        "WEATHER_SOURCE": "NASA POWER (reel)",
        "START": "20041001",
        "END": "20241231",
        "TRAIN_END": "2018-12-31",
        "VAL_END": "2021-12-31",
    }
    export(ns, models_dir)
    return 0




def _metrics(ns: dict) -> dict:
    """Tableau RMSE du notebook, filtre sur les modeles servis."""
    try:
        table = ns["RESULTS"]["tableau"]
    except Exception:
        return {}
    keep = {"LSTM (PyTorch)", "TCN (PyTorch)", "Hybride FAO-56 + boosting residual",
            "XGBoost", "CatBoost", "Random Forest", "FAO-56 + sonde", "FAO-56 sans sonde"}
    out = {}
    for row in table:
        name = row.get("modele") or row.get("Mod\u00e8le")
        if name in keep:
            out[name] = {
                "rmse": row.get("RMSE"),
                "mae": row.get("MAE"),
                "r2": row.get("R2"),
            }
    return out


def main() -> int:
    if "--replay" in sys.argv:
        return replay_from_joblib(MODELS_DIR)

    if not NB_EXTRACT.exists():
        print(f"Extraction du notebook absente : {NB_EXTRACT}", file=sys.stderr)
        return 1

    code = cells_to_run(NB_EXTRACT.read_text(encoding="utf-8"))
    print(f"Execution des cellules {FIRST_CELL}-{LAST_CELL} ({len(code.splitlines())} lignes)...")
    started = time.perf_counter()

    namespace: dict = {"__name__": "__main__", "__file__": str(NB_EXTRACT)}
    exec(compile(code, str(NB_EXTRACT), "exec"), namespace)

    print(f"\nEntrainement termine en {time.perf_counter() - started:.0f} s")
    export(namespace, MODELS_DIR)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
