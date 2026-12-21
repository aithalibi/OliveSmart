"""Worker FastAPI `irrigation-ml-worker` — sert les modeles OLV-3 entraines.

Le contrat JSON est celui du notebook de reference (`OLV3_NOTEBOOK_UNIQUE_v2`,
cellule 87), complete par les regles metier de la cellule 86 :

  * dose brute = `fao_probe_H` + prediction du modele hybride (residu FAO-56) ;
  * bornage `[0 ; max_mm_per_day * horizonDays]` ;
  * regles metier : pluie prevue, quota d'eau, dose negligeable ;
  * intervalle conforme asymetrique (q05 / q95 / q90 de securite).

Sonde perimee ou absente (`probeAgeDays > 3`) -> mode degrade, sans sonde, avec
la marge de securite apprise (`q_safe`) et le statut `DEGRADED` que le service
Java traduit en `ModeCalcul.DEGRADE_FAO_SONDE`.
"""

from __future__ import annotations

import json
import math
import os
import time
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Any, Dict, List, Optional

import joblib
import numpy as np
from fastapi import FastAPI, Header, HTTPException, Request
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

HERE = Path(__file__).resolve().parent
MODELS_DIR = Path(os.environ.get("MODELS_DIR", str(HERE.parent / "models")))
MODEL_PATH = Path(os.environ.get("MODEL_PATH", str(MODELS_DIR / "bundle.pkl")))
PARAMS_PATH = Path(os.environ.get("PARAMS_PATH", str(MODELS_DIR / "olv3_models.json")))
SERVICE_TOKEN = os.environ.get("SERVICE_TOKEN", "").strip()

# Regles metier (cellule 86 du notebook).
MAX_MM_PER_DAY = 9.0
RAIN_SKIP_MM = 15.0
MIN_DOSE_MM = 2.0
PROBE_MAX_AGE_DAYS = 3

BUNDLE: Dict[str, Any] = {}
PARAMS: Dict[str, Any] = {}


@asynccontextmanager
async def lifespan(_: FastAPI):
    _load()
    yield
    BUNDLE.clear()


app = FastAPI(title="irrigation-ml-worker", version="1.0", lifespan=lifespan)


def _load() -> None:
    if not MODEL_PATH.exists():
        raise RuntimeError(
            f"Modele absent : {MODEL_PATH}. Lancer `python build_models.py` pour le regenerer."
        )
    BUNDLE.clear()
    BUNDLE.update(joblib.load(MODEL_PATH))
    if PARAMS_PATH.exists():
        PARAMS.clear()
        PARAMS.update(json.loads(PARAMS_PATH.read_text(encoding="utf-8")))


def _version() -> str:
    return str(BUNDLE.get("version", PARAMS.get("version", "unknown")))


# --------------------------------------------------------------------------- #
# Schemas
# --------------------------------------------------------------------------- #


class Uncertainty(BaseModel):
    level: float
    method: str
    lowMm: float
    highMm: float
    safetyDoseMm: float


class PredictResponse(BaseModel):
    doseMm: float
    doseM3PerHa: float
    rawModelDoseMm: float
    status: str
    ruleFlags: List[str]
    uncertainty: Uncertainty
    modelName: str
    modelVersion: str
    probeAgeDays: int
    horizonDays: int
    latencyMs: float


class PredictRequest(BaseModel):
    parcelId: str
    horizonDays: int = Field(..., ge=1, le=14)
    features: Dict[str, float]
    probeAgeDays: int = Field(..., ge=0)
    rainForecastMm: Optional[float] = None
    waterQuotaM3Ha: Optional[float] = None
    maxMmPerDay: Optional[float] = None
    traceId: Optional[str] = None


class BatchPredictRequest(BaseModel):
    requests: List[PredictRequest] = Field(..., min_length=1, max_length=500)


# --------------------------------------------------------------------------- #
# Moteur
# --------------------------------------------------------------------------- #


def _check_token(x_service_token: Optional[str]) -> None:
    if SERVICE_TOKEN and x_service_token != SERVICE_TOKEN:
        raise HTTPException(
            status_code=401,
            detail={
                "type": "about:blank",
                "title": "Unauthorized",
                "status": 401,
                "detail": "Jeton de service invalide.",
            },
        )


def _business_rules(
    dose: float, horizon: int, req: PredictRequest
) -> tuple[float, List[str]]:
    """Plafond de debit, pluie prevue, quota d'eau, dose negligeable."""
    d = dose
    flags: List[str] = []

    cap = (req.maxMmPerDay or MAX_MM_PER_DAY) * horizon
    if d > cap:
        d = cap
        flags.append("PLAFOND_DEBIT_SYSTEME")

    rain = req.rainForecastMm
    if rain is not None and rain >= RAIN_SKIP_MM:
        d *= 0.5
        flags.append("PLUIE_PREVUE_DOSE_REDUITE")

    if req.waterQuotaM3Ha is not None and d * 10 > req.waterQuotaM3Ha:
        d = req.waterQuotaM3Ha / 10.0
        flags.append("QUOTA_EAU_ATTEINT")

    if d < MIN_DOSE_MM:
        d = 0.0
        flags.append("DOSE_NEGLIGEABLE")

    return d, flags


def _predict_one(req: PredictRequest) -> PredictResponse:
    started = time.perf_counter()
    feats = list(BUNDLE["feature_list_hybrid"])
    missing = [f for f in feats if f not in req.features]
    if missing:
        raise HTTPException(
            status_code=422,
            detail={"type": "about:blank", "title": "Missing features", "missing": missing},
        )

    values = [float(req.features[f]) for f in feats]
    non_finite = [name for name, v in zip(feats, values) if not math.isfinite(v)]
    if non_finite:
        raise HTTPException(
            status_code=422,
            detail={"type": "about:blank", "title": "Non-finite features", "features": non_finite},
        )

    probe_ok = req.probeAgeDays <= PROBE_MAX_AGE_DAYS and math.isfinite(
        float(req.features.get("fao_probe_H", float("nan")))
    )

    base_key = "fao_probe_H" if probe_ok else "fao_H"
    base = float(req.features[base_key])

    residual = float(np.asarray(BUNDLE["hybrid"].predict([values]), dtype=float).ravel()[0])
    raw = max(0.0, base + residual)
    raw = min(raw, MAX_MM_PER_DAY * req.horizonDays)

    q_lo, q_hi = float(BUNDLE["q_lo"]), float(BUNDLE["q_hi"])
    q_safe = float(BUNDLE["q_safe"])
    if not probe_ok:
        raw += q_safe  # marge apprise en mode degrade (cellule 86)

    dose, flags = _business_rules(raw, req.horizonDays, req)

    return PredictResponse(
        doseMm=round(dose, 2),
        doseM3PerHa=round(dose * 10.0, 2),
        rawModelDoseMm=round(raw, 2),
        status="OK" if probe_ok else "DEGRADED",
        ruleFlags=flags,
        uncertainty=Uncertainty(
            level=0.90,
            method="conformal_rolling_asymmetric",
            lowMm=round(max(0.0, dose + q_lo), 2),
            highMm=round(dose + q_hi, 2),
            safetyDoseMm=round(dose + q_safe, 2),
        ),
        modelName="hybride_fao56_boosting",
        modelVersion=_version(),
        probeAgeDays=req.probeAgeDays,
        horizonDays=req.horizonDays,
        latencyMs=round((time.perf_counter() - started) * 1000.0, 2),
    )


# --------------------------------------------------------------------------- #
# Routes
# --------------------------------------------------------------------------- #


@app.get("/health")
def health() -> Dict[str, Any]:
    if not BUNDLE:
        _load()
    return {
        "status": "ok",
        "modelVersion": _version(),
        "features": len(BUNDLE.get("feature_list_hybrid", [])),
        "seed": PARAMS.get("seed"),
    }


@app.get("/v1/model")
def model_info() -> Dict[str, Any]:
    """Metadonnees du modele servi : feature lists, hyperparametres, RMSE de reference."""
    if not BUNDLE:
        _load()
    return {
        "version": _version(),
        "featureListHybrid": BUNDLE.get("feature_list_hybrid", []),
        "featureListMl": BUNDLE.get("feature_list_ml", []),
        "conformal": {
            "qLowMm": BUNDLE.get("q_lo"),
            "qHighMm": BUNDLE.get("q_hi"),
            "qSafetyMm": BUNDLE.get("q_safe"),
        },
        "params": PARAMS,
    }


@app.post("/v1/predict", response_model=PredictResponse)
def predict(req: PredictRequest, x_service_token: Optional[str] = Header(None)):
    if not BUNDLE:
        _load()
    _check_token(x_service_token)
    return _predict_one(req)


@app.post("/v1/predict/batch", response_model=List[PredictResponse])
def predict_batch(req: BatchPredictRequest, x_service_token: Optional[str] = Header(None)):
    if not BUNDLE:
        _load()
    _check_token(x_service_token)
    return [_predict_one(r) for r in req.requests]


@app.exception_handler(HTTPException)
async def http_exception_handler(_: Request, exc: HTTPException):
    return JSONResponse(status_code=exc.status_code, content=exc.detail)
