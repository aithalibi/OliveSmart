# ---- cell 3 ----
# Contrôle obligatoire de l’environnement (aucune réinstallation automatique)
import sys, os, platform, importlib, importlib.metadata as md
import torch, torch.nn as nn
from IPython.display import display
for package in ('numpy','pandas','matplotlib','scipy','sklearn','xgboost','catboost','torch','requests','joblib'):
    module=importlib.import_module(package)
    print(package, getattr(module,'__version__','OK'))
torch.set_num_threads(1)
nn.LSTM(2,2)(torch.zeros(1,3,2)); nn.Conv1d(2,2,3)(torch.zeros(1,2,5))
print('Python',sys.version,'| CPU logiques',os.cpu_count(),'| CUDA',torch.cuda.is_available())
os.environ['OLV3_REQUIRE_REAL']='1'
os.environ['OLV3_QUICK']='0'
os.makedirs('outputs/figures',exist_ok=True)
# ---- cell 5 ----
# --- 0. Configuration, dépendances optionnelles, graine ---------------------------------------------------------
import os, time, warnings, math, copy
import numpy as np, pandas as pd
import matplotlib
import matplotlib.pyplot as plt
from sklearn.ensemble import RandomForestRegressor, HistGradientBoostingRegressor
from sklearn.neural_network import MLPRegressor
from sklearn.model_selection import ParameterSampler
warnings.filterwarnings("ignore")

SEED = 42
np.random.seed(SEED)
LAT, LON, ELEV = 31.63, -8.00, 460.0           # Haouz / Marrakech
START, END = "20041001", "20241231"
HMAX, H_MAIN, HORIZONS = 14, 7, [3, 7, 14]
TRAIN_END, VAL_END = "2018-12-31", "2021-12-31"  # train 2005-2018 | val 2019-2021 | test 2022-2024
USE_REAL_WEATHER = True                          # NASA POWER + Open-Meteo (ERA5-Land)
QUICK = os.environ.get("OLV3_QUICK", "0") == "1"               # 1 = recherche d'hyperparamètres réduite (débogage)
REQUIRE_REAL = os.environ.get("OLV3_REQUIRE_REAL", "1") == "1"   # 1 = refuse le repli synthétique ; mettre 0 pour un essai hors-ligne
from datetime import datetime, timezone
CACHE_DIR = "outputs"
OUT = os.path.join(CACHE_DIR, "run_" + datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%S%fZ")); os.makedirs(f"{OUT}/figures", exist_ok=True)
print("Dossier des nouveaux résultats :", OUT)

HAS_XGB = HAS_TORCH = False
try:
    import xgboost as xgb; HAS_XGB = True
except Exception: pass
try:
    import torch, torch.nn as nn; HAS_TORCH = True; torch.manual_seed(SEED)
except Exception: pass
print(f"XGBoost: {HAS_XGB} | PyTorch: {HAS_TORCH} | seed={SEED}")
plt.rcParams.update({"figure.dpi": 100, "axes.grid": True, "grid.alpha": .3, "axes.spines.top": False, "axes.spines.right": False})

def savefig(name):
    plt.tight_layout(); plt.savefig(f"{OUT}/figures/{name}.png", dpi=130); plt.show()
# ---- cell 7 ----
def ra_mj(doy, lat_deg):
    phi = np.radians(lat_deg); dr = 1 + 0.033*np.cos(2*np.pi*doy/365); dec = 0.409*np.sin(2*np.pi*doy/365 - 1.39)
    ws = np.arccos(np.clip(-np.tan(phi)*np.tan(dec), -1, 1))
    return (24*60/np.pi)*0.0820*dr*(ws*np.sin(phi)*np.sin(dec) + np.cos(phi)*np.cos(dec)*np.sin(ws))

def es_kpa(t): return 0.6108*np.exp(17.27*t/(t + 237.3))

def et0_pm(tmean, tmax, tmin, rh, u2, rs, doy, lat, elev):
    P = 101.3*((293 - 0.0065*elev)/293)**5.26; gamma = 0.000665*P
    es = (es_kpa(tmax) + es_kpa(tmin))/2; ea = es_kpa(tmean)*rh/100
    delta = 4098*es_kpa(tmean)/(tmean + 237.3)**2
    ra = ra_mj(doy, lat); rso = (0.75 + 2e-5*elev)*ra
    rn = 0.77*rs - 4.903e-9*(((tmax + 273.16)**4 + (tmin + 273.16)**4)/2)*(0.34 - 0.14*np.sqrt(ea))*(1.35*np.clip(rs/rso, 0.3, 1.0) - 0.35)
    num = 0.408*delta*rn + gamma*900/(tmean + 273)*u2*(es - ea)
    return np.maximum(num/(delta + gamma*(1 + 0.34*u2)), 0)
# ---- cell 9 ----
def fetch_nasa_power(lat, lon, start, end):
    import requests
    pars = "T2M,T2M_MAX,T2M_MIN,RH2M,WS2M,ALLSKY_SFC_SW_DWN,PRECTOTCORR"
    url = (f"https://power.larc.nasa.gov/api/temporal/daily/point?parameters={pars}&community=AG"
           f"&longitude={lon}&latitude={lat}&start={start}&end={end}&format=JSON")
    response = requests.get(url, timeout=180); response.raise_for_status()
    d = response.json()["properties"]["parameter"]
    df = pd.DataFrame(d); df.index = pd.to_datetime(df.index, format="%Y%m%d")
    df = df.replace(-999, np.nan).rename(columns={"T2M": "tmean", "T2M_MAX": "tmax", "T2M_MIN": "tmin", "RH2M": "rh",
                                                   "WS2M": "u2", "ALLSKY_SFC_SW_DWN": "rs", "PRECTOTCORR": "p"})
    if df["rs"].mean() < 12: df["rs"] *= 3.6          # kWh/m²/j -> MJ/m²/j
    n_na = int(df.isna().sum().sum()); df = df.interpolate(limit=2)
    assert df.isna().sum().sum() == 0, "trous > 2 jours dans la météo : à traiter explicitement"
    print(f"NASA POWER : {len(df)} jours, {n_na} valeurs manquantes interpolées (≤ 2 j consécutifs)")
    return df

def synth_weather(start, end, lat, seed):
    r = np.random.default_rng(seed); idx = pd.date_range(start, end, freq="D"); n = len(idx)
    doy = idx.dayofyear.values; yrs = idx.year.values; s = np.sin(2*np.pi*(doy - 110)/365.25)
    def ar1(phi, sd):
        e = r.normal(0, sd*np.sqrt(1 - phi**2), n); x = np.zeros(n)
        for i in range(1, n): x[i] = phi*x[i-1] + e[i]
        return x
    tmean = 18.5 + 9.0*s + ar1(0.75, 2.3) + 0.03*(yrs - yrs.min())
    dtr = 15 + 2*s + r.normal(0, 1.2, n)
    tmax, tmin = tmean + dtr/2, tmean - dtr/2
    ymult = dict(zip(np.unique(yrs), np.exp(r.normal(0, 0.3, len(np.unique(yrs))))))
    pw = 0.12 - 0.10*s; wet = np.zeros(n, bool); p = np.zeros(n)
    for i in range(n):
        prev = wet[i-1] if i else False
        wet[i] = r.random() < pw[i]*(1.8 if prev else 0.85)
        if wet[i]: p[i] = r.gamma(0.7, 9.0)*ymult[yrs[i]]
    rh = np.clip(55 - 18*s - 1.0*ar1(0.7, 3) + 15*wet + r.normal(0, 5, n), 15, 98)
    u2 = np.clip(r.gamma(5, 0.45) + 0.3*s + r.normal(0, .3, n), 0.5, 8)
    cloud = np.clip(r.beta(1, 4, n) + 0.5*wet, 0, 1)
    rs = np.maximum(0.75*ra_mj(doy, lat)*(1 - 0.55*cloud), 1.0)
    return pd.DataFrame(dict(tmean=tmean, tmax=tmax, tmin=tmin, rh=rh, u2=u2, rs=rs, p=p), index=idx)

WEATHER_SOURCE = "synthétique"
cache = f"{CACHE_DIR}/nasa_power_{LAT}_{LON}.csv"
if USE_REAL_WEATHER:
    try:
        if os.path.exists(cache): wx = pd.read_csv(cache, index_col=0, parse_dates=True)
        else: wx = fetch_nasa_power(LAT, LON, START, END); wx.to_csv(cache)
        WEATHER_SOURCE = "NASA POWER (réel)"
    except Exception as e:
        print("NASA POWER indisponible ->", type(e).__name__, "-> climat synthétique")
if WEATHER_SOURCE == "synthétique":
    if REQUIRE_REAL: raise RuntimeError("NASA POWER inaccessible et OLV3_REQUIRE_REAL=1 : vérifiez la connexion Internet (ou exportez OLV3_REQUIRE_REAL=0 pour un essai synthétique).")
    wx = synth_weather(START, END, LAT, SEED)
doy = wx.index.dayofyear.values
wx["et0"] = et0_pm(wx.tmean.values, wx.tmax.values, wx.tmin.values, wx.rh.values, wx.u2.values, wx.rs.values, doy, LAT, ELEV)
print("SOURCE MÉTÉO :", WEATHER_SOURCE, "|", wx.index[0].date(), "->", wx.index[-1].date(), "|", len(wx), "jours")
print(f"ET0 annuelle moyenne = {wx.et0.resample('YE').sum().mean():.0f} mm | pluie annuelle moyenne = {wx.p.resample('YE').sum().mean():.0f} mm")
wx.describe().round(2)
# ---- cell 11 ----
def fetch_open_meteo(lat, lon, start, end):
    import requests
    s0, e0 = pd.Timestamp(start), pd.Timestamp(end); dparts, hparts = [], []
    for y in range(s0.year, e0.year + 1):
        a = max(s0, pd.Timestamp(f"{y}-01-01")).strftime("%Y-%m-%d"); b = min(e0, pd.Timestamp(f"{y}-12-31")).strftime("%Y-%m-%d")
        prm = dict(latitude=lat, longitude=lon, start_date=a, end_date=b, timezone="UTC",
                   daily="et0_fao_evapotranspiration,precipitation_sum", hourly="soil_moisture_0_to_7cm,soil_moisture_7_to_28cm")
        for attempt in range(4):
            js = requests.get("https://archive-api.open-meteo.com/v1/archive", params=prm, timeout=120).json()
            if "daily" in js: break
            time.sleep(2 + 3*attempt)                       # limite de débit : on réessaie
        else: raise RuntimeError(js.get("reason", "réponse Open-Meteo invalide"))
        d = pd.DataFrame(js["daily"]); d.index = pd.to_datetime(d.pop("time"))
        h = pd.DataFrame(js["hourly"]); h.index = pd.to_datetime(h.pop("time")); h = h.resample("D").mean()
        dparts.append(d); hparts.append(h)
    om = pd.concat(dparts).join(pd.concat(hparts))
    om = om.rename(columns={"et0_fao_evapotranspiration": "et0_om", "precipitation_sum": "p_om", "soil_moisture_0_to_7cm": "sm07", "soil_moisture_7_to_28cm": "sm728"})
    cover = om.notna().mean().min()
    assert cover > 0.99, f"couverture Open-Meteo insuffisante ({cover:.1%})"
    print(f"Open-Meteo Archive : {len(om)} jours, couverture minimale {cover:.1%}")
    return om.interpolate(limit=2)

OM, om_cache = None, f"{CACHE_DIR}/open_meteo_{LAT}_{LON}.csv"
if WEATHER_SOURCE != "synthétique":
    try:
        OM = pd.read_csv(om_cache, index_col=0, parse_dates=True) if os.path.exists(om_cache) else fetch_open_meteo(LAT, LON, START, END)
        OM.to_csv(om_cache)
    except Exception as e:
        print("Open-Meteo indisponible ->", type(e).__name__, str(e)[:120])
n_real = int(WEATHER_SOURCE != "synthétique") + int(OM is not None)
if REQUIRE_REAL and n_real < 2: raise RuntimeError(f"Seulement {n_real} jeu(x) réel(s) chargé(s) : il en faut 2 (NASA POWER + Open-Meteo). Mettre OLV3_REQUIRE_REAL=0 pour un essai hors-ligne.")

# Contrôle qualité croisé
if OM is not None:
    j = wx[["et0", "p"]].join(OM[["et0_om", "p_om"]], how="inner").dropna()
    QC = pd.Series({"corr ET0 (PM-NASA vs Open-Meteo)": j.et0.corr(j.et0_om), "biais ET0 (mm/j)": (j.et0 - j.et0_om).mean(),
                    "RMSE ET0 (mm/j)": float(np.sqrt(((j.et0 - j.et0_om)**2).mean())), "corr pluie journalière": j.p.corr(j.p_om),
                    "pluie annuelle NASA (mm)": j.p.resample("YE").sum().mean(), "pluie annuelle Open-Meteo (mm)": j.p_om.resample("YE").sum().mean()})
    fig, ax = plt.subplots(1, 2, figsize=(11, 4))
    ax[0].scatter(j.et0_om, j.et0, s=3, alpha=.3); lim = [0, max(j.et0.max(), j.et0_om.max())]; ax[0].plot(lim, lim, "k--", lw=1)
    ax[0].set_xlabel("ET0 Open-Meteo (mm/j)"); ax[0].set_ylabel("ET0 Penman-Monteith (NASA POWER, mm/j)"); ax[0].set_title("Contrôle croisé de l'ET0")
    ax[1].scatter(j.p_om, j.p, s=3, alpha=.3); lim = [0, max(j.p.max(), j.p_om.max())]; ax[1].plot(lim, lim, "k--", lw=1)
    ax[1].set_xlabel("Pluie Open-Meteo (mm/j)"); ax[1].set_ylabel("Pluie NASA POWER (mm/j)"); ax[1].set_title("Contrôle croisé des précipitations")
    savefig("01b_controle_datasets"); print(QC.round(3).to_string())

# Registre des jeux de données effectivement utilisés
DATASETS = pd.DataFrame([
    ["NASA POWER (météo journalière)", "Entrée : T, HR, vent, rayonnement, pluie -> ET0, features", "RÉEL" if WEATHER_SOURCE != "synthétique" else "NON CHARGÉ (synthétique)", len(wx)],
    ["Open-Meteo Archive (ERA5-Land)", "Entrée : ET0 et humidité du sol (décalage 5 j) + contrôle qualité", "RÉEL" if OM is not None else "NON CHARGÉ", 0 if OM is None else len(OM)],
    ["Prévisions météo à 1-14 j", "Entrée : prévisions bruitées (erreur croissante)", "SIMULÉ", len(wx)],
    ["Sonde d'humidité", "Entrée : déficit mesuré (bruit 3 mm, pannes)", "SIMULÉ", len(wx)],
    ["Étiquettes (dose conseillée)", "Cible : simulateur de bilan hydrique", "SIMULÉ (à remplacer par Collecte Maroc)", len(wx)]],
    columns=["Jeu de données", "Rôle", "Statut", "Jours"])
print(f"\nJeux de données RÉELS chargés : {n_real} / 2 requis"); DATASETS
expected_dates = pd.date_range(pd.Timestamp(START), pd.Timestamp(END), freq="D")
assert wx.index.equals(expected_dates) and OM.index.equals(expected_dates), "Dates météo incomplètes ou désordonnées"
assert np.isfinite(wx.to_numpy(dtype=float)).all() and np.isfinite(OM.to_numpy(dtype=float)).all(), "Données météo manquantes"
import hashlib
DATA_HASHES = {os.path.basename(f):hashlib.sha256(open(f,"rb").read()).hexdigest() for f in (cache,om_cache)}
print("Empreintes SHA-256 :",DATA_HASHES)
# ---- cell 13 ----
def kc_std(doy): return np.where((doy >= 121) & (doy <= 304), 0.70, 0.65)
EFF, DOSE_MAX, D_TARGET = 0.9, 25.0, 20.0

def simulate_truth(wx, seed):
    r = np.random.default_rng(seed); n = len(wx); d_ = wx.index.dayofyear.values; yrs = wx.index.year.values
    p, et0, tmax = wx.p.values, wx.et0.values, wx.tmax.values
    fy = {y: 0.90 + 0.20*(y - yrs.min())/(yrs.max() - yrs.min()) + r.uniform(-.04, .04) for y in np.unique(yrs)}
    bump = np.exp(-((d_ - 200)/65.0)**2)
    kc = np.array([fy[y] for y in yrs])*(0.50 + 0.27*bump)
    et0_loc = et0*(1 + 0.03*r.normal(size=n))*np.where(tmax > 35, 1.08, 1.0)
    pe = np.where(p < 10, p, 10 + 0.6*(p - 10))
    TAW = 85.0; RAW = 0.5*TAW; trig = r.uniform(15, 30, n); skip = r.random(n) < 0.05
    dr = np.zeros(n); irr = np.zeros(n); d = 20.0
    for i in range(n):
        ks = 1.0 if d <= RAW else max(0.0, (TAW - d)/(TAW - RAW))
        d = min(max(d + ks*kc[i]*et0_loc[i] - pe[i], 0.0), TAW)
        if d > trig[i] and not skip[i] and pe[i] < 3:
            net = min(d, DOSE_MAX); irr[i] = net/EFF; d -= net
        dr[i] = d
    # sonde : bruit + pannes
    obs = np.maximum(dr + r.normal(0, 3, n), 0); ok = np.ones(n, bool); i = 0
    while i < n:
        if r.random() < 0.02: L = r.integers(1, 7); ok[i:i+L] = False; i += L
        else: i += 1
    ok[0] = True; age = np.zeros(n, int); last = obs[0]; probe = np.zeros(n)
    for i in range(n):
        if ok[i]: last = obs[i]; age[i] = 0
        else: age[i] = age[i-1] + 1
        probe[i] = last
    return pd.DataFrame(dict(dr_true=dr, irr_true=irr, probe_dr=probe, probe_age=age, net_need=kc*et0_loc - pe), index=wx.index)

truth = simulate_truth(wx, SEED + 1)
print(f"Irrigation annuelle de l'irrigant simulé : {truth.irr_true.resample('YE').sum().mean():.0f} mm/an | pannes sonde : {(truth.probe_age>0).mean()*100:.1f} % des jours")
# ---- cell 15 ----
TAW_S, RAW_S, TRIG_S = 110.0, 55.0, 28.0
def fao56_state(wx):
    d_ = wx.index.dayofyear.values; kc = kc_std(d_); p = wx.p.values; et0 = wx.et0.values
    pe = np.where(p > 5, 0.8*p, 0.0); d = 20.0; out = np.zeros(len(wx))
    for i in range(len(wx)):
        ks = 1.0 if d <= RAW_S else max(0.0, (TAW_S - d)/(TAW_S - RAW_S))
        d = min(max(d + ks*kc[i]*et0[i] - pe[i], 0.0), TAW_S)
        if d > TRIG_S: d -= min(d, DOSE_MAX)
        out[i] = d
    return out

def make_forecasts(wx, seed):
    r = np.random.default_rng(seed); n = len(wx); et0, p = wx.et0.values, wx.p.values; kc = kc_std(wx.index.dayofyear.values)
    FE, FP, KC = (np.full((n, HMAX), np.nan) for _ in range(3)); Y = np.full((n, HMAX), np.nan)
    net = truth.net_need.values
    for h in range(1, HMAX + 1):
        FE[:n-h, h-1] = et0[h:]; FP[:n-h, h-1] = p[h:]; KC[:n-h, h-1] = kc[h:]; Y[:n-h, h-1] = net[h:]
    nanmask = np.isnan(FE); lead = np.arange(1, HMAX + 1)
    FE = FE*(1 + r.normal(0, 1, (n, HMAX))*(0.04 + 0.012*lead))
    miss = r.random((n, HMAX)) < 0.15; false = r.random((n, HMAX)) < (0.05 + 0.005*lead)
    FP = np.where(FP > 0, np.where(miss, 0, FP*np.exp(r.normal(0, .5, (n, HMAX)))), np.where(false, r.gamma(1.5, 2.0, (n, HMAX)), 0))
    FE[nanmask] = np.nan; FP[nanmask] = np.nan
    cum = np.cumsum(Y, axis=1)                                   # besoin net cumulé réel sur h jours
    Ycum = np.maximum(0, truth.dr_true.values[:, None] + cum - D_TARGET)/EFF
    return np.maximum(FE, 0), FP, KC, Ycum

def fao56_projection(dr0, FE, FP, KC, d_target=D_TARGET):
    """Recommandation FAO-56 : Dr_FAO(t) + Σ(Kc_std·ET0_prév − Pe_prév) − 20 mm, divisé par l'efficience."""
    pe = np.where(FP > 5, 0.8*FP, 0.0); cum = np.cumsum(KC*FE - pe, axis=1)
    return np.maximum(0, dr0[:, None] + cum - d_target)/EFF

DR_BASE = fao56_state(wx)
FE, FP, KCF, Ycum = make_forecasts(wx, SEED + 2)
PROJ = fao56_projection(DR_BASE, FE, FP, KCF)
print("Baseline FAO-56 prête | exemple (7 jours, été) :", np.round(PROJ[wx.index.get_loc('2022-07-15'), 6], 1), "mm")
# ---- cell 17 ----
daily = pd.DataFrame(index=wx.index)
daily["doy_sin"] = np.sin(2*np.pi*wx.index.dayofyear/365.25); daily["doy_cos"] = np.cos(2*np.pi*wx.index.dayofyear/365.25)
for c in ["tmean", "tmax", "tmin", "rh", "u2", "rs", "p", "et0"]: daily[c] = wx[c]
for w in (3, 7, 14): daily[f"et0_m{w}"] = wx.et0.rolling(w).mean()
for w in (3, 7, 14, 30): daily[f"p_s{w}"] = wx.p.rolling(w).sum()
daily["tmax_m7"] = wx.tmax.rolling(7).mean()
dry = np.zeros(len(wx)); c = 0
for i, pv in enumerate(wx.p.values):
    c = 0 if pv > 5 else c + 1; dry[i] = c
daily["dry_days"] = dry
daily["probe_dr"] = truth.probe_dr; daily["probe_age"] = truth.probe_age
daily["fao_dr"] = DR_BASE
ERA_FEATS = []
if OM is not None:                                    # jeu n°2 : ERA5-Land, décalé de 5 jours (latence de disponibilité)
    for c in ("et0_om", "sm07", "sm728"):
        daily[c + "_lag5"] = OM[c].reindex(daily.index).shift(5); ERA_FEATS.append(c + "_lag5")

def build_dataset(H):
    X = daily.copy()
    X["fc_et0_sum"] = FE[:, :H].sum(1); X["fc_p_sum"] = FP[:, :H].sum(1)
    X["fc_et0_s3"] = FE[:, :3].sum(1); X["fc_p_s3"] = FP[:, :3].sum(1)
    X["fc_etc_std_sum"] = (KCF[:, :H]*FE[:, :H]).sum(1)
    pe_f = np.where(FP > 5, 0.8*FP, 0.0); cum_f = np.cumsum(KCF*FE - pe_f, axis=1)[:, H-1]       # besoin net FAO-56 sur H jours
    X["y"] = Ycum[:, H-1]; X["fao_H"] = PROJ[:, H-1]; X["pos"] = np.arange(len(X))
    X["fao_probe_H"] = np.maximum(0, daily.probe_dr.values + cum_f - D_TARGET)/EFF             # FAO-56 recalé par la sonde
    X = X.iloc[60:]; X = X[np.isfinite(X.drop(columns=[]).values).all(axis=1)]
    t = X.index; purge = pd.Timedelta(days=HMAX)
    X["split"] = np.select([t <= pd.Timestamp(TRAIN_END) - purge, (t > pd.Timestamp(TRAIN_END)) & (t <= pd.Timestamp(VAL_END) - purge),
                            t > pd.Timestamp(VAL_END)], ["train", "val", "test"], "purge")
    X["blocked"] = X.probe_age > 3; X["season"] = X.index.month.isin(range(4, 11)); X["month"] = X.index.month
    return X[X.split != "purge"]

BASE_FEATS = ["doy_sin", "doy_cos", "tmean", "tmax", "tmin", "rh", "u2", "rs", "p", "et0", "et0_m3", "et0_m7", "et0_m14",
              "p_s3", "p_s7", "p_s14", "p_s30", "tmax_m7", "dry_days"]
FC_FEATS = ["fc_et0_sum", "fc_p_sum", "fc_et0_s3", "fc_p_s3", "fc_etc_std_sum"]
PROBE_FEATS = ["probe_dr", "probe_age"]
ML_FEATS = BASE_FEATS + FC_FEATS + PROBE_FEATS + ERA_FEATS
HYB_FEATS = ML_FEATS + ["fao_dr", "fao_H", "fao_probe_H"]

DS = build_dataset(H_MAIN)
# Les lignes bloquées sont exclues de l'entraînement ET de l'évaluation, pour tous les modèles
n_block = DS.blocked.groupby(DS.split).mean().round(3).to_dict()
DS = DS[~DS.blocked]
tr, va, te = (DS[DS.split == s] for s in ("train", "val", "test"))
print("Lignes train/val/test :", len(tr), len(va), len(te), "| part bloquée (sonde périmée) :", n_block)
assert tr.index.max() < va.index.min() and va.index.max() < te.index.min()
assert (tr.index.max() + pd.Timedelta(days=HMAX)) < va.index.min() and (va.index.max() + pd.Timedelta(days=HMAX)) < te.index.min()
print("Contrôle anti-fuite OK : aucune cible de train/val ne recouvre la période suivante.")
print(f"Cible y_7 : moyenne train {tr.y.mean():.1f} mm | été (juin-août) {tr[tr.month.isin([6,7,8])].y.mean():.1f} mm | hiver {tr[tr.month.isin([12,1,2])].y.mean():.1f} mm")
# ---- cell 19 ----
fig, ax = plt.subplots(2, 2, figsize=(12, 7))
m = wx.groupby(wx.index.month)
ax[0, 0].bar(m.et0.sum().index, m.et0.sum().values/wx.index.year.nunique(), color="#d98c2b", label="ET0 (mm/mois)")
ax[0, 0].bar(m.p.sum().index, m.p.sum().values/wx.index.year.nunique(), color="#2b7bd9", alpha=.8, label="Pluie (mm/mois)")
ax[0, 0].set_title(f"Climatologie mensuelle ({WEATHER_SOURCE})"); ax[0, 0].legend(); ax[0, 0].set_xlabel("mois")
yy = "2021"
ax[0, 1].plot(truth.dr_true[yy], label="Déficit réel (simulé)", lw=1); ax[0, 1].plot(truth.probe_dr[yy], label="Sonde (bruit + pannes)", lw=.8)
ax[0, 1].plot(pd.Series(DR_BASE, wx.index)[yy], label="État FAO-56", lw=1); ax[0, 1].set_title(f"Déficit hydrique {yy} (mm)"); ax[0, 1].legend(fontsize=8)
ax[1, 0].hist(DS[DS.season].y, bins=40, color="#4a8f5a"); ax[1, 0].set_title("Distribution de la cible y₇ (avril-octobre)"); ax[1, 0].set_xlabel("mm sur 7 jours")
ax[1, 1].scatter(DS[DS.season].fao_H, DS[DS.season].y, s=4, alpha=.3); lim = [0, DS.y.max()]; ax[1, 1].plot(lim, lim, "k--", lw=1)
ax[1, 1].set_title("FAO-56 sans sonde vs vérité (avril-octobre)"); ax[1, 1].set_xlabel("FAO-56 (mm)"); ax[1, 1].set_ylabel("Vérité (mm)")
savefig("01_exploration")
# ---- cell 21 ----
def rmse(a, b): return float(np.sqrt(np.mean((np.asarray(a) - np.asarray(b))**2)))
def clipH(p, H=H_MAIN): return np.clip(p, 0, 9*H)

def metrics(df, pred, H=H_MAIN):
    y = df.y.values; e = pred - y; s = df.season.values; out = {}
    for tag, mk in (("", np.ones(len(y), bool)), ("_saison", s)):
        ee, yy_ = e[mk], y[mk]
        out[f"MAE{tag}"] = np.mean(np.abs(ee)); out[f"RMSE{tag}"] = np.sqrt(np.mean(ee**2))
        out[f"R2{tag}"] = 1 - np.sum(ee**2)/np.sum((yy_ - yy_.mean())**2)
    out["Biais_saison"] = e[s].mean(); out["Sous_irrig_%"] = 100*np.mean(pred[s] < y[s] - 1.5*H)
    out["Sur_irrig_mm"] = np.mean(np.maximum(e[s], 0)); return out

RES = {}   # nom -> dict(val, test, fit_s, tune_s, inf_ms)
def register(name, pv, pt, fit_s, tune_s, fn_pred, Xte, extra=None):
    t0 = time.perf_counter(); fn_pred(Xte); inf = (time.perf_counter() - t0)/len(Xte)*1000*1000
    RES[name] = dict(val=clipH(pv), test=clipH(pt), fit_s=fit_s, tune_s=tune_s, inf_ms_per_1000=inf, **(extra or {}))
    m = metrics(te, RES[name]["test"]); print(f"{name:42s} test RMSE saison = {m['RMSE_saison']:.2f} mm | MAE = {m['MAE_saison']:.2f} | R² = {m['R2_saison']:.3f}")

def random_search(make, space, Xa, ya, Xb, yb, n_iter, seed=SEED):
    best = (np.inf, None)
    for prm in ParameterSampler(space, n_iter, random_state=seed):
        mdl = make(**prm).fit(Xa, ya); s = rmse(yb, mdl.predict(Xb))
        if s < best[0]: best = (s, prm)
    return best
# ---- cell 23 ----
# Climatologie : moyenne de y par jour de l'année (±7 j) sur le train
doy_tr = tr.index.dayofyear.values
clim = np.array([tr.y.values[np.minimum(np.abs(doy_tr - d), 365 - np.abs(doy_tr - d)) <= 7].mean() for d in range(1, 367)])
f_clim = lambda df: clim[df.index.dayofyear.values - 1]
register("Climatologie naïve", f_clim(va), f_clim(te), 0.0, 0.0, f_clim, te)
f_fao0 = lambda df: df.fao_H.values
register("FAO-56 sans sonde (bilan seul)", f_fao0(va), f_fao0(te), 0.0, 0.0, f_fao0, te)
f_fao = lambda df: df.fao_probe_H.values
register("FAO-56 + sonde (recalage)", f_fao(va), f_fao(te), 0.0, 0.0, f_fao, te)
# ---- cell 25 ----
t0 = time.perf_counter()
sp = dict(max_depth=[4, 6, 8, 10, 14, None], min_samples_leaf=[1, 2, 3, 5, 10, 20], max_features=[0.2, 0.33, 0.6, 1.0])
mk_rf = lambda **p: RandomForestRegressor(n_estimators=200, n_jobs=-1, random_state=SEED, **p)
s_rf, p_rf = random_search(mk_rf, sp, tr[ML_FEATS], tr.y, va[ML_FEATS], va.y, 3 if QUICK else 15); tune = time.perf_counter() - t0
t0 = time.perf_counter(); rf = mk_rf(**p_rf).fit(tr[ML_FEATS], tr.y); fit = time.perf_counter() - t0
print("RF meilleurs hyperparamètres :", p_rf, f"| RMSE val = {s_rf:.2f}")
register("Random Forest", rf.predict(va[ML_FEATS]), rf.predict(te[ML_FEATS]), fit, tune, lambda d: rf.predict(d[ML_FEATS]), te)
# ---- cell 27 ----
GB_NAME = "XGBoost" if HAS_XGB else "HistGradientBoosting"
class GBM:
    def __init__(self, seed=SEED, **p): self.p = p; self.best_iter = None; self.curve = None; self.seed = seed
    def _new(self, n):
        if HAS_XGB:
            q = dict(self.p); q["min_child_weight"] = q.pop("min_leaf", 5); q["reg_lambda"] = q.pop("l2", 1.0)
            return xgb.XGBRegressor(n_estimators=n, tree_method="hist", subsample=0.8, colsample_bytree=0.8, random_state=self.seed, n_jobs=-1, **q)
        q = dict(self.p); q["min_samples_leaf"] = q.pop("min_leaf", 20); q["l2_regularization"] = q.pop("l2", 0.0)
        return HistGradientBoostingRegressor(max_iter=n, random_state=self.seed, **q)
    def _staged(self, m, X, ks):
        if HAS_XGB: return [m.predict(X, iteration_range=(0, k)) for k in ks]
        st = list(m.staged_predict(X)); return [st[k-1] for k in ks]
    def fit(self, X, y, Xv=None, yv=None, n_max=500):
        if Xv is None:                                   # refit direct avec n arbres déjà choisi
            self.m = self._new(self.best_iter).fit(X, y); return self
        m = self._new(n_max).fit(X, y); ks = list(range(10, n_max + 1, 10))
        tr_c = [rmse(y, p) for p in self._staged(m, X, ks)]; va_c = [rmse(yv, p) for p in self._staged(m, Xv, ks)]
        self.best_iter = ks[int(np.argmin(va_c))]; self.curve = (ks, tr_c, va_c); self.m = self._new(self.best_iter).fit(X, y); return self
    def predict(self, X): return self.m.predict(X)

def tune_gbm(Xa, ya, Xb, yb, n_iter=(4 if QUICK else 24)):
    sp = dict(max_depth=[2, 3, 4, 6, 8], learning_rate=[0.02, 0.04, 0.06, 0.1, 0.15], min_leaf=[5, 10, 20, 40], l2=[0.0, 1.0, 10.0])
    best = (np.inf, None, None)
    for prm in ParameterSampler(sp, n_iter, random_state=SEED):
        g = GBM(**prm).fit(Xa, ya, Xb, yb); s = rmse(yb, g.predict(Xb))
        if s < best[0]: best = (s, prm, g)
    return best

t0 = time.perf_counter(); s_gb, p_gb, gb = tune_gbm(tr[ML_FEATS], tr.y, va[ML_FEATS], va.y); tune = time.perf_counter() - t0
t0 = time.perf_counter(); gb2 = GBM(**p_gb); gb2.best_iter = gb.best_iter; gb2.fit(tr[ML_FEATS], tr.y); fit = time.perf_counter() - t0; gb2.curve = gb.curve
print(f"{GB_NAME} : {p_gb} | arbres = {gb.best_iter} | RMSE val = {s_gb:.2f}")
register(GB_NAME, gb2.predict(va[ML_FEATS]), gb2.predict(te[ML_FEATS]), fit, tune, lambda d: gb2.predict(d[ML_FEATS]), te)
# ---- cell 29 ----
t0 = time.perf_counter()
s_h, p_h, hy = tune_gbm(tr[HYB_FEATS], tr.y - tr.fao_probe_H, va[HYB_FEATS], va.y - va.fao_probe_H); tune = time.perf_counter() - t0
t0 = time.perf_counter(); hy2 = GBM(**p_h); hy2.best_iter = hy.best_iter; hy2.fit(tr[HYB_FEATS], tr.y - tr.fao_probe_H); fit = time.perf_counter() - t0; hy2.curve = hy.curve
f_hy = lambda d: d.fao_probe_H.values + hy2.predict(d[HYB_FEATS])
print(f"Hybride : {p_h} | arbres = {hy.best_iter}")
register("Hybride FAO-56 + boosting résiduel", f_hy(va), f_hy(te), fit, tune, f_hy, te)
# ---- cell 31 ----
HAS_CB = False
try:
    from catboost import CatBoostRegressor; HAS_CB = True
except Exception: pass
print("CatBoost disponible :", HAS_CB)
if HAS_CB:
    try:
        t0 = time.perf_counter(); best = (np.inf, None, None)
        for prm in ParameterSampler(dict(depth=[4, 6, 8], learning_rate=[0.03, 0.06, 0.1], l2_leaf_reg=[1, 3, 10]), 8, random_state=SEED):
            cb = CatBoostRegressor(iterations=600, random_seed=SEED, verbose=0, thread_count=-1, **prm).fit(tr[ML_FEATS], tr.y, eval_set=(va[ML_FEATS], va.y), use_best_model=True, early_stopping_rounds=40)
            sc = rmse(va.y, cb.predict(va[ML_FEATS]))
            if sc < best[0]: best = (sc, prm, cb)
        tune = time.perf_counter() - t0; cb = best[2]; print("CatBoost :", best[1])
        register("CatBoost", cb.predict(va[ML_FEATS]), cb.predict(te[ML_FEATS]), tune/8, tune, lambda d: cb.predict(d[ML_FEATS]), te)
    except Exception as e: print("CatBoost en échec :", type(e).__name__, e)
# ---- cell 33 ----
L = 14
SEQ_COLS = ["tmean", "et0", "p", "probe_dr", "doy_sin", "doy_cos"]; STAT_COLS = FC_FEATS + ["probe_age"]
S_all = daily[SEQ_COLS].values.astype(np.float32)
mu = daily.loc[:TRAIN_END, SEQ_COLS].mean().values.astype(np.float32); sd = daily.loc[:TRAIN_END, SEQ_COLS].std().values.astype(np.float32) + 1e-6
W = np.lib.stride_tricks.sliding_window_view((S_all - mu)/sd, L, axis=0).transpose(0, 2, 1)   # (n-L+1, L, F)
def seq_of(df): return W[df.pos.values - (L - 1)].astype(np.float32)
st_mu, st_sd = tr[STAT_COLS].mean().values, tr[STAT_COLS].std().values + 1e-6
def stat_of(df): return ((df[STAT_COLS].values - st_mu)/st_sd).astype(np.float32)
Ytr_sd = float(tr.y.std())

def run_mlp():
    t0 = time.perf_counter(); best = (np.inf, None, None)
    flat = lambda d: np.hstack([seq_of(d).reshape(len(d), -1), stat_of(d)])
    Xa, Xb, Xc = flat(tr), flat(va), flat(te)
    spm = dict(h=[(32,), (64,), (128,), (64, 32), (128, 64)], lr=[1e-3, 3e-3], alpha=[1e-4, 1e-3, 1e-2], act=["relu", "tanh"], bs=[64, 128, 256])
    for prm in ParameterSampler(spm, 2 if QUICK else 10, random_state=SEED):
        net = MLPRegressor(hidden_layer_sizes=prm["h"], learning_rate_init=prm["lr"], alpha=prm["alpha"], activation=prm["act"], batch_size=prm["bs"], random_state=SEED)
        bst, bad, tl, vl, snap = np.inf, 0, [], [], None
        for ep in range(80):
            net.partial_fit(Xa, tr.y.values/Ytr_sd)
            a = rmse(tr.y, net.predict(Xa)*Ytr_sd); b = rmse(va.y, net.predict(Xb)*Ytr_sd); tl.append(a); vl.append(b)
            if b < bst - 1e-3: bst, bad, snap = b, 0, copy.deepcopy(net)
            else:
                bad += 1
                if bad >= 10: break
        if bst < best[0]: best = (bst, prm, snap, (tl, vl))
    tune = time.perf_counter() - t0; net = best[2]
    return "MLP fenêtre 14 j (substitut LSTM/TCN)", net, flat, best[1], best[3], tune

NN_RESULTS = []
if HAS_TORCH:
    try:
        class Chomp(nn.Module):
            def __init__(s, c): super().__init__(); s.c = c
            def forward(s, x): return x[:, :, :-s.c] if s.c else x
        class LSTMReg(nn.Module):
            def __init__(s, nf, ns, hid):
                super().__init__(); s.l = nn.LSTM(nf, hid, batch_first=True); s.h = nn.Sequential(nn.Linear(hid + ns, 64), nn.ReLU(), nn.Linear(64, 1))
            def forward(s, xs, xt): _, (h, _) = s.l(xs); return s.h(torch.cat([h[-1], xt], 1)).squeeze(1)
        class TCNReg(nn.Module):
            def __init__(s, nf, ns, ch, k=3):
                super().__init__(); layers, cin = [], nf
                for d in (1, 2, 4):
                    pad = (k - 1)*d; layers += [nn.Conv1d(cin, ch, k, dilation=d, padding=pad), Chomp(pad), nn.ReLU()]; cin = ch
                s.net = nn.Sequential(*layers); s.h = nn.Sequential(nn.Linear(ch + ns, 64), nn.ReLU(), nn.Linear(64, 1))
            def forward(s, xs, xt): z = s.net(xs.transpose(1, 2))[:, :, -1]; return s.h(torch.cat([z, xt], 1)).squeeze(1)
        T = lambda a: torch.from_numpy(np.ascontiguousarray(a))
        A = {k: (T(seq_of(d)), T(stat_of(d))) for k, d in (("tr", tr), ("va", va), ("te", te))}
        ytr_t = T((tr.y.values/Ytr_sd).astype(np.float32))
        def pred_t(model, k):
            model.eval()
            with torch.no_grad(): return model(*A[k]).numpy()*Ytr_sd
        def run_torch(kind):
            t0 = time.perf_counter(); best = (np.inf, None, None, None)
            for width in (32, 64):
                for lr in (1e-3, 3e-3):
                    torch.manual_seed(SEED)
                    net = LSTMReg(len(SEQ_COLS), len(STAT_COLS), width) if kind == "LSTM" else TCNReg(len(SEQ_COLS), len(STAT_COLS), width)
                    opt = torch.optim.Adam(net.parameters(), lr=lr); bst, bad, tl, vl, snap = np.inf, 0, [], [], None
                    for ep in range(60):
                        net.train(); perm = torch.randperm(len(ytr_t))
                        for i in range(0, len(perm), 128):
                            b = perm[i:i+128]; opt.zero_grad(); loss = ((net(A["tr"][0][b], A["tr"][1][b]) - ytr_t[b])**2).mean(); loss.backward(); opt.step()
                        a = rmse(tr.y, pred_t(net, "tr")); v = rmse(va.y, pred_t(net, "va")); tl.append(a); vl.append(v)
                        if v < bst - 1e-3: bst, bad, snap = v, 0, copy.deepcopy(net)
                        else:
                            bad += 1
                            if bad >= 8: break
                    if bst < best[0]: best = (bst, dict(width=width, lr=lr), snap, (tl, vl))
            return kind, best, time.perf_counter() - t0
        for kind in ("LSTM", "TCN"):
            kd, best, tune = run_torch(kind); net = best[2]
            t0 = time.perf_counter(); torch.manual_seed(SEED)           # temps d'un entraînement complet ≈ tune/4
            fn = lambda d, net=net: net(T(seq_of(d)), T(stat_of(d))).detach().numpy()*Ytr_sd
            register(f"{kd} (PyTorch)", pred_t(net, "va"), pred_t(net, "te"), tune/4, tune, fn, te); NN_RESULTS.append((f"{kd} (PyTorch)", best[1], best[3]))
    except Exception as e:
        raise RuntimeError("Échec de l’entraînement PyTorch : aucun substitut autorisé") from e
if not HAS_TORCH:
    nm, net, flat, prm, curves, tune = run_mlp()
    fn = lambda d: net.predict(flat(d))*Ytr_sd
    register(nm, fn(va), fn(te), tune/4, tune, fn, te); NN_RESULTS.append((nm, prm, curves))
# ---- cell 35 ----
rows = []
for name, r in RES.items():
    m = metrics(te, r["test"]); rows.append({"Modèle": name, **{k: m[k] for k in ["MAE", "RMSE", "R2", "MAE_saison", "RMSE_saison", "R2_saison", "Biais_saison", "Sous_irrig_%", "Sur_irrig_mm"]},
        "Entraînement (s)": r["fit_s"], "Réglage (s)": r["tune_s"], "Latence (ms/1000 préd.)": r["inf_ms_per_1000"]})
TAB = pd.DataFrame(rows).set_index("Modèle"); TAB.round(3).to_csv(f"{OUT}/tableau_comparatif.csv")
pd.set_option("display.width", 250); pd.set_option("display.max_columns", 30)
TAB.round(2).sort_values("RMSE_saison")
# ---- cell 36 ----
fig, ax = plt.subplots(1, 3, figsize=(15, 4.2)); T_ = TAB.sort_values("RMSE_saison", ascending=False); cols = ["#c44e52" if n.startswith("FAO-56") else "#4c72b0" if "Hybride" not in n else "#55a868" for n in T_.index]
ax[0].barh(T_.index, T_.RMSE_saison, color=cols); ax[0].set_title("RMSE saison (mm / 7 j) ↓")
ax[1].barh(T_.index, T_["Sous_irrig_%"], color=cols); ax[1].set_title("Sous-irrigation risquée (%) ↓"); ax[1].set_yticklabels([])
ax[2].barh(T_.index, T_["Latence (ms/1000 préd.)"], color=cols); ax[2].set_xscale("symlog", linthresh=1); ax[2].set_title("Latence (ms / 1000 préd.) ↓"); ax[2].set_yticklabels([])
savefig("02_comparaison")
# ---- cell 38 ----
fig, ax = plt.subplots(1, 3, figsize=(15, 4))
for g, nm, c in ((gb2, GB_NAME, "#4c72b0"), (hy2, "Hybride (résidu)", "#55a868")):
    ks, a, b = g.curve; ax[0].plot(ks, a, "--", c=c, label=f"{nm} — train"); ax[0].plot(ks, b, c=c, label=f"{nm} — val")
    ax[0].axvline(g.best_iter, c=c, ls=":", lw=.8)
ax[0].set_title("Boosting : RMSE vs nombre d'arbres"); ax[0].set_xlabel("arbres"); ax[0].set_ylabel("RMSE (mm)"); ax[0].legend(fontsize=7)
for nm, prm, (a, b) in NN_RESULTS:
    ax[1].plot(a, "--", label=f"{nm[:12]} train"); ax[1].plot(b, label=f"{nm[:12]} val")
ax[1].set_title("Réseau temporel : RMSE vs époques"); ax[1].set_xlabel("époque"); ax[1].legend(fontsize=7)
fr = [0.2, 0.4, 0.6, 0.8, 1.0]; lc = []
for f_ in fr:
    sub = tr.iloc[-int(len(tr)*f_):]; mdl = mk_rf(**p_rf).fit(sub[ML_FEATS], sub.y); lc.append((rmse(sub.y, mdl.predict(sub[ML_FEATS])), rmse(va.y, mdl.predict(va[ML_FEATS]))))
ax[2].plot([f*len(tr) for f in fr], [a for a, b in lc], "--o", label="train"); ax[2].plot([f*len(tr) for f in fr], [b for a, b in lc], "-o", label="val")
ax[2].set_title("Random Forest : RMSE vs taille du train"); ax[2].set_xlabel("lignes d'entraînement"); ax[2].legend()
savefig("03_courbes_apprentissage")
# ---- cell 40 ----
order = TAB.sort_values("RMSE_saison").index.tolist(); show = [n for n in order if n != "Climatologie naïve"][:5]
fig, ax = plt.subplots(2, 3, figsize=(15, 8)); ax = ax.ravel(); ts = te[te.season]
for a, n in zip(ax[:5], show):
    p = pd.Series(RES[n]["test"], te.index)[te.season]; a.scatter(ts.y, p, s=5, alpha=.35); lim = [0, max(ts.y.max(), p.max())]; a.plot(lim, lim, "k--", lw=1)
    a.set_title(f"{n[:38]}\nRMSE={rmse(ts.y, p):.1f}"); a.set_xlabel("dose nécessaire (mm/7 j)"); a.set_ylabel("recommandée")
mo = {n: [np.mean(np.abs(pd.Series(RES[n]["test"], te.index)[te.month == m_] - te.y[te.month == m_])) for m_ in range(4, 11)] for n in show}
for n in show: ax[5].plot(range(4, 11), mo[n], "-o", label=n[:26], ms=3)
ax[5].set_title("MAE par mois (test, avril-octobre)"); ax[5].set_xlabel("mois"); ax[5].legend(fontsize=6)
savefig("04_erreurs")
best_name = TAB.RMSE_saison.drop("Climatologie naïve").idxmin(); print("Meilleur RMSE saison :", best_name)
err = pd.DataFrame({"y": te.y, "pred": RES[best_name]["test"]}); err["err"] = err.pred - err.y
print("\n5 plus fortes sous-estimations (risque agronomique) :"); print(err.nsmallest(5, "err").round(1))
print("\nErreur moyenne par année de test :", {y: round(float(np.sqrt((err.err[err.index.year == y][te.season[te.index.year == y]]**2).mean())), 2) for y in (2022, 2023, 2024)})
# ---- cell 42 ----
abl = {"Météo passée seule": BASE_FEATS, "+ prévisions": BASE_FEATS + FC_FEATS, "+ sonde (complet)": ML_FEATS, "complet sans prévisions": BASE_FEATS + PROBE_FEATS + ERA_FEATS}
if ERA_FEATS: abl["complet sans ERA5-Land (jeu n°2)"] = BASE_FEATS + FC_FEATS + PROBE_FEATS
AB = {}
for k, fs in abl.items():
    g = GBM(**p_gb); g.best_iter = gb.best_iter; g.fit(tr[fs], tr.y); AB[k] = rmse(te.y[te.season], clipH(g.predict(te[fs]))[te.season.values])
AB["Hybride (complet + FAO-56)"] = metrics(te, RES["Hybride FAO-56 + boosting résiduel"]["test"])["RMSE_saison"]
AB["FAO-56 + sonde (baseline)"] = metrics(te, RES["FAO-56 + sonde (recalage)"]["test"])["RMSE_saison"]
AB["FAO-56 sans sonde"] = metrics(te, RES["FAO-56 sans sonde (bilan seul)"]["test"])["RMSE_saison"]
print(pd.Series(AB).round(2).to_string()); plt.figure(figsize=(8, 3.5)); plt.barh(list(AB), list(AB.values()), color="#4c72b0"); plt.xlabel("RMSE saison (mm / 7 j)"); plt.title("Ablation"); savefig("05_ablation")
# ---- cell 44 ----
HT = []
for H in HORIZONS:
    D = build_dataset(H); D = D[~D.blocked]; a_, b_, c_ = (D[D.split == s] for s in ("train", "val", "test")); sub = c_[c_.season]
    out = {"FAO-56 sans sonde": rmse(sub.y, clipH(sub.fao_H.values, H)), "FAO-56 + sonde": rmse(sub.y, clipH(sub.fao_probe_H.values, H))}
    for nm, fs, resid in ((GB_NAME, ML_FEATS, False), ("Hybride", HYB_FEATS, True)):
        tgt = lambda d: d.y - (d.fao_probe_H if resid else 0)
        g = GBM(**(p_h if resid else p_gb)).fit(a_[fs], tgt(a_), b_[fs], tgt(b_))
        pr = g.predict(c_[fs]) + (c_.fao_probe_H.values if resid else 0); out[nm] = rmse(c_.y[c_.season], clipH(pr, H)[c_.season.values])
    rf_ = mk_rf(**p_rf).fit(a_[ML_FEATS], a_.y); out["Random Forest"] = rmse(c_.y[c_.season], clipH(rf_.predict(c_[ML_FEATS]), H)[c_.season.values])
    out["Écart-type de y"] = float(sub.y.std()); HT.append(pd.Series(out, name=f"H={H} j"))
HT = pd.DataFrame(HT).round(2); HT.to_csv(f"{OUT}/horizons.csv"); HT
# ---- cell 46 ----
rng = np.random.default_rng(SEED); ts = te[te.season]; blk = ((ts.index - ts.index[0]).days // 14).values; ub = np.unique(blk)
def boot_delta(a, b, nb=1000):
    ea = (pd.Series(RES[a]["test"], te.index)[te.season] - ts.y).values**2; eb = (pd.Series(RES[b]["test"], te.index)[te.season] - ts.y).values**2
    idx = {u: np.where(blk == u)[0] for u in ub}; d = []
    for _ in range(nb):
        s = np.concatenate([idx[u] for u in rng.choice(ub, len(ub))]); d.append(np.sqrt(ea[s].mean()) - np.sqrt(eb[s].mean()))
    return np.mean(d), np.percentile(d, 2.5), np.percentile(d, 97.5)
hy_n, rf_n, fao_n, fao0_n = "Hybride FAO-56 + boosting résiduel", "Random Forest", "FAO-56 + sonde (recalage)", "FAO-56 sans sonde (bilan seul)"
pairs = [(hy_n, fao_n), (GB_NAME, fao_n), (rf_n, fao_n), (hy_n, GB_NAME), (hy_n, rf_n), (GB_NAME, rf_n)] + [(hy_n, n) for n in RES if n not in (hy_n, rf_n, fao_n, GB_NAME, "Climatologie naïve")] + [(fao_n, fao0_n)]
BT = pd.DataFrame([dict(zip(["A", "B", "ΔRMSE", "IC95 bas", "IC95 haut"], [a, b, *boot_delta(a, b)])) for a, b in pairs]).round(2); BT["A significativement meilleur ?"] = BT["IC95 haut"] < 0; BT
# ---- cell 48 ----
CF = {}
for n in (hy_n, GB_NAME, rf_n):
    r_ = np.abs(RES[n]["val"] - va.y.values); q = np.quantile(r_, min(1, np.ceil((len(r_) + 1)*0.9)/len(r_)))
    lo, hi = np.clip(RES[n]["test"] - q, 0, None), RES[n]["test"] + q; cov = np.mean((te.y.values >= lo) & (te.y.values <= hi))
    s_ = te.season.values; CF[n] = dict(demi_largeur_mm=q, couverture_test=cov, couverture_saison=np.mean(((te.y.values >= lo) & (te.y.values <= hi))[s_]))
CF = pd.DataFrame(CF).T.round(3); print(CF)
n = hy_n; q = CF.loc[n, "demi_largeur_mm"]; w = te.loc["2023-05-01":"2023-09-30"]; p_ = pd.Series(RES[n]["test"], te.index)[w.index]
plt.figure(figsize=(11, 3.8)); plt.plot(w.y, "k", label="Dose nécessaire"); plt.plot(p_, c="#55a868", label="Hybride"); plt.plot(w.fao_probe_H, c="#c44e52", lw=.8, alpha=.8, label="FAO-56 + sonde")
plt.fill_between(w.index, np.clip(p_ - q, 0, None), p_ + q, color="#55a868", alpha=.2, label="Intervalle conforme 90 %"); plt.ylabel("mm / 7 j"); plt.legend(ncol=4, fontsize=8); plt.title("Saison 2023 — recommandations à 7 jours"); savefig("06_saison_2023")
# ---- cell 50 ----
def perm_imp(pred_fn, df, fs, n_rep=3):
    base = rmse(df.y, pred_fn(df)); out = {}
    for f in fs:
        sc = []
        for _ in range(n_rep):
            d2 = df.copy(); d2[f] = rng.permutation(d2[f].values); sc.append(rmse(df.y, pred_fn(d2)) - base)
        out[f] = np.mean(sc)
    return pd.Series(out).sort_values(ascending=False)
pi = perm_imp(lambda d: clipH(gb2.predict(d[ML_FEATS])), te[te.season], ML_FEATS); print(pi.head(10).round(2).to_string())
plt.figure(figsize=(7, 4)); pi.head(10)[::-1].plot.barh(color="#55a868"); plt.xlabel("Hausse de RMSE si la variable est permutée (mm)"); plt.title("Boosting : variables les plus utiles"); savefig("07_importance")
# ---- cell 52 ----
sel = TAB.drop("Climatologie naïve").copy()
sel["rang_RMSE"] = sel.RMSE_saison.rank(); sel["rang_risque"] = sel["Sous_irrig_%"].rank(); sel["rang_latence"] = sel["Latence (ms/1000 préd.)"].rank()
sel["score"] = 0.6*sel.rang_RMSE + 0.3*sel.rang_risque + 0.1*sel.rang_latence
print("Classement multicritère (60 % RMSE saison, 30 % sous-irrigation, 10 % latence) — plus bas = mieux :")
print(sel.sort_values("score")[["RMSE_saison", "Sous_irrig_%", "Latence (ms/1000 préd.)", "score"]].round(2))
print(f"\n=> Algorithme retenu : {sel.score.idxmin()}")
print(f"Gain RMSE vs FAO-56 + sonde : {100*(1 - TAB.loc[sel.score.idxmin(), 'RMSE_saison']/TAB.loc[fao_n, 'RMSE_saison']):.1f} % | vs FAO-56 sans sonde : {100*(1 - TAB.loc[sel.score.idxmin(), 'RMSE_saison']/TAB.loc[fao0_n, 'RMSE_saison']):.1f} %")
TAB.round(3).to_csv(f"{OUT}/tableau_comparatif.csv"); BT.to_csv(f"{OUT}/bootstrap.csv", index=False); CF.to_csv(f"{OUT}/conformal.csv")
pd.Series(AB).round(3).to_csv(f"{OUT}/ablation.csv"); pi.round(3).to_csv(f"{OUT}/importance.csv"); print("Fichiers exportés dans ./outputs")
# ---- cell 54 ----
import sys
from scipy import stats
import itertools, pickle, json, tracemalloc
try: import resource                      # absent sous Windows
except ImportError: resource = None
def rss_mb():
    """Mémoire résidente du processus (Mo), compatible Windows / Linux / macOS ; None si indisponible."""
    try:
        import psutil; return psutil.Process().memory_info().rss/1e6
    except Exception:
        if resource is None: return None
        return resource.getrusage(resource.RUSAGE_SELF).ru_maxrss/(1e6 if sys.platform == "darwin" else 1024)
RESULTS = {"meta": dict(weather_source=WEATHER_SOURCE, open_meteo=OM is not None, has_xgb=HAS_XGB, has_torch=HAS_TORCH, has_catboost=HAS_CB, seed=SEED)}

REGIONS = {"Haouz-Marrakech": dict(lat=31.63, lon=-8.00, elev=460.0, dT=0.0, rain=1.0, rh=0.0),
           "Béni Mellal":     dict(lat=32.34, lon=-6.36, elev=520.0, dT=1.0, rain=0.85, rh=-2.0),
           "Meknès":          dict(lat=33.89, lon=-5.55, elev=550.0, dT=-1.5, rain=1.6, rh=6.0)}
WX_COLS = ["tmean", "tmax", "tmin", "rh", "u2", "rs", "p"]

def get_weather(region="Haouz-Marrakech", seed=SEED):
    g = REGIONS[region]; real = False
    if WEATHER_SOURCE != "synthétique":
        try:
            df = wx[WX_COLS].copy() if region == "Haouz-Marrakech" else fetch_nasa_power(g["lat"], g["lon"], START, END)
            real = True
        except Exception as e: print(f"NASA POWER indisponible pour {region} ->", type(e).__name__)
    if not real:
        if REQUIRE_REAL: raise RuntimeError("Données réelles requises (OLV3_REQUIRE_REAL=1) mais indisponibles.")
        df = synth_weather(START, END, g["lat"], seed)
        for c in ("tmean", "tmax", "tmin"): df[c] = df[c] + g["dT"]
        df["p"] = df["p"]*g["rain"]; df["rh"] = (df["rh"] + g["rh"]).clip(15, 98)
    df["et0"] = et0_pm(df.tmean.values, df.tmax.values, df.tmin.values, df.rh.values, df.u2.values, df.rs.values, df.index.dayofyear.values, g["lat"], g["elev"])
    return df, real

# ---------- simulateur paramétré : dev = intensité des écarts avec le FAO-56 standard (0 = identique, 1 = référence) ----------
DEFAULT_CFG = dict(dev=1.0, TAW=None, kc_scale=1.0, adv=None, runoff=0.6, trig=None, skip=None, probe_noise=3.0, d_target=D_TARGET, fc_noise=1.0)
def resolve(cfg):
    c = {**DEFAULT_CFG, **(cfg or {})}; d = c["dev"]
    if c["TAW"] is None: c["TAW"] = TAW_S + d*(85.0 - TAW_S)
    if c["adv"] is None: c["adv"] = 0.08*d
    if c["trig"] is None: c["trig"] = (TRIG_S + d*(15 - TRIG_S), TRIG_S + d*(30 - TRIG_S))
    if c["skip"] is None: c["skip"] = 0.05*d
    return c

def make_probe(dr, r, noise=3.0, bias=0.0, scale=1.0, drift=0.0, spike_p=0.0, spike_mag=25.0, out_p=0.02, out_len=(1, 7), doy=None):
    n = len(dr); obs = np.maximum(dr + r.normal(0, noise, n), 0); ok = np.ones(n, bool); i = 0
    while i < n:
        if r.random() < out_p: L = r.integers(out_len[0], out_len[1]); ok[i:i+L] = False; i += L
        else: i += 1
    if scale != 1.0 or bias != 0.0 or drift != 0.0:
        obs = obs*scale + bias + (drift*doy if doy is not None else 0.0)
    if spike_p > 0:
        sp = r.random(n) < spike_p; obs = np.where(sp, obs + r.choice([-1, 1], n)*spike_mag, obs)
    obs = np.maximum(obs, 0); ok[0] = True; age = np.zeros(n, int); last = obs[0]; probe = np.zeros(n)
    for i in range(n):
        if ok[i]: last = obs[i]; age[i] = 0
        else: age[i] = age[i-1] + 1
        probe[i] = last
    return probe, age

def simulate_truth_p(wxx, seed, c):
    r = np.random.default_rng(seed); n = len(wxx); d_ = wxx.index.dayofyear.values; yrs = wxx.index.year.values; dev = c["dev"]
    p, et0, tmax = wxx.p.values, wxx.et0.values, wxx.tmax.values
    fy = {y: 0.90 + 0.20*(y - yrs.min())/(yrs.max() - yrs.min()) + r.uniform(-.04, .04) for y in np.unique(yrs)}
    bump = np.exp(-((d_ - 200)/65.0)**2)
    kc_ref = np.array([fy[y] for y in yrs])*(0.50 + 0.27*bump)*c["kc_scale"]
    kc = (1 - dev)*kc_std(d_) + dev*kc_ref
    et0_loc = et0*(1 + 0.03*dev*r.normal(size=n))*np.where(tmax > 35, 1 + c["adv"], 1.0)
    pe_std = np.where(p > 5, 0.8*p, 0.0); pe_ref = np.where(p < 10, p, 10 + c["runoff"]*(p - 10)); pe = (1 - dev)*pe_std + dev*pe_ref
    TAW = c["TAW"]; RAW = 0.5*TAW; trig = r.uniform(c["trig"][0], c["trig"][1], n); skip = r.random(n) < c["skip"]
    dr = np.zeros(n); irr = np.zeros(n); d = 20.0
    for i in range(n):
        ks = 1.0 if d <= RAW else max(0.0, (TAW - d)/(TAW - RAW))
        d = min(max(d + ks*kc[i]*et0_loc[i] - pe[i], 0.0), TAW)
        if d > trig[i] and not skip[i] and pe[i] < 3:
            net = min(d, DOSE_MAX); irr[i] = net/EFF; d -= net
        dr[i] = d
    probe, age = make_probe(dr, r, noise=c["probe_noise"])
    return pd.DataFrame(dict(dr_true=dr, irr_true=irr, probe_dr=probe, probe_age=age, net_need=kc*et0_loc - pe, kc_true=kc, et0_loc=et0_loc, pe_true=pe), index=wxx.index)

def make_forecasts_p(wxx, seed, truth_, noise=1.0, d_target=D_TARGET):
    r = np.random.default_rng(seed); n = len(wxx); et0, p = wxx.et0.values, wxx.p.values; kc = kc_std(wxx.index.dayofyear.values)
    FE_, FP_, KC_ = (np.full((n, HMAX), np.nan) for _ in range(3)); Y_ = np.full((n, HMAX), np.nan); net = truth_.net_need.values
    for h in range(1, HMAX + 1):
        FE_[:n-h, h-1] = et0[h:]; FP_[:n-h, h-1] = p[h:]; KC_[:n-h, h-1] = kc[h:]; Y_[:n-h, h-1] = net[h:]
    nanmask = np.isnan(FE_); lead = np.arange(1, HMAX + 1)
    FE_ = FE_*(1 + r.normal(0, 1, (n, HMAX))*(0.04 + 0.012*lead)*noise)
    miss = r.random((n, HMAX)) < min(0.95, 0.15*noise); false = r.random((n, HMAX)) < np.minimum(0.95, (0.05 + 0.005*lead)*noise)
    FP_ = np.where(FP_ > 0, np.where(miss, 0, FP_*np.exp(r.normal(0, .5*noise, (n, HMAX)))), np.where(false, r.gamma(1.5, 2.0, (n, HMAX)), 0))
    FE_[nanmask] = np.nan; FP_[nanmask] = np.nan
    cum = np.cumsum(Y_, axis=1); Yc = np.maximum(0, truth_.dr_true.values[:, None] + cum - d_target)/EFF
    return np.maximum(FE_, 0), FP_, KC_, Yc

def daily_features(wxx, truth_, DRB, OMx=None):
    d = pd.DataFrame(index=wxx.index)
    d["doy_sin"] = np.sin(2*np.pi*wxx.index.dayofyear/365.25); d["doy_cos"] = np.cos(2*np.pi*wxx.index.dayofyear/365.25)
    for c in ["tmean", "tmax", "tmin", "rh", "u2", "rs", "p", "et0"]: d[c] = wxx[c]
    for w in (3, 7, 14): d[f"et0_m{w}"] = wxx.et0.rolling(w).mean()
    for w in (3, 7, 14, 30): d[f"p_s{w}"] = wxx.p.rolling(w).sum()
    d["tmax_m7"] = wxx.tmax.rolling(7).mean(); dry = np.zeros(len(wxx)); c_ = 0
    for i, pv in enumerate(wxx.p.values): c_ = 0 if pv > 5 else c_ + 1; dry[i] = c_
    d["dry_days"] = dry; d["probe_dr"] = truth_.probe_dr; d["probe_age"] = truth_.probe_age; d["fao_dr"] = DRB
    if OMx is not None:
        for c in ("et0_om", "sm07", "sm728"): d[c + "_lag5"] = OMx[c].reindex(d.index).shift(5)
    return d

def make_world(region="Haouz-Marrakech", seed=SEED, cfg=None, wx_in=None, om_in=None, fc_noise=None):
    c = resolve(cfg)
    if fc_noise is not None: c["fc_noise"] = fc_noise
    if wx_in is None: wxx, real = get_weather(region, seed)
    else: wxx, real = wx_in, (WEATHER_SOURCE != "synthétique")
    tr_ = simulate_truth_p(wxx, seed + 1, c); DRB = fao56_state(wxx)
    FE_, FP_, KC_, Y_ = make_forecasts_p(wxx, seed + 2, tr_, c["fc_noise"], c["d_target"]); PR_ = fao56_projection(DRB, FE_, FP_, KC_, c["d_target"])
    dl = daily_features(wxx, tr_, DRB, om_in)
    ML = BASE_FEATS + FC_FEATS + PROBE_FEATS + [x for x in dl.columns if x.endswith("_lag5")]
    return dict(wx=wxx, truth=tr_, DRB=DRB, FE=FE_, FP=FP_, KC=KC_, Y=Y_, PROJ=PR_, cfg=c, real=real, seed=seed, region=region, daily=dl, ML=ML, HYB=ML + ["fao_dr", "fao_H", "fao_probe_H"])

def build_dataset_p(W, H, keep_blocked=False, FE_=None, FP_=None):
    FE_ = W["FE"] if FE_ is None else FE_; FP_ = W["FP"] if FP_ is None else FP_
    X = W["daily"].copy()
    X["fc_et0_sum"] = FE_[:, :H].sum(1); X["fc_p_sum"] = FP_[:, :H].sum(1); X["fc_et0_s3"] = FE_[:, :3].sum(1); X["fc_p_s3"] = FP_[:, :3].sum(1)
    X["fc_etc_std_sum"] = (W["KC"][:, :H]*FE_[:, :H]).sum(1)
    pe_f = np.where(FP_ > 5, 0.8*FP_, 0.0); cum_f = np.cumsum(W["KC"]*FE_ - pe_f, axis=1)[:, H-1]
    X["y"] = W["Y"][:, H-1]; X["pos"] = np.arange(len(X)); X["cum_f"] = cum_f
    dt = W["cfg"]["d_target"]
    X["fao_H"] = np.maximum(0, W["DRB"] + cum_f - dt)/EFF                                              # FAO-56 sans sonde (état simulé)
    X["fao_probe_H"] = np.maximum(0, W["daily"].probe_dr.values + cum_f - dt)/EFF
    X = X.iloc[60:]; X = X[np.isfinite(X.values).all(axis=1)]
    t = X.index; purge = pd.Timedelta(days=HMAX)
    X["split"] = np.select([t <= pd.Timestamp(TRAIN_END) - purge, (t > pd.Timestamp(TRAIN_END)) & (t <= pd.Timestamp(VAL_END) - purge), t > pd.Timestamp(VAL_END)], ["train", "val", "test"], "purge")
    X["blocked"] = X.probe_age > 3; X["season"] = X.index.month.isin(range(4, 11)); X["month"] = X.index.month
    X = X[X.split != "purge"]
    return X if keep_blocked else X[~X.blocked]

# ---------- suite de modèles à hyperparamètres fixés (réglés dans la partie I) ----------
MODELS = ["Climatologie", "FAO-56 sans sonde", "FAO-56 + sonde", "Random Forest", GB_NAME, "Hybride"]
def fit_suite(DSx, W, H=H_MAIN, rf_trees=100, seed=SEED, hp=None):
    hp = hp or {}; prf = hp.get("rf", p_rf); pgb = hp.get("gb", p_gb); phy = hp.get("hy", p_h)
    tr_ = DSx[DSx.split == "train"]; ML, HYB = W["ML"], W["HYB"]; S = dict(H=H, ML=ML, HYB=HYB)
    S["rf"] = RandomForestRegressor(n_estimators=rf_trees, n_jobs=-1, random_state=seed, **prf).fit(tr_[ML], tr_.y)
    S["gb"] = GBM(seed=seed, **pgb); S["gb"].best_iter = hp.get("gb_iter", gb.best_iter); S["gb"].fit(tr_[ML], tr_.y)
    S["hy"] = GBM(seed=seed, **phy); S["hy"].best_iter = hp.get("hy_iter", hy.best_iter); S["hy"].fit(tr_[HYB], tr_.y - tr_.fao_probe_H)
    dd = tr_.index.dayofyear.values
    S["clim"] = np.array([tr_.y.values[np.minimum(np.abs(dd - d), 365 - np.abs(dd - d)) <= 7].mean() for d in range(1, 367)])
    return S

def predict_suite(S, df):
    H = S["H"]
    P = {"Climatologie": S["clim"][df.index.dayofyear.values - 1], "FAO-56 sans sonde": df.fao_H.values, "FAO-56 + sonde": df.fao_probe_H.values,
         "Random Forest": S["rf"].predict(df[S["ML"]]), GB_NAME: S["gb"].predict(df[S["ML"]]), "Hybride": df.fao_probe_H.values + S["hy"].predict(df[S["HYB"]])}
    return {k: clipH(v, H) for k, v in P.items()}

def eval_suite(S, DSx, split="test"):
    d = DSx[DSx.split == split]; P = predict_suite(S, d)
    return pd.DataFrame({k: metrics(d, v, S["H"]) for k, v in P.items()}).T

# ---------- monde de référence = pipeline principal (contrôle de cohérence) ----------
W0 = make_world(seed=SEED, wx_in=wx.copy(), om_in=OM)
D0_all = build_dataset_p(W0, H_MAIN, keep_blocked=True); D0 = D0_all[~D0_all.blocked]
same = D0.shape[0] == DS.shape[0] and np.allclose(D0.y.values, DS.y.values) and np.allclose(D0.fao_probe_H.values, DS.fao_probe_H.values) and np.allclose(D0.fao_H.values, DS.fao_H.values)
print("Moteur de scénarios identique au pipeline principal (y, FAO-56, FAO-56 + sonde) :", same, "| lignes :", D0.shape)
assert same, "le moteur de scénarios diverge du pipeline principal"
S0 = fit_suite(D0, W0, rf_trees=200)
chk = eval_suite(S0, D0); print(chk[["RMSE_saison", "MAE_saison", "Sous_irrig_%"]].round(2).to_string())
# ---- cell 56 ----
vars_ = ["tmean", "tmax", "p", "et0", "rs", "rh", "y"]; rows = []
for v in vars_:
    base_s = D0[(D0.split == "train")][v] if v != "y" else D0[(D0.split == "train") & D0.season][v]
    for sp in ("train", "val", "test"):
        x = D0[D0.split == sp]; x = x[x.season][v] if v == "y" else x[v]
        ks = stats.ks_2samp(base_s.values, x.values) if sp != "train" else None
        rows.append(dict(variable=v + (" (saison)" if v == "y" else ""), ensemble=sp, moyenne=x.mean(), ecart_type=x.std(), p5=x.quantile(.05), p95=x.quantile(.95),
                         KS_vs_train=None if ks is None else ks.statistic, p_KS=None if ks is None else ks.pvalue))
DIST = pd.DataFrame(rows); RESULTS["distributions"] = DIST.round(3).to_dict("records")
fig, ax = plt.subplots(2, 3, figsize=(14, 7)); cols = {"train": "#4c72b0", "val": "#dd8452", "test": "#c44e52"}
for a, (v, lab) in zip(ax[0], (("tmax", "Tmax (°C)"), ("et0", "ET0 (mm/j)"), ("y", "Dose nécessaire y₇ (mm, avril-octobre)"))):
    for sp in cols:
        x = D0[D0.split == sp]; x = (x[x.season][v] if v == "y" else x[v]).sort_values().values
        a.plot(x, np.arange(1, len(x) + 1)/len(x), c=cols[sp], label=sp)
    a.set_xlabel(lab); a.set_ylabel("ECDF"); a.legend(); a.set_title(f"Distribution cumulée — {v}")
ann = pd.DataFrame({"ET0 annuelle (mm)": W0["wx"].et0.resample("YE").sum(), "Pluie annuelle (mm)": W0["wx"].p.resample("YE").sum(),
                    "y₇ moyen saison (mm)": D0[D0.season].y.resample("YE").mean()}).dropna(); ann.index = ann.index.year
for a, c in zip(ax[1], ann.columns):
    colr = ["#4c72b0" if y <= 2018 else "#dd8452" if y <= 2021 else "#c44e52" for y in ann.index]
    a.bar(ann.index, ann[c], color=colr); a.set_title(c + " (bleu : train, orange : val, rouge : test)"); a.set_xlabel("année")
savefig("08_distributions"); DIST.round(3)
# ---- cell 58 ----
audit = []; r_ = np.random.default_rng(7)
# T1 : les features à la date t ne dépendent que de l'information ≤ t
dates = W0["daily"].index[(W0["daily"].index > "2008-01-01") & (W0["daily"].index < "2024-06-01")]; maxdiff = 0.0
cols_chk = BASE_FEATS + PROBE_FEATS + ["fao_dr"]
for t in r_.choice(dates, 12, replace=False):
    t = pd.Timestamp(t); wsub = W0["wx"].loc[:t]; tsub = W0["truth"].loc[:t]
    dsub = daily_features(wsub, tsub, fao56_state(wsub)); maxdiff = max(maxdiff, float(np.abs(dsub.loc[t, cols_chk].values.astype(float) - W0["daily"].loc[t, cols_chk].values.astype(float)).max()))
audit.append(("T1 Features(t) = f(information ≤ t) : troncature de la série à t", f"écart max = {maxdiff:.2e}", maxdiff < 1e-9))
# T2 : les prévisions ne sont pas des oracles
true_et0 = W0["wx"].et0.values; errs = {h: float(np.nanstd((W0["FE"][:-h - 1, h-1] - true_et0[h:-1]))/np.nanmean(true_et0)) for h in (1, 7, 14)}
audit.append(("T2 Prévisions d'ET0 bruitées (erreur relative croissante avec l'échéance)", f"σ relative à 1/7/14 j = {errs[1]:.3f}/{errs[7]:.3f}/{errs[14]:.3f}", errs[1] > 0.01 and errs[14] > errs[1]))
# T3 : purge pour chaque horizon
ok3 = True; det3 = []
for H in HORIZONS:
    Dh = build_dataset_p(W0, H, keep_blocked=True); a, b, c3 = (Dh[Dh.split == s].index for s in ("train", "val", "test"))
    g1, g2 = (b.min() - a.max()).days, (c3.min() - b.max()).days; ok3 &= (g1 > HMAX and g2 > HMAX and (a.max() + pd.Timedelta(days=H)) < b.min() and (b.max() + pd.Timedelta(days=H)) < c3.min()); det3.append(f"H={H}: écarts {g1}/{g2} j")
audit.append(("T3 Purge aux frontières train/val/test (cible t+H hors période suivante)", " ; ".join(det3), ok3))
# T4 : la cible est bien recalculable à partir de la vérité future et de Dr(t)
bad = 0
for t in r_.choice(D0.index, 8, replace=False):
    i = W0["daily"].index.get_loc(pd.Timestamp(t)); y_ = max(0.0, W0["truth"].dr_true.values[i] + W0["truth"].net_need.values[i+1:i+1+H_MAIN].sum() - W0["cfg"]["d_target"])/EFF
    bad += abs(y_ - D0.loc[t, "y"]) > 1e-9
audit.append(("T4 Cible y₇(t) = max(0, Dr(t) + Σ besoins réels(t+1..t+7) − D*)/η recalculée sur 8 dates", f"{bad} écart(s)", bad == 0))
# T5 : normalisation du réseau calculée sur le train uniquement
ok5 = np.allclose(mu, daily.loc[:TRAIN_END, SEQ_COLS].mean().values.astype(np.float32)) and np.allclose(st_mu, tr[STAT_COLS].mean().values)
audit.append(("T5 Normalisations (réseau) ajustées sur l'entraînement uniquement", "moyennes recalculées sur train", bool(ok5)))
# T6 : décalage des variables ERA5-Land
if OM is not None and ERA_FEATS:
    ok6 = all(np.allclose(W0["daily"][c].dropna().values[:50], OM[c.replace("_lag5", "")].reindex(W0["daily"].index).shift(5).dropna().values[:50]) for c in ERA_FEATS)
    audit.append(("T6 Variables ERA5-Land décalées de 5 jours (latence de disponibilité)", "décalage vérifié", bool(ok6)))
else: audit.append(("T6 Variables ERA5-Land décalées de 5 jours", "non applicable (Open-Meteo non chargé)", True))
AUDIT = pd.DataFrame(audit, columns=["Contrôle", "Résultat", "Réussi"]); RESULTS["audit"] = AUDIT.to_dict("records")
assert AUDIT["Réussi"].all(), "un contrôle anti-fuite a échoué"; AUDIT
# ---- cell 60 ----
def walk_forward(W, DSx, years, H=H_MAIN, rf_trees=100):
    rows = []
    for y in years:
        cut = pd.Timestamp(f"{y}-01-01") - pd.Timedelta(days=HMAX)
        trn = DSx[DSx.index <= cut].copy(); tst = DSx[DSx.index.year == y].copy()
        if len(trn) < 1800 or len(tst) == 0: continue
        trn["split"] = "train"; tst["split"] = "test"; S = fit_suite(trn, W, H=H, rf_trees=rf_trees)
        for k, v in predict_suite(S, tst).items():
            m = metrics(tst, v, H); rows.append(dict(annee=y, modele=k, RMSE_saison=m["RMSE_saison"], MAE_saison=m["MAE_saison"], Biais_saison=m["Biais_saison"], Sous_irrig=m["Sous_irrig_%"]))
    return pd.DataFrame(rows)
t0 = time.perf_counter(); WF = walk_forward(W0, D0, range(2012, 2025)); print(f"walk-forward : {WF.annee.nunique()} campagnes en {time.perf_counter()-t0:.0f} s")
wf_sum = WF.groupby("modele")[["RMSE_saison", "MAE_saison", "Biais_saison", "Sous_irrig"]].agg(["mean", "std"]).round(2).reindex(MODELS)
piv = WF.pivot(index="annee", columns="modele", values="RMSE_saison")[MODELS]; wins = piv.drop(columns=["Climatologie"]).idxmin(axis=1).value_counts()
RESULTS["walk_forward"] = dict(summary={m: dict(rmse_mean=float(wf_sum.loc[m, ("RMSE_saison", "mean")]), rmse_std=float(wf_sum.loc[m, ("RMSE_saison", "std")]),
                               risk_mean=float(wf_sum.loc[m, ("Sous_irrig", "mean")]), bias_mean=float(wf_sum.loc[m, ("Biais_saison", "mean")])) for m in MODELS},
                               wins=wins.to_dict(), n_folds=int(WF.annee.nunique()), per_year=piv.round(2).to_dict("index"))
plt.figure(figsize=(11, 4)); [plt.plot(piv.index, piv[m], "-o", ms=3, label=m) for m in MODELS]; plt.xlabel("campagne testée"); plt.ylabel("RMSE saison (mm / 7 j)")
plt.title("Walk-forward : RMSE par campagne (entraînement = toutes les années précédentes)"); plt.legend(fontsize=7, ncol=3); savefig("09_walk_forward"); print("Campagnes gagnées :", wins.to_dict()); wf_sum
# ---- cell 62 ----
def win_feats(W, w):
    o = pd.DataFrame(index=W["wx"].index); x = W["wx"]
    o[f"et0_w{w}"] = x.et0.rolling(w).mean(); o[f"p_w{w}"] = x.p.rolling(w).sum(); o[f"tmax_w{w}"] = x.tmax.rolling(w).mean(); o[f"tmean_w{w}"] = x.tmean.rolling(w).mean(); o[f"rs_w{w}"] = x.rs.rolling(w).mean()
    return o
DAY = ["doy_sin", "doy_cos", "tmean", "tmax", "tmin", "rh", "u2", "rs", "p", "et0", "dry_days"]; ERAX = [c for c in W0["ML"] if c.endswith("_lag5")]
rows = []; Dw = D0.copy()
for w in (0, 7, 14, 21, 30):
    ex = []
    if w:
        wf_ = win_feats(W0, w); ex = list(wf_.columns); Dw = Dw.drop(columns=[c for c in ex if c in Dw.columns]).join(wf_)
    for nm, tgt_hy in (("Boosting", False), ("Hybride", True)):
        fs = DAY + ex + FC_FEATS + PROBE_FEATS + ERAX + (["fao_dr", "fao_H", "fao_probe_H"] if tgt_hy else [])
        trn, val, tst = (Dw[Dw.split == s] for s in ("train", "val", "test")); off = lambda d: d.fao_probe_H if tgt_hy else 0
        g = GBM(**(p_h if tgt_hy else p_gb)).fit(trn[fs], trn.y - off(trn), val[fs], val.y - off(val))
        pr = clipH(g.predict(tst[fs]) + (tst.fao_probe_H.values if tgt_hy else 0)); m = metrics(tst, pr)
        rows.append(dict(fenetre=("aucune" if w == 0 else f"{w} j"), modele=nm, RMSE_saison=m["RMSE_saison"], Sous_irrig=m["Sous_irrig_%"], arbres=g.best_iter))
for nm, tgt_hy in (("Boosting", False), ("Hybride", True)):                       # référence : multi-fenêtres
    fs = (W0["HYB"] if tgt_hy else W0["ML"]); trn, val, tst = (D0[D0.split == s] for s in ("train", "val", "test")); off = lambda d: d.fao_probe_H if tgt_hy else 0
    g = GBM(**(p_h if tgt_hy else p_gb)).fit(trn[fs], trn.y - off(trn), val[fs], val.y - off(val)); pr = clipH(g.predict(tst[fs]) + (tst.fao_probe_H.values if tgt_hy else 0)); m = metrics(tst, pr)
    rows.append(dict(fenetre="multi 3/7/14/30", modele=nm, RMSE_saison=m["RMSE_saison"], Sous_irrig=m["Sous_irrig_%"], arbres=g.best_iter))
WIN_TREE = pd.DataFrame(rows)

def mlp_L(L, hidden=(64,), lr=1e-3, alpha=1e-3, bs=128, max_ep=60):
    Wn = np.lib.stride_tricks.sliding_window_view((S_all - mu)/sd, L, axis=0).transpose(0, 2, 1)
    f = lambda d: np.hstack([Wn[d.pos.values - (L - 1)].reshape(len(d), -1), stat_of(d)]).astype(np.float32)
    ok_ = lambda d: d[d.pos.values >= L - 1]; a, b, c = ok_(tr), ok_(va), ok_(te); Xa, Xb, Xc = f(a), f(b), f(c)
    net = MLPRegressor(hidden_layer_sizes=hidden, learning_rate_init=lr, alpha=alpha, batch_size=bs, random_state=SEED); best, bad, snap, ep_best = np.inf, 0, None, 0
    for ep in range(max_ep):
        net.partial_fit(Xa, a.y.values/Ytr_sd); v = rmse(b.y, net.predict(Xb)*Ytr_sd)
        if v < best - 1e-3: best, bad, snap, ep_best = v, 0, copy.deepcopy(net), ep
        else:
            bad += 1
            if bad >= 8: break
    return metrics(c, clipH(snap.predict(Xc)*Ytr_sd)), ep_best
rows = []
for L_ in (7, 14, 21, 30):
    m, ep = mlp_L(L_); rows.append(dict(fenetre=f"{L_} j", modele="MLP", RMSE_saison=m["RMSE_saison"], Sous_irrig=m["Sous_irrig_%"], arbres=ep))
WIN_MLP = pd.DataFrame(rows).rename(columns={"arbres": "époque_opt"}); RESULTS["windows"] = dict(trees=WIN_TREE.round(3).to_dict("records"), mlp=WIN_MLP.round(3).to_dict("records"))
print(WIN_TREE.round(2).to_string(index=False)); print(WIN_MLP.round(2).to_string(index=False))
# ---- cell 64 ----
SEEDS = [42, 43, 44, 45, 46]; rows = []
for sd_ in SEEDS:
    real_ = WEATHER_SOURCE != "synthétique"
    Ws = W0 if sd_ == SEED else make_world(seed=sd_, wx_in=(wx.copy() if real_ else None), om_in=(OM if real_ else None))
    Ds = build_dataset_p(Ws, H_MAIN); Ss = fit_suite(Ds, Ws, rf_trees=100, seed=sd_); ev = eval_suite(Ss, Ds)
    for k in MODELS: rows.append(dict(graine=sd_, modele=k, RMSE_saison=ev.loc[k, "RMSE_saison"], MAE_saison=ev.loc[k, "MAE_saison"], R2_saison=ev.loc[k, "R2_saison"], Sous_irrig=ev.loc[k, "Sous_irrig_%"], Biais=ev.loc[k, "Biais_saison"]))
SD = pd.DataFrame(rows); agg = SD.groupby("modele")[["RMSE_saison", "MAE_saison", "R2_saison", "Sous_irrig", "Biais"]].agg(["mean", "std"]).reindex(MODELS)
pv = SD.pivot(index="graine", columns="modele", values="RMSE_saison")[MODELS]; best_cnt = pv.drop(columns=["Climatologie"]).idxmin(axis=1).value_counts().to_dict()
dh = (pv["Hybride"] - pv[GB_NAME]).values; dh_f = (pv["Hybride"] - pv["FAO-56 + sonde"]).values
RESULTS["seeds"] = dict(seeds=SEEDS, summary={m: {c: [float(agg.loc[m, (c, "mean")]), float(agg.loc[m, (c, "std")])] for c in ["RMSE_saison", "MAE_saison", "R2_saison", "Sous_irrig", "Biais"]} for m in MODELS},
                        wins=best_cnt, delta_hybrid_vs_gb=[float(x) for x in dh], delta_hybrid_vs_fao_probe=[float(x) for x in dh_f], per_seed=pv.round(3).to_dict("index"))
print("RMSE saison (moyenne ± écart-type, 5 graines) :"); print(pd.DataFrame({m: f"{agg.loc[m, ('RMSE_saison', 'mean')]:.2f} ± {agg.loc[m, ('RMSE_saison', 'std')]:.2f}" for m in MODELS}, index=["RMSE"]).T.to_string())
print("Victoires :", best_cnt, "| Δ hybride − boosting par graine :", np.round(dh, 2), "| Δ hybride − FAO+sonde :", np.round(dh_f, 2))
# sensibilité à la longueur des blocs (partie I : RES[...]['test'])
tsn = te[te.season]; yv = tsn.y.values; msk = te.season.values; rg = np.random.default_rng(SEED)
def boot_L(a, b, L, nb=800):
    ea = (RES[a]["test"][msk] - yv)**2; eb = (RES[b]["test"][msk] - yv)**2; blk = ((tsn.index - tsn.index[0]).days // L).values; ub = np.unique(blk); idx = {u: np.where(blk == u)[0] for u in ub}; d = []
    for _ in range(nb):
        s_ = np.concatenate([idx[u] for u in rg.choice(ub, len(ub))]); d.append(np.sqrt(ea[s_].mean()) - np.sqrt(eb[s_].mean()))
    return float(np.mean(d)), float(np.percentile(d, 2.5)), float(np.percentile(d, 97.5))
hy_n, fao_n, rf_n = "Hybride FAO-56 + boosting résiduel", "FAO-56 + sonde (recalage)", "Random Forest"
rows = []
for a, b in ((hy_n, fao_n), (hy_n, GB_NAME), (hy_n, rf_n), (GB_NAME, rf_n)):
    for L_ in (1, 7, 14, 28, 56): m_, lo, hi = boot_L(a, b, L_); rows.append(dict(A=a[:22], B=b[:22], bloc_jours=L_, delta=m_, ic_bas=lo, ic_haut=hi, signif=(hi < 0 or lo > 0)))
BL = pd.DataFrame(rows); RESULTS["bootstrap_blocks"] = BL.round(3).to_dict("records"); BL.round(2)
# ---- cell 66 ----
SCEN = [("Référence (dev=1)", "Haouz-Marrakech", {})] + [(f"dev={d}", "Haouz-Marrakech", dict(dev=d)) for d in (0.0, 0.5, 1.5)] + [
    ("TAW=60 mm", "Haouz-Marrakech", dict(TAW=60.0)), ("TAW=120 mm", "Haouz-Marrakech", dict(TAW=120.0)),
    ("Kc×0,85", "Haouz-Marrakech", dict(kc_scale=0.85)), ("Kc×1,15", "Haouz-Marrakech", dict(kc_scale=1.15)),
    ("Ruissellement 0,3", "Haouz-Marrakech", dict(runoff=0.3)), ("Ruissellement 0,9", "Haouz-Marrakech", dict(runoff=0.9)),
    ("Seuil irrigant 10-20", "Haouz-Marrakech", dict(trig=(10, 20))), ("Seuil irrigant 25-40", "Haouz-Marrakech", dict(trig=(25, 40))),
    ("D* = 10 mm", "Haouz-Marrakech", dict(d_target=10.0)), ("D* = 30 mm", "Haouz-Marrakech", dict(d_target=30.0)),
    ("Bruit sonde 1,5 mm", "Haouz-Marrakech", dict(probe_noise=1.5)), ("Bruit sonde 6 mm", "Haouz-Marrakech", dict(probe_noise=6.0)),
    ("Prévisions ×0,5", "Haouz-Marrakech", dict(fc_noise=0.5)), ("Prévisions ×2", "Haouz-Marrakech", dict(fc_noise=2.0)),
    ("Région Béni Mellal", "Béni Mellal", {}), ("Région Meknès", "Meknès", {})]
rows = []; t0 = time.perf_counter()
for nm, reg, cfg in SCEN:
    Wsc = W0 if (nm.startswith("Référence")) else make_world(region=reg, seed=SEED, cfg=cfg, wx_in=(wx.copy() if (reg == "Haouz-Marrakech" and WEATHER_SOURCE != "synthétique") else None), om_in=OM if (reg == "Haouz-Marrakech" and WEATHER_SOURCE != "synthétique") else None)
    Dsc = build_dataset_p(Wsc, H_MAIN); Ssc = fit_suite(Dsc, Wsc, rf_trees=60); ev = eval_suite(Ssc, Dsc)
    for k in MODELS: rows.append(dict(scenario=nm, modele=k, RMSE_saison=ev.loc[k, "RMSE_saison"], Sous_irrig=ev.loc[k, "Sous_irrig_%"], Biais=ev.loc[k, "Biais_saison"], reel=bool(Wsc["real"])))
print(f"{len(SCEN)} scénarios en {time.perf_counter()-t0:.0f} s")
SC = pd.DataFrame(rows); M = SC.pivot(index="scenario", columns="modele", values="RMSE_saison")[MODELS].reindex([s[0] for s in SCEN])
cand = [m for m in MODELS if m != "Climatologie"]; rk = M[cand].rank(axis=1); ref_rank = rk.loc["Référence (dev=1)"]
tau = {s: float(stats.kendalltau(rk.loc[s], ref_rank).statistic) for s in rk.index}
best_by = M[cand].idxmin(axis=1); gain_fao = 100*(1 - M["Hybride"]/M["FAO-56 + sonde"]); gain_gb = 100*(1 - M["Hybride"]/M[GB_NAME])
SCT = M.round(2).assign(meilleur=best_by, gain_vs_FAOsonde_pct=gain_fao.round(1), gain_vs_boosting_pct=gain_gb.round(1), tau_vs_ref=pd.Series(tau).round(2))
RESULTS["scenarios"] = dict(table=SCT.reset_index().to_dict("records"), n_best_hybrid=int((best_by == "Hybride").sum()), n=int(len(best_by)), tau_min=float(min(tau.values())), real=bool(SC.reel.any()))
fig, ax = plt.subplots(1, 2, figsize=(13, 4)); dv = M.loc[["dev=0.0", "dev=0.5", "Référence (dev=1)", "dev=1.5"]]; xs = [0, .5, 1, 1.5]
for m in cand: ax[0].plot(xs, dv[m].values, "-o", label=m)
ax[0].set_xlabel("intensité des écarts avec le FAO-56 standard (dev)"); ax[0].set_ylabel("RMSE saison (mm / 7 j)"); ax[0].set_title("L'avantage de l'hybride dépend-il des écarts imposés ?"); ax[0].legend(fontsize=7)
ax[1].barh(gain_fao.index[::-1], gain_fao.values[::-1], color="#55a868"); ax[1].set_xlabel("gain RMSE de l'hybride vs FAO-56 + sonde (%)"); ax[1].set_title("Gain de l'hybride selon le scénario"); ax[1].axvline(0, c="k", lw=.8)
savefig("10_scenarios"); print(f"Hybride meilleur dans {int((best_by=='Hybride').sum())}/{len(best_by)} scénarios ; tau de Kendall minimal vs référence = {min(tau.values()):.2f}"); SCT
# ---- cell 68 ----
tr0, va0, te0 = (D0[D0.split == s] for s in ("train", "val", "test")); NOS = BASE_FEATS + FC_FEATS + ERAX; PHYS = ["fao_dr", "fao_H", "fao_probe_H"]
def fit_eval(fs, base_col=None, params=None):
    off = (lambda d: d[base_col]) if base_col else (lambda d: 0)
    g = GBM(**(params or (p_h if base_col else p_gb))).fit(tr0[fs], tr0.y - off(tr0), va0[fs], va0.y - off(va0))
    return metrics(te0, clipH(g.predict(te0[fs]) + (te0[base_col].values if base_col else 0)))
abl_rows = [("B : FAO-56 sans sonde", "B", metrics(te0, clipH(te0.fao_H.values))), ("B+S : FAO-56 + sonde", "B+S", metrics(te0, clipH(te0.fao_probe_H.values))),
            ("Météo passée seule (ML direct)", "—", fit_eval(BASE_FEATS + ERAX)), ("P : météo + prévisions, sans sonde (ML direct)", "P", fit_eval(NOS)),
            ("S : météo + sonde, sans prévisions (ML direct)", "S", fit_eval(BASE_FEATS + PROBE_FEATS + ERAX)), ("S+P : ML direct complet (sans bilan FAO)", "S+P", fit_eval(ML_FEATS)),
            ("B+R : hybride sans sonde (base FAO sans sonde)", "B+P+R", fit_eval(NOS + ["fao_dr", "fao_H"], "fao_H")),
            ("B+S+R : hybride sans variables de prévision*", "B+S+R", fit_eval(BASE_FEATS + PROBE_FEATS + ERAX + PHYS, "fao_probe_H")),
            ("B+S+R : hybride sans variables de sonde*", "B+S+R", fit_eval(NOS + PHYS, "fao_probe_H")),
            ("B+S+P+R : hybride complet", "B+S+P+R", fit_eval(HYB_FEATS, "fao_probe_H"))]
ABL = pd.DataFrame([dict(configuration=a, composantes=b, RMSE_saison=m["RMSE_saison"], MAE_saison=m["MAE_saison"], Sous_irrig=m["Sous_irrig_%"], Biais=m["Biais_saison"]) for a, b, m in abl_rows])
RESULTS["ablation_components"] = ABL.round(3).to_dict("records"); print("* la base FAO-56 + sonde contient déjà les prévisions (et la sonde) ; seules les variables d'entrée du correcteur sont retirées.")
plt.figure(figsize=(9, 4)); plt.barh(ABL.configuration[::-1], ABL.RMSE_saison[::-1], color=["#55a868" if "complet" in c else "#c44e52" if c.startswith("B") and "R" not in c.split(":")[0] else "#4c72b0" for c in ABL.configuration[::-1]])
plt.xlabel("RMSE saison (mm / 7 j)"); plt.title("Ablation par composante"); savefig("11_ablation_composantes"); ABL.round(2)
# ---- cell 70 ----
def shapley_sampling(predict, Xi, Xbg, n_perm=30, seed=0):
    rg_ = np.random.default_rng(seed); n, p = Xi.shape; phi = np.zeros((n, p))
    for _ in range(n_perm):
        perm = rg_.permutation(p); cur = Xbg[rg_.integers(0, len(Xbg), n)].copy(); prev = predict(cur)
        for j in perm: cur[:, j] = Xi[:, j]; new = predict(cur); phi[:, j] += new - prev; prev = new
    return phi/n_perm
rs_ = np.random.default_rng(3); inst = te0[te0.season].sample(200, random_state=3); bgd = tr0.sample(200, random_state=4)
def shap_for(model, feats, add_base=False):
    f = lambda A: model.predict(pd.DataFrame(A, columns=feats)); phi = shapley_sampling(f, inst[feats].values, bgd[feats].values)
    return pd.DataFrame(phi, columns=feats, index=inst.index)
PHI_gb = shap_for(S0["gb"], W0["ML"]); PHI_hy = shap_for(S0["hy"], W0["HYB"])
imp = pd.DataFrame({"boosting direct": PHI_gb.abs().mean(), "correcteur de l'hybride": PHI_hy.abs().mean()}).fillna(0)
RESULTS["shapley"] = dict(gb=PHI_gb.abs().mean().sort_values(ascending=False).head(10).round(3).to_dict(), hy=PHI_hy.abs().mean().sort_values(ascending=False).head(10).round(3).to_dict(),
                          gb_additivity_err=float(np.abs(PHI_gb.sum(1).values - (S0["gb"].predict(inst[W0["ML"]]) - np.mean(S0["gb"].predict(bgd[W0["ML"]])))).mean()))
fig, ax = plt.subplots(1, 3, figsize=(15, 4.3))
for a, (c, t) in zip(ax[:2], (("boosting direct", "Boosting direct"), ("correcteur de l'hybride", "Correcteur de l'hybride (résidu)"))):
    s_ = imp[c].sort_values().tail(10); a.barh(s_.index, s_.values, color="#4c72b0"); a.set_title(f"|Shapley| moyen — {t}"); a.set_xlabel("mm de dose / 7 j")
top = PHI_gb.abs().mean().sort_values(ascending=False).index[:3]
for f_, c_ in zip(top, ("#c44e52", "#55a868", "#dd8452")): ax[2].scatter(inst[f_], PHI_gb[f_], s=9, alpha=.6, c=c_, label=f_)
ax[2].axhline(0, c="k", lw=.7); ax[2].set_xlabel("valeur de la variable (unités propres)"); ax[2].set_ylabel("contribution Shapley (mm)"); ax[2].set_title("Dépendance : trois variables dominantes"); ax[2].legend(fontsize=8)
savefig("12_shapley"); print("Erreur moyenne d'additivité (boosting direct) :", round(RESULTS["shapley"]["gb_additivity_err"], 2), "mm"); imp.sort_values("boosting direct", ascending=False).head(10).round(2)
# ---- cell 72 ----
D0_trn_all = D0_all[D0_all.split == "train"].copy()
S_stale = fit_suite(D0_all, W0, rf_trees=60)                                   # entraîné aussi sur les lignes à mesure périmée
HNO = NOS + ["fao_dr", "fao_H"]; hy_nos = GBM(**p_h); hy_nos.best_iter = hy.best_iter; hy_nos.fit(tr0[HNO], tr0.y - tr0.fao_H)
gb_nos = GBM(**p_gb); gb_nos.best_iter = gb.best_iter; gb_nos.fit(tr0[NOS], tr0.y)
te_all = D0_all[D0_all.split == "test"].copy()
def perturbed(kind, seed=11):
    r = np.random.default_rng(seed); dr_ = W0["truth"].dr_true.values; doy_ = W0["wx"].index.dayofyear.values; kw = dict(doy=doy_)
    cfgp = {"nominal": {}, "bruit ×2": dict(noise=6.0), "biais +8 mm": dict(bias=8.0), "biais −8 mm": dict(bias=-8.0), "dérive +0,03 mm/j": dict(drift=0.03),
            "gain ×1,3": dict(scale=1.3), "aberrantes 3 % (±30 mm)": dict(spike_p=0.03, spike_mag=30.0), "pertes fréquentes": dict(out_p=0.06),
            "pannes prolongées 10-30 j": dict(out_p=0.01, out_len=(10, 30))}
    if kind == "sonde absente": return np.full(len(dr_), np.nan), np.full(len(dr_), 99)
    return make_probe(dr_, r, **{**cfgp[kind], **kw})
def apply_probe(df, probe, age):
    d = df.copy(); i = d.pos.values; d["probe_dr"] = probe[i]; d["probe_age"] = age[i]
    d["fao_probe_H"] = np.maximum(0, d.probe_dr.fillna(0) + d.cum_f - W0["cfg"]["d_target"])/EFF; return d
def strategies(d):
    ok = (d.probe_age <= 3).values; has = d.probe_dr.notna().values; d0 = d.fillna(0); n = len(d); nan = np.full(n, np.nan); out = {}
    hy_a = np.where(has, clipH(d0.fao_probe_H.values + S0["hy"].predict(d0[W0["HYB"]])), nan)
    hy_b = np.where(has, clipH(d0.fao_probe_H.values + S_stale["hy"].predict(d0[W0["HYB"]])), nan)
    nos = clipH(d.fao_H.values + hy_nos.predict(d[HNO])); one = np.ones(n, bool)
    out["FAO-56 + sonde (sans protection)"] = (np.where(has, clipH(d0.fao_probe_H.values), nan), one)
    out["FAO-56 sans sonde"] = (clipH(d.fao_H.values), one)
    out["A blocage > 3 j"] = (hy_a, ok)
    out["B âge en entrée, pas de blocage"] = (hy_b, one)
    out["C repli FAO-56 sans sonde"] = (np.where(ok, hy_a, clipH(d.fao_H.values)), one)
    out["D repli hybride sans sonde"] = (np.where(ok, hy_a, nos), one)
    return out
rows = []; kinds = ["nominal", "bruit ×2", "biais +8 mm", "biais −8 mm", "dérive +0,03 mm/j", "gain ×1,3", "aberrantes 3 % (±30 mm)", "pertes fréquentes", "pannes prolongées 10-30 j", "sonde absente"]
for k in kinds:
    pr, ag = perturbed(k); d = apply_probe(te_all, pr, ag); ses = d.season.values
    for nm, (pred, served) in strategies(d).items():
        mk = served & ses & np.isfinite(pred)
        if mk.sum() < 50: rows.append(dict(defaut=k, strategie=nm, RMSE_saison=np.nan, Biais=np.nan, Sous_irrig=np.nan, service_pct=100*np.mean(served & np.isfinite(pred)))); continue
        e = pred[mk] - d.y.values[mk]; rows.append(dict(defaut=k, strategie=nm, RMSE_saison=float(np.sqrt(np.mean(e**2))), Biais=float(e.mean()), Sous_irrig=float(100*np.mean(pred[mk] < d.y.values[mk] - 1.5*H_MAIN)), service_pct=float(100*(served & np.isfinite(pred))[ses].mean())))
ROB = pd.DataFrame(rows); RESULTS["robustesse_sonde"] = ROB.round(3).to_dict("records")
piv = ROB.pivot(index="defaut", columns="strategie", values="RMSE_saison").reindex(kinds); print(piv.round(2).to_string())
fig, ax = plt.subplots(figsize=(11, 4.3)); cols_ = ["FAO-56 + sonde (sans protection)", "FAO-56 sans sonde", "A blocage > 3 j", "B âge en entrée, pas de blocage", "C repli FAO-56 sans sonde", "D repli hybride sans sonde"]
w_ = .13
for i, c in enumerate(cols_): ax.bar(np.arange(len(kinds)) + i*w_, piv[c].values, w_, label=c)
ax.set_xticks(np.arange(len(kinds)) + 2.5*w_); ax.set_xticklabels(kinds, rotation=25, ha="right", fontsize=8); ax.set_ylabel("RMSE saison (mm / 7 j)"); ax.legend(fontsize=7, ncol=2); ax.set_title("Robustesse aux défauts de la sonde (test)")
savefig("13_robustesse_sonde")
# Mode dégradé : marge de sécurité unilatérale calibrée sur la validation
va_pred_nos = clipH(va0.fao_H.values + hy_nos.predict(va0[HNO])); q90 = float(np.quantile(va0.y.values - va_pred_nos, 0.90)); te_pred_nos = clipH(te0.fao_H.values + hy_nos.predict(te0[HNO]))
m0 = metrics(te0, te_pred_nos); m1 = metrics(te0, clipH(te_pred_nos + q90)); mf = metrics(te0, clipH(te0.fao_H.values))
RESULTS["mode_degrade"] = dict(q90=q90, hybride_sans_sonde=m0, hybride_sans_sonde_marge=m1, fao_sans_sonde=mf)
print(f"Mode dégradé : FAO-56 sans sonde RMSE {mf['RMSE_saison']:.2f} | hybride sans sonde {m0['RMSE_saison']:.2f} (sous-irrigation {m0['Sous_irrig_%']:.1f} %) | avec marge de sécurité +{q90:.1f} mm : RMSE {m1['RMSE_saison']:.2f}, sous-irrigation {m1['Sous_irrig_%']:.1f} %, sur-irrigation {m1['Sur_irrig_mm']:.1f} mm")
piv.round(2)
# ---- cell 74 ----
def closed_loop(policy, W=W0, D=D0_all, years=(2022, 2023, 2024), seed=0, every=7, keep_traj=False):
    tr_ = W["truth"]; idx = W["wx"].index; TAW = W["cfg"]["TAW"]; RAW = 0.5*TAW; dt = W["cfg"]["d_target"]
    kc, e0, pe, need = tr_.kc_true.values, tr_.et0_loc.values, tr_.pe_true.values, tr_.net_need.values; rg = np.random.default_rng(seed); out = []; traj = {}
    for y in years:
        i0 = idx.get_loc(pd.Timestamp(f"{y}-04-01")); i1 = idx.get_loc(pd.Timestamp(f"{y}-10-31")); d = float(tr_.dr_true.values[i0 - 1]); plan = np.zeros(len(idx))
        water = stress = maxd = 0.0; days_stress = eps = 0; inep = False; tj = []
        for i in range(i0, i1 + 1):
            if (i - i0) % every == 0:
                t = idx[i - 1]
                if policy is None: rec = max(0.0, d + need[i:i + every].sum() - dt)/EFF               # oracle : besoin réel
                else:
                    row = D.loc[[t]].copy(); pr = max(d + rg.normal(0, 3.0), 0.0); row["probe_dr"] = pr; row["probe_age"] = 0; row["fao_probe_H"] = max(0.0, pr + row.cum_f.values[0] - dt)/EFF
                    rec = float(policy(row))
                plan[i:i + every] += clipH(rec)*EFF/every
            ks = 1.0 if d <= RAW else max(0.0, (TAW - d)/(TAW - RAW)); d = min(max(d + ks*kc[i]*e0[i] - pe[i], 0.0), TAW); d = max(d - plan[i], 0.0)
            water += plan[i]/EFF; stress += 1 - ks; days_stress += ks < 0.999; maxd = max(maxd, d)
            if ks < 0.95 and not inep: eps += 1; inep = True
            elif ks >= 0.95: inep = False
            tj.append(d)
        out.append(dict(annee=y, eau_mm=water, stress=stress, jours_stress=days_stress, deficit_max=maxd, episodes=eps)); traj[y] = np.array(tj)
    return (pd.DataFrame(out), traj) if keep_traj else pd.DataFrame(out)

POL = {"Oracle (besoin réel)": None, "Pluvial (aucune irrigation)": lambda r: 0.0, "Climatologie": lambda r: S0["clim"][r.index.dayofyear[0] - 1],
       "FAO-56 sans sonde": lambda r: r.fao_H.values[0], "FAO-56 + sonde": lambda r: r.fao_probe_H.values[0],
       "Random Forest": lambda r: S0["rf"].predict(r[W0["ML"]])[0], GB_NAME: lambda r: S0["gb"].predict(r[W0["ML"]])[0],
       "Hybride": lambda r: r.fao_probe_H.values[0] + S0["hy"].predict(r[W0["HYB"]])[0]}
t0 = time.perf_counter(); rows = []; TR = {}
for nm, pol in POL.items():
    for rep in range(5):
        res, traj = closed_loop(pol, seed=100 + rep, keep_traj=True); res["modele"] = nm; res["rep"] = rep; rows.append(res)
        if rep == 0: TR[nm] = traj
print(f"boucle fermée : {len(POL)} politiques × 5 réplicats × 3 campagnes en {time.perf_counter()-t0:.0f} s")
CL = pd.concat(rows); CL["eau_m3ha"] = CL.eau_mm*10; g = CL.groupby("modele")[["eau_m3ha", "stress", "jours_stress", "deficit_max", "episodes"]]
CLs = g.mean().round(1).join(g.std().round(1), rsuffix="_sd").reindex(list(POL)); orc = CLs.loc["Oracle (besoin réel)"]
CLs["eau_vs_oracle_%"] = (100*(CLs.eau_m3ha/orc.eau_m3ha - 1)).round(1); RESULTS["closed_loop"] = CLs.reset_index().to_dict("records")
fig, ax = plt.subplots(1, 3, figsize=(15, 4.2)); sh = ["Oracle", "Pluvial", "Climato.", "FAO sans sonde", "FAO + sonde", "RF", "Boosting", "Hybride"]
ax[0].barh(sh[::-1], CLs.eau_m3ha.values[::-1], color="#4c72b0"); ax[0].set_xlabel("eau appliquée (m³/ha, avril-octobre)"); ax[0].set_title("Volumes d'eau")
ax[1].barh(sh[::-1], CLs.stress.values[::-1], color="#c44e52"); ax[1].set_xlabel("stress hydrique cumulé Σ(1 − Ks)"); ax[1].set_title("Stress cumulé")
for nm in ("Oracle (besoin réel)", "FAO-56 + sonde", "Hybride", "Climatologie"): ax[2].plot(TR[nm][2023], label=nm, lw=1)
ax[2].axhline(0.5*W0["cfg"]["TAW"], c="k", ls=":", lw=.8); ax[2].set_title("Déficit du sol en boucle fermée, campagne 2023 (pointillé : RAW)"); ax[2].set_xlabel("jour depuis le 1er avril"); ax[2].set_ylabel("déficit (mm)"); ax[2].legend(fontsize=7)
savefig("14_boucle_fermee"); CLs
# ---- cell 76 ----
P0 = predict_suite(S0, te0); sea = te0.season.values; yv0 = te0.y.values
bm = pd.DataFrame({k: pd.Series(v - yv0, te0.index).groupby(te0.month).mean() for k, v in P0.items() if k != "Climatologie"}).loc[4:10].round(2)
thr = {}
for lab, f in (("1,0·H", 1.0*H_MAIN), ("1,5·H (retenu)", 1.5*H_MAIN), ("2,0·H", 2.0*H_MAIN), ("5 mm", 5.0), ("10 mm", 10.0), ("15 mm", 15.0)):
    thr[lab] = {k: float(100*np.mean(v[sea] < yv0[sea] - f)) for k, v in P0.items() if k != "Climatologie"}
THR = pd.DataFrame(thr).T.round(1); RESULTS["biais_mensuel"] = bm.reset_index().to_dict("records"); RESULTS["seuils_risque"] = THR.reset_index().rename(columns={"index": "seuil"}).to_dict("records")
print("Biais moyen (mm) par mois :"); print(bm.to_string()); THR
# ---- cell 78 ----
rows = []; HP = {}
for H in HORIZONS:
    Dh = build_dataset_p(W0, H); a_, b_, c_ = (Dh[Dh.split == s] for s in ("train", "val", "test")); fh = W0["HYB"]; fm = W0["ML"]
    Sx = fit_suite(Dh, W0, H=H, rf_trees=100); base = eval_suite(Sx, Dh)
    s1, ph, gh = tune_gbm(a_[fh], a_.y - a_.fao_probe_H, b_[fh], b_.y - b_.fao_probe_H, 12); s2, pg, gg = tune_gbm(a_[fm], a_.y, b_[fm], b_.y, 12)
    prh = clipH(c_.fao_probe_H.values + gh.predict(c_[fh]), H); prg = clipH(gg.predict(c_[fm]), H); mh, mg = metrics(c_, prh, H), metrics(c_, prg, H); HP[H] = dict(hybride=ph, boosting=pg, arbres_h=gh.best_iter, arbres_g=gg.best_iter)
    rows.append(dict(H=H, modele="Hybride (réglage H=7)", RMSE=base.loc["Hybride", "RMSE_saison"], Sous=base.loc["Hybride", "Sous_irrig_%"])); rows.append(dict(H=H, modele="Hybride (réglage propre)", RMSE=mh["RMSE_saison"], Sous=mh["Sous_irrig_%"]))
    rows.append(dict(H=H, modele=GB_NAME + " (réglage H=7)", RMSE=base.loc[GB_NAME, "RMSE_saison"], Sous=base.loc[GB_NAME, "Sous_irrig_%"])); rows.append(dict(H=H, modele=GB_NAME + " (réglage propre)", RMSE=mg["RMSE_saison"], Sous=mg["Sous_irrig_%"]))
    rows.append(dict(H=H, modele="FAO-56 + sonde", RMSE=base.loc["FAO-56 + sonde", "RMSE_saison"], Sous=base.loc["FAO-56 + sonde", "Sous_irrig_%"])); rows.append(dict(H=H, modele="FAO-56 sans sonde", RMSE=base.loc["FAO-56 sans sonde", "RMSE_saison"], Sous=base.loc["FAO-56 sans sonde", "Sous_irrig_%"]))
    rows.append(dict(H=H, modele="σ(cible)", RMSE=float(c_[c_.season].y.std()), Sous=np.nan))
HZ = pd.DataFrame(rows); RESULTS["horizons_reglage"] = dict(table=HZ.round(3).to_dict("records"), hp={str(k): {kk: (vv if not isinstance(vv, dict) else {a: (b if not isinstance(b, (np.integer, np.floating)) else float(b)) for a, b in vv.items()}) for kk, vv in v.items()} for k, v in HP.items()})
print(HZ.pivot(index="modele", columns="H", values="RMSE").round(2).to_string())
# (b) prévisions parfaites à H=14
n_ = len(W0["wx"]); FEt = np.full((n_, HMAX), np.nan); FPt = np.full((n_, HMAX), np.nan)
for h in range(1, HMAX + 1): FEt[:n_-h, h-1] = W0["wx"].et0.values[h:]; FPt[:n_-h, h-1] = W0["wx"].p.values[h:]
orc = {}
for H in (7, 14):
    Do = build_dataset_p(W0, H, FE_=FEt, FP_=FPt); So = fit_suite(Do, W0, H=H, rf_trees=60); ev = eval_suite(So, Do)
    Dn = build_dataset_p(W0, H); Sn = fit_suite(Dn, W0, H=H, rf_trees=60); en = eval_suite(Sn, Dn)
    orc[H] = dict(hybride_prev_parfaites=float(ev.loc["Hybride", "RMSE_saison"]), hybride_prev_bruitees=float(en.loc["Hybride", "RMSE_saison"]), fao_sonde_parfaites=float(ev.loc["FAO-56 + sonde", "RMSE_saison"]), fao_sonde_bruitees=float(en.loc["FAO-56 + sonde", "RMSE_saison"]))
RESULTS["prevision_parfaite"] = orc; print("Prévisions parfaites vs bruitées :", {k: {a: round(b, 2) for a, b in v.items()} for k, v in orc.items()})
# (c) sensibilité au bruit des prévisions (test)
rows = []
for m_ in (0.0, 0.5, 1.0, 2.0, 3.0):
    FEm, FPm, _, _ = make_forecasts_p(W0["wx"], SEED + 2, W0["truth"], noise=m_); Dm = build_dataset_p(W0, H_MAIN, FE_=FEm, FP_=FPm); tm = Dm[Dm.split == "test"]
    for k, v in predict_suite(S0, tm).items():
        if k != "Climatologie": rows.append(dict(bruit=m_, modele=k, RMSE_saison=metrics(tm, v)["RMSE_saison"], Biais=metrics(tm, v)["Biais_saison"]))
FN = pd.DataFrame(rows); RESULTS["bruit_previsions"] = FN.round(3).to_dict("records"); pf = FN.pivot(index="bruit", columns="modele", values="RMSE_saison")
plt.figure(figsize=(8, 4)); [plt.plot(pf.index, pf[c], "-o", label=c) for c in pf.columns]; plt.xlabel("facteur d'erreur de prévision (test)"); plt.ylabel("RMSE saison (mm / 7 j)"); plt.legend(fontsize=7); plt.title("Sensibilité à la qualité des prévisions météo"); savefig("15_bruit_previsions"); pf.round(2)
# ---- cell 80 ----
hyp = lambda d: clipH(d.fao_probe_H.values + S0["hy"].predict(d[W0["HYB"]])); vt = pd.concat([va0, te0]); pv_ = hyp(vt); rr = vt.y.values - pv_; dts = vt.index.values; seas = vt.season.values
is_te = (vt.split == "test").values; q_static = np.quantile(np.abs(rr[~is_te]), min(1, np.ceil((np.sum(~is_te) + 1)*0.9)/np.sum(~is_te)))
res = {k: [] for k in ("lo0", "hi0", "lo1", "hi1", "lo2", "hi2", "safe")}
for i in np.where(is_te)[0]:
    t = dts[i]; msk = (dts <= t - np.timedelta64(H_MAIN, "D")) & (dts > t - np.timedelta64(365, "D")) & (seas == seas[i]); pool = rr[msk]
    if len(pool) < 40: pool = rr[(dts <= t - np.timedelta64(H_MAIN, "D")) & (dts > t - np.timedelta64(365, "D"))]
    qs = np.quantile(np.abs(pool), 0.9); l2, h2 = np.quantile(pool, 0.05), np.quantile(pool, 0.95); s90 = np.quantile(pool, 0.90)
    res["lo0"].append(pv_[i] - q_static); res["hi0"].append(pv_[i] + q_static); res["lo1"].append(pv_[i] - qs); res["hi1"].append(pv_[i] + qs); res["lo2"].append(pv_[i] + l2); res["hi2"].append(pv_[i] + h2); res["safe"].append(pv_[i] + s90)
R_ = {k: np.array(v) for k, v in res.items()}; yt = vt.y.values[is_te]; st = seas[is_te]; cov = lambda lo, hi: (np.mean((yt >= lo) & (yt <= hi)), np.mean(((yt >= lo) & (yt <= hi))[st]))
CF2 = pd.DataFrame({"M0 statique symétrique (partie I)": cov(R_["lo0"], R_["hi0"]) + (2*q_static,), "M1 glissante symétrique": cov(R_["lo1"], R_["hi1"]) + (float(np.mean(R_["hi1"] - R_["lo1"])),),
                    "M2 glissante asymétrique": cov(R_["lo2"], R_["hi2"]) + (float(np.mean(R_["hi2"] - R_["lo2"])),)}, index=["couverture (tout le test)", "couverture (saison)", "largeur moyenne (mm)"]).T
pt = pv_[is_te]; safe_cov = (np.mean(yt <= R_["safe"]), np.mean((yt <= R_["safe"])[st])); extra = float(np.mean(R_["safe"] - pt)); under_before = float(100*np.mean(pt[st] < yt[st] - 1.5*H_MAIN)); under_after = float(100*np.mean(R_["safe"][st] < yt[st] - 1.5*H_MAIN))
RESULTS["conformal2"] = dict(table=CF2.round(3).reset_index().rename(columns={"index": "methode"}).to_dict("records"), safe=dict(couverture=float(safe_cov[0]), couverture_saison=float(safe_cov[1]), eau_supplementaire_mm=extra, sous_irrig_avant=under_before, sous_irrig_apres=under_after))
print(CF2.round(3).to_string()); print(f"M3 dose de sécurité : P(y ≤ dose) = {safe_cov[0]:.3f} (saison {safe_cov[1]:.3f}) ; +{extra:.1f} mm d'eau en moyenne ; sous-irrigation risquée {under_before:.1f} % → {under_after:.1f} %")
w_ = te0.loc["2023-05-01":"2023-09-30"].index; sel = np.isin(vt.index[is_te], w_); xx = vt.index[is_te][sel]
plt.figure(figsize=(11, 3.8)); plt.plot(xx, yt[sel], "k", label="dose nécessaire"); plt.plot(xx, pt[sel], c="#55a868", label="hybride"); plt.fill_between(xx, np.clip(R_["lo2"][sel], 0, None), R_["hi2"][sel], color="#55a868", alpha=.2, label="M2 90 % glissant asymétrique")
plt.plot(xx, R_["safe"][sel], c="#c44e52", lw=.9, label="M3 dose de sécurité"); plt.legend(fontsize=8, ncol=4); plt.ylabel("mm / 7 j"); plt.title("Saison 2023 — intervalles recalibrés"); savefig("16_conformal_glissant"); CF2.round(3)
# ---- cell 82 ----
q95 = tr0[tr0.season].tmax_m7.quantile(0.95)
subs = {"canicule (Tmax 7 j ≥ P95 train)": te0.tmax_m7 >= q95, "pluie forte (≥ 20 mm en 7 j)": te0.p_s7 >= 20,
        "sécheresse hors été (0 mm en 30 j, avr-mai/sept-oct)": (te0.p_s30 == 0) & te0.month.isin([4, 5, 9, 10]), "plein été (juillet-août)": te0.month.isin([7, 8]),
        "autres jours de saison": te0.season & ~((te0.tmax_m7 >= q95) | (te0.p_s7 >= 20) | (te0.p_s30 == 0)  & te0.month.isin([4, 5, 9, 10]))}
rows = []
for nm, mk in subs.items():
    mk = mk.values & te0.season.values if "pluie" not in nm else mk.values
    if mk.sum() < 15: continue
    for k, v in P0.items():
        if k == "Climatologie": continue
        e = v[mk] - yv0[mk]; rows.append(dict(situation=nm, n=int(mk.sum()), modele=k, RMSE=float(np.sqrt(np.mean(e**2))), Biais=float(e.mean())))
EX = pd.DataFrame(rows); RESULTS["extremes"] = EX.round(3).to_dict("records"); exp_ = EX.pivot(index="situation", columns="modele", values="RMSE").join(EX.groupby("situation").n.first()); print(exp_.round(2).to_string())
fig, ax = plt.subplots(3, 1, figsize=(12, 9), sharey=True)
for a, y_ in zip(ax, (2022, 2023, 2024)):
    m_ = (te0.index.year == y_) & te0.month.isin([7, 8]); xx = te0.index[m_]; a.plot(xx, yv0[m_], "k", lw=1.3, label="dose nécessaire")
    for k, c in (("Hybride", "#55a868"), ("FAO-56 + sonde", "#c44e52"), (GB_NAME, "#4c72b0")): a.plot(xx, P0[k][m_], c=c, lw=.9, label=k)
    b = a.twinx(); b.plot(xx, W0["truth"].dr_true.reindex(xx), c="#999", lw=.8, ls="--", label="déficit réel du sol"); b.set_ylabel("déficit (mm)", color="#777"); a.set_title(f"Juillet-août {y_}"); a.set_ylabel("mm / 7 j")
ax[0].legend(fontsize=7, ncol=4, loc="upper left"); savefig("17_juillet_aout"); exp_.round(2)
# ---- cell 84 ----
import os, io
tracemalloc.start(); t0 = time.perf_counter(); _ = [build_dataset_p(W0, H_MAIN, keep_blocked=True) for _ in range(3)]; t_build = (time.perf_counter() - t0)/3
cur, peak = tracemalloc.get_traced_memory(); tracemalloc.stop()
t0 = time.perf_counter(); _ = [daily_features(W0["wx"].iloc[-60:], W0["truth"].iloc[-60:], W0["DRB"][-60:]) for _ in range(50)]; t_feat60 = (time.perf_counter() - t0)/50*1000
row1 = te0.iloc[[100]]; sizes = {}; lat = {}
def tim(fn, n=200):
    ts = []
    for _ in range(n): t1 = time.perf_counter(); fn(); ts.append((time.perf_counter() - t1)*1000)
    return float(np.percentile(ts, 50)), float(np.percentile(ts, 95))
fns = {"FAO-56 + sonde": lambda: row1.fao_probe_H.values, "Random Forest (200 arbres)": lambda: S0["rf"].predict(row1[W0["ML"]]), GB_NAME: lambda: S0["gb"].predict(row1[W0["ML"]]),
       "Hybride": lambda: row1.fao_probe_H.values + S0["hy"].predict(row1[W0["HYB"]])}
for k, f in fns.items(): lat[k] = tim(f)
sizes = {"Random Forest (200 arbres)": len(pickle.dumps(S0["rf"]))/1024, GB_NAME: len(pickle.dumps(S0["gb"].m))/1024, "Hybride": len(pickle.dumps(S0["hy"].m))/1024, "FAO-56 + sonde": 0.0}
fit_t = {"Random Forest (200 arbres)": RES["Random Forest"]["fit_s"], GB_NAME: RES[GB_NAME]["fit_s"], "Hybride": RES["Hybride FAO-56 + boosting résiduel"]["fit_s"], "FAO-56 + sonde": 0.0}
COST = pd.DataFrame({"entrainement_s": fit_t, "taille_Ko": sizes, "latence_p50_ms": {k: v[0] for k, v in lat.items()}, "latence_p95_ms": {k: v[1] for k, v in lat.items()}}).round(2)
RESULTS["couts"] = dict(table=COST.reset_index().rename(columns={"index": "modele"}).to_dict("records"), prétraitement_s_20ans=t_build, pic_memoire_pretraitement_Mo=peak/1e6, features_60j_ms=t_feat60,
                        rss_max_Mo=rss_mb(), cpus=os.cpu_count(), gpu="aucun (CPU uniquement)")
print(f"Prétraitement 20 ans (≈ 7 400 jours) : {t_build:.2f} s, pic mémoire Python {peak/1e6:.1f} Mo ; features sur 60 jours : {t_feat60:.1f} ms ; RSS max du processus : {(RESULTS['couts']['rss_max_Mo'] or float('nan')):.0f} Mo ; CPU : {os.cpu_count()}, GPU : aucun"); COST
# ---- cell 86 ----
def apply_business_rules(dose_mm, H, ctx):
    """Règles métier appliquées APRÈS le modèle : plafond de débit, pluie prévue, quota d'eau, dose négligeable."""
    d = float(dose_mm); flags = []
    cap = ctx.get("max_mm_per_day", 9.0)*H
    if d > cap: d = cap; flags.append("PLAFOND_DEBIT_SYSTEME")
    if ctx.get("rain_forecast_mm", 0.0) >= ctx.get("rain_skip_mm", 15.0): d *= 0.5; flags.append("PLUIE_PREVUE_DOSE_REDUITE")
    q = ctx.get("water_quota_m3ha")
    if q is not None and d*10 > q: d = q/10; flags.append("QUOTA_EAU_ATTEINT")
    if d < ctx.get("min_dose_mm", 2.0): d = 0.0; flags.append("DOSE_NEGLIGEABLE")
    return d, flags

pool_lo, pool_hi = np.quantile(rr[(dts > dts[-1] - np.timedelta64(365, "D")) & seas], [0.05, 0.95]); safe_q = float(np.quantile(rr[(dts > dts[-1] - np.timedelta64(365, "D")) & seas], 0.90))
def build_recommendation(row, parcel_id, H, ctx=None, trace="demo-0001"):
    ctx = ctx or {}; age = int(row.probe_age.values[0]); has_probe = bool(np.isfinite(row.probe_dr.values[0])) and age <= 3
    if has_probe: dose = float(clipH(row.fao_probe_H.values + S0["hy"].predict(row[W0["HYB"]]), H)[0]); status, model = "OK", "hybride_fao56_boosting"
    else: dose = float(clipH(row.fao_H.values + hy_nos.predict(row[HNO]) + RESULTS["mode_degrade"]["q90"], H)[0]); status, model = "DEGRADED", "hybride_sans_sonde+marge"
    d2, flags = apply_business_rules(dose, H, {**ctx, "rain_forecast_mm": float(row.fc_p_sum.values[0])})
    lo, hi = max(0.0, dose + pool_lo), dose + pool_hi
    return {"parcelId": parcel_id, "horizonDays": H, "forecastDate": str(row.index[0].date()), "status": status, "doseMm": round(d2, 1), "doseM3PerHa": round(d2*10, 1), "rawModelDoseMm": round(dose, 1),
            "uncertainty": {"level": 0.9, "method": "conformal_rolling_asymmetric", "lowMm": round(lo, 1), "highMm": round(hi, 1), "safetyDoseMm": round(dose + safe_q, 1)},
            "lastProbeDate": str((row.index[0] - pd.Timedelta(days=age)).date()), "probeAgeDays": age, "validUntil": str((row.index[0] + pd.Timedelta(days=1)).date()),
            "ruleFlags": flags, "model": {"name": model, "version": "olv3-step1-" + str(SEED), "datasetVersion": "weather=" + WEATHER_SOURCE}, "traceId": trace}
cases = [("Nominal", {}, {}), ("Sonde périmée (5 j)", dict(probe_age=5), {}), ("Quota d'eau serré", {}, dict(water_quota_m3ha=150.0)), ("Débit limité à 4 mm/j", {}, dict(max_mm_per_day=4.0))]
r_hot = te0[(te0.month == 7)].iloc[[10]]; out_cases = []
for nm, mod, ctx in cases:
    rw = r_hot.copy()
    for k, v in mod.items(): rw[k] = v
    out_cases.append((nm, build_recommendation(rw, "PARCELLE-001", H_MAIN, ctx)))
rw = r_hot.copy(); rw["probe_dr"] = np.nan; rw["probe_age"] = 99; out_cases.append(("Sonde absente", build_recommendation(rw, "PARCELLE-001", H_MAIN, {})))
RESULTS["contrat_service"] = {"exemple": out_cases[0][1], "cas": [dict(cas=n, statut=r["status"], dose_mm=r["doseMm"], brute_mm=r["rawModelDoseMm"], flags=r["ruleFlags"]) for n, r in out_cases]}
print(json.dumps(out_cases[0][1], ensure_ascii=False, indent=1)); pd.DataFrame(RESULTS["contrat_service"]["cas"])
# ---- cell 87 ----
service_py = '''"""Squelette du worker FastAPI `irrigation-ml-worker` (non exécuté dans cet environnement : fastapi absent)."""
import os, time, joblib
from typing import List, Optional
from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

app = FastAPI(title="irrigation-ml-worker", version="1.0")
MODELS = joblib.load(os.environ.get("MODEL_PATH", "models/olv3_models.joblib"))   # fichier produit par le notebook
SERVICE_TOKEN = os.environ["SERVICE_TOKEN"]

class PredictRequest(BaseModel):
    parcelId: str
    horizonDays: int = Field(..., ge=1, le=14)
    features: dict                         # variables normalisées (voir config.json : feature_list)
    probeAgeDays: int = Field(..., ge=0)

class PredictResponse(BaseModel):
    doseMm: float
    lowMm: float
    highMm: float
    safetyDoseMm: float
    modelName: str
    modelVersion: str
    latencyMs: float

def check_token(x_service_token: Optional[str] = Header(None)):
    if x_service_token != SERVICE_TOKEN:
        raise HTTPException(status_code=401, detail={"type": "about:blank", "title": "Unauthorized", "status": 401})

@app.get("/health")
def health():
    return {"status": "ok", "modelVersion": MODELS["version"]}

@app.post("/v1/predict", response_model=PredictResponse, dependencies=[Depends(check_token)])
def predict(req: PredictRequest):
    t0 = time.perf_counter()
    feats = MODELS["feature_list"]
    missing = [f for f in feats if f not in req.features]
    if missing:
        raise HTTPException(status_code=422, detail={"title": "Missing features", "missing": missing})
    x = [[req.features[f] for f in feats]]
    base = req.features["fao_probe_H"] if req.probeAgeDays <= 3 else req.features["fao_H"]
    dose = max(0.0, base + float(MODELS["hybrid"].predict(x)[0]))
    dose = min(dose, 9.0 * req.horizonDays)
    return PredictResponse(doseMm=dose, lowMm=max(0.0, dose + MODELS["q_lo"]), highMm=dose + MODELS["q_hi"], safetyDoseMm=dose + MODELS["q_safe"],
                           modelName="hybride_fao56_boosting", modelVersion=MODELS["version"], latencyMs=(time.perf_counter() - t0) * 1000)
'''
os.makedirs(f"{OUT}/service", exist_ok=True); open(f"{OUT}/service/irrigation_service.py", "w", encoding="utf-8").write(service_py)
import ast as _ast; _ast.parse(service_py); json.dump(out_cases[0][1], open(f"{OUT}/service/recommendation_example.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1); print("squelette FastAPI exporté (syntaxe vérifiée, non exécuté)")
# ---- cell 89 ----
nf, ns_, Lw = len(SEQ_COLS), len(STAT_COLS), 14
lstm_p = lambda h: 4*h*(nf + h) + 8*h + (h + ns_)*64 + 64 + 65
tcn_p = lambda c: (c*nf*3 + c) + 2*(c*c*3 + c) + (c + ns_)*64 + 64 + 65
mlp_in = Lw*nf + ns_
try: mlp_p = int(sum(w.size for w in net.coefs_) + sum(b.size for b in net.intercepts_)); mlp_arch = [mlp_in] + list(net.hidden_layer_sizes) + [1]
except Exception: mlp_arch = [mlp_in, 64, 1]; mlp_p = mlp_in*64 + 64 + 65
ARCH = pd.DataFrame([dict(modele="MLP (architecture de comparaison)", architecture=" → ".join(map(str, mlp_arch)), parametres=mlp_p, statut=("non exécuté (PyTorch utilisé)" if HAS_TORCH else "exécuté")),
                     dict(modele="LSTM h=32", architecture=f"LSTM({nf}→32) ⊕ statique({ns_}) → 64 → 1", parametres=lstm_p(32), statut=("exécuté dans la section 8.5" if HAS_TORCH else "non exécuté (PyTorch absent)")), dict(modele="LSTM h=64", architecture=f"LSTM({nf}→64) ⊕ statique({ns_}) → 64 → 1", parametres=lstm_p(64), statut=("exécuté dans la section 8.5" if HAS_TORCH else "non exécuté (PyTorch absent)")),
                     dict(modele="TCN 32 canaux", architecture=f"3×Conv1d(k=3, d=1,2,4; {nf}→32→32→32) ⊕ statique({ns_}) → 64 → 1", parametres=tcn_p(32), statut=("exécuté dans la section 8.5" if HAS_TORCH else "non exécuté (PyTorch absent)")), dict(modele="TCN 64 canaux", architecture=f"3×Conv1d(k=3, d=1,2,4; {nf}→64→64→64) ⊕ statique({ns_}) → 64 → 1", parametres=tcn_p(64), statut=("exécuté dans la section 8.5" if HAS_TORCH else "non exécuté (PyTorch absent)"))])
RESULTS["architectures"] = ARCH.to_dict("records")
from matplotlib.patches import FancyBboxPatch
def box(ax, x, y, w, h, t, fc="#DAE3F3", fs=8): ax.add_patch(FancyBboxPatch((x, y), w, h, boxstyle="round,pad=0.02,rounding_size=0.05", fc=fc, ec="#555", lw=1)); ax.text(x + w/2, y + h/2, t, ha="center", va="center", fontsize=fs)
fig, ax = plt.subplots(3, 1, figsize=(13, 8.5)); 
for a in ax: a.set_xlim(0, 13); a.set_ylim(0, 2); a.axis("off")
a = ax[0]; a.set_title("MLP sur fenêtre aplatie", loc="left", fontsize=10); box(a, .1, .6, 2.3, .8, f"Séquence 14×{nf}\naplatie → {Lw*nf}", "#E2F0D9"); box(a, 2.9, .6, 1.8, .8, f"+ statique {ns_}\n= {mlp_in} entrées", "#E2F0D9")
for i, hsz in enumerate(mlp_arch[1:-1]): box(a, 5.3 + i*2.2, .6, 1.8, .8, f"Dense {hsz}\nactivation + L2", "#FFE699")
box(a, 5.3 + len(mlp_arch[1:-1])*2.2, .6, 1.5, .8, "Sortie 1\n(dose, mm)", "#F8CBAD"); a.text(12.9, .15, f"{mlp_p:,} paramètres".replace(",", " "), ha="right", fontsize=9, color="#1F4E79")
a = ax[1]; a.set_title("LSTM (exécuté section 8.5)" if HAS_TORCH else "LSTM (non exécuté)", loc="left", fontsize=10); box(a, .1, .6, 2.3, .8, f"Séquence 14×{nf}", "#E2F0D9"); box(a, 3.0, .6, 2.5, .8, "LSTM(h=32 ou 64)\nétat caché final", "#FFE699"); box(a, 6.1, .6, 2.0, .8, f"concat. statique {ns_}", "#E2F0D9"); box(a, 8.7, .6, 1.8, .8, "Dense 64\nReLU", "#FFE699"); box(a, 11.0, .6, 1.6, .8, "Sortie 1", "#F8CBAD")
a.text(12.9, .15, f"{lstm_p(32):,} (h=32) / {lstm_p(64):,} (h=64) paramètres".replace(",", " "), ha="right", fontsize=9, color="#1F4E79")
a = ax[2]; a.set_title("TCN (exécuté section 8.5)" if HAS_TORCH else "TCN (non exécuté)", loc="left", fontsize=10); box(a, .1, .6, 2.0, .8, f"Séquence 14×{nf}", "#E2F0D9")
for i, d in enumerate((1, 2, 4)): box(a, 2.5 + i*1.9, .6, 1.6, .8, f"Conv1d k=3\ndilatation {d}\n+ ReLU", "#FFE699", 7)
box(a, 8.3, .6, 1.6, .8, "dernier pas\ntemporel", "#DAE3F3"); box(a, 10.1, .6, 1.4, .8, f"+ statique {ns_}\nDense 64", "#FFE699", 7); box(a, 11.7, .6, 1.2, .8, "Sortie 1", "#F8CBAD")
a.text(12.9, .15, f"{tcn_p(32):,} (32 canaux) / {tcn_p(64):,} (64 canaux) paramètres — champ réceptif 15 j".replace(",", " "), ha="right", fontsize=9, color="#1F4E79")
savefig("18_architectures"); ARCH
# ---- cell 91 ----
rows = []
for leaf in (1, 3, 5, 10, 20, 40):
    for mf in (0.33, 1.0):
        m = RandomForestRegressor(n_estimators=80, min_samples_leaf=leaf, max_features=mf, oob_score=True, bootstrap=True, n_jobs=-1, random_state=SEED).fit(tr0[W0["ML"]], tr0.y)
        rows.append(dict(feuille_min=leaf, max_features=mf, RMSE_train_insample=rmse(tr0.y, m.predict(tr0[W0["ML"]])), RMSE_OOB=rmse(tr0.y, m.oob_prediction_), RMSE_val=rmse(va0.y, m.predict(va0[W0["ML"]]))))
RFO = pd.DataFrame(rows); RFO["ecart_val_oob"] = RFO.RMSE_val - RFO.RMSE_OOB; RESULTS["rf_surapprentissage"] = RFO.round(3).to_dict("records")
fig, ax = plt.subplots(1, 2, figsize=(11, 4))
for mf, c in ((0.33, "#4c72b0"), (1.0, "#c44e52")):
    s_ = RFO[RFO.max_features == mf]; ax[0].plot(s_.feuille_min, s_.RMSE_train_insample, "--", c=c, label=f"train in-sample (mf={mf})"); ax[0].plot(s_.feuille_min, s_.RMSE_OOB, ":", c=c, label=f"OOB (mf={mf})"); ax[0].plot(s_.feuille_min, s_.RMSE_val, "-", c=c, label=f"validation (mf={mf})")
ax[0].set_xscale("log"); ax[0].set_xlabel("min_samples_leaf"); ax[0].set_ylabel("RMSE (mm / 7 j)"); ax[0].legend(fontsize=6); ax[0].set_title("Régularisation du Random Forest")
ax[1].bar(range(len(RFO)), RFO.ecart_val_oob, color="#dd8452"); ax[1].set_xticks(range(len(RFO))); ax[1].set_xticklabels([f"{l}/{m}" for l, m in zip(RFO.feuille_min, RFO.max_features)], rotation=60, fontsize=7); ax[1].set_title("Écart validation − OOB (décalage temporel)"); ax[1].set_xlabel("feuille_min / max_features")
savefig("19_rf_surapprentissage"); RFO.round(2)
# ---- cell 93 ----
STAT = pd.DataFrame([("FAO-56 (bilan, ± sonde)", "numpy", True), ("Climatologie", "numpy", True), ("Random Forest", "scikit-learn", True),
                     ("HistGradientBoosting", "scikit-learn", not HAS_XGB), ("XGBoost", "xgboost", HAS_XGB), ("CatBoost", "catboost", HAS_CB), ("Hybride FAO-56 + boosting résiduel", "scikit-learn" if not HAS_XGB else "xgboost", True),
                     ("MLP sur fenêtre 14 j", "scikit-learn", not HAS_TORCH), ("LSTM", "PyTorch", HAS_TORCH), ("TCN", "PyTorch", HAS_TORCH)], columns=["Modèle", "Bibliothèque", "Exécuté dans cette exécution"])
RESULTS["statut_modeles"] = STAT.to_dict("records"); conv = [dict(modele=n, epoque_optimale=int(np.argmin(c[1]) + 1), rmse_val_min=float(np.min(c[1])), epoques_total=len(c[1])) for n, p_, c in NN_RESULTS]; RESULTS["convergence_reseaux"] = conv; print(conv)
os.makedirs(f"{OUT}/models", exist_ok=True)
import joblib
joblib.dump(dict(rf=S0["rf"], hybrid=S0["hy"].m, boosting=S0["gb"].m, clim=S0["clim"], feature_list=W0["HYB"], ml_features=W0["ML"], q_lo=float(pool_lo), q_hi=float(pool_hi), q_safe=safe_q, version=f"olv3-step1-{SEED}"), f"{OUT}/models/olv3_models.joblib")
import importlib.metadata as md
vers = {p: md.version(p) for p in ("numpy", "pandas", "scikit-learn", "scipy", "matplotlib", "joblib", "requests")}
open(f"{OUT}/requirements.txt", "w", encoding="utf-8").write("\n".join(f"{k}=={v}" for k, v in vers.items()) + "\n# optionnels (Colab) : xgboost, catboost, torch, shap\n")
cfg_out = dict(seed=SEED, lat=LAT, lon=LON, elev=ELEV, start=START, end=END, train_end=TRAIN_END, val_end=VAL_END, horizons=HORIZONS, h_main=H_MAIN, hmax=HMAX, efficiency=EFF, d_target=D_TARGET, dose_max_net=DOSE_MAX,
               std=dict(TAW=TAW_S, RAW=RAW_S, trigger=TRIG_S), ref_sim=dict(TAW=85.0, adv=0.08, runoff=0.6, trigger=[15, 30], skip=0.05, probe_noise=3.0), hyperparameters=dict(rf=p_rf, gb=p_gb, hybrid=p_h, gb_trees=gb.best_iter, hybrid_trees=hy.best_iter),
               feature_list=W0["HYB"], weather_source=WEATHER_SOURCE, open_meteo=OM is not None, versions=vers)
json.dump(cfg_out, open(f"{OUT}/config.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1, default=lambda o: o.item() if hasattr(o, "item") else str(o))
open(f"{OUT}/README_reproduction.md", "w", encoding="utf-8").write("""# Reproduction — OLV-3 étape 1
1. `pip install -r requirements.txt` (+ `xgboost catboost torch shap` pour exécuter XGBoost, CatBoost, LSTM, TCN).
2. Avec Internet : ouvrir le notebook et « Tout exécuter » (NASA POWER + Open-Meteo sont téléchargés puis mis en cache dans `outputs/`).
   Sans Internet : `OLV3_REQUIRE_REAL=0` utilise le climat synthétique (résultats de simulation uniquement).
3. Graine 42 ; les 5 graines de la partie II sont 42-46. Hyperparamètres et constantes : `config.json`. Modèles : `models/olv3_models.joblib`.
4. Service : `service/irrigation_service.py` (FastAPI) + `service/recommendation_example.json` (contrat JSON).
""")
print("Artefacts exportés :", sorted(os.listdir(OUT))); STAT
# ---- cell 95 ----
def jsonable(o):
    if isinstance(o, (np.integer,)): return int(o)
    if isinstance(o, (np.floating,)): return float(o)
    if isinstance(o, (np.bool_,)): return bool(o)
    if isinstance(o, (pd.Timestamp,)): return str(o)
    if isinstance(o, np.ndarray): return o.tolist()
    return str(o)
RESULTS["principal"] = dict(table=TAB.reset_index().round(4).to_dict("records"), horizons=HT.reset_index().round(3).to_dict("records") if "HT" in dir() else None, bootstrap=BT.to_dict("records"), conformal=CF.reset_index().to_dict("records"),
                            ablation=pd.Series(AB).round(3).to_dict(), importance=pi.head(10).round(3).to_dict(), hyper=dict(rf=p_rf, gb=p_gb, hy=p_h, gb_trees=gb.best_iter, hy_trees=hy.best_iter, rmse_val=dict(rf=s_rf, gb=s_gb)),
                            n_rows=dict(train=len(tr), val=len(va), test=len(te)), nn=[dict(nom=n, params=p_) for n, p_, c in NN_RESULTS])
json.dump(RESULTS, open(f"{OUT}/results.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1, default=jsonable); print("results.json :", os.path.getsize(f"{OUT}/results.json")//1024, "Ko")
# ---- cell 97 ----
# PROTOCOLE PRINCIPAL — configuration ; ne modifie pas les résultats historiques
import warnings
from scipy.stats import t as student_t
from sklearn.preprocessing import StandardScaler
assert HAS_XGB and HAS_CB and HAS_TORCH, "Installer xgboost, catboost et PyTorch et redémarrer le kernel."
COMP_SEEDS = [42, 123, 2024, 7, 99]   # graines du rapport (identiques à la cellule suivante)
COMP_HORIZONS = [3, 7, 14]
COMP_TRIALS = 4
COMP_EPOCHS = 35
COMP_BATCH = 128
COMP_N_JOBS = 1  # comparaison reproductible CPU ; mémoire bornée
COMP_SEQ = ["tmean", "et0", "p", "probe_dr", "doy_sin", "doy_cos"]
COMP_LEN = 14
COMP_NAMES = ["FAO-56 sans sonde", "FAO-56 + sonde", "Climatologie", "Random Forest", "XGBoost", "CatBoost", "LSTM", "TCN", "Hybride"]
print('Protocole principal initialisé.')
# ---- cell 98 ----
# PROTOCOLE PRINCIPAL — matrices identiques pour ML et DL (les baselines suivent la physique)
def comp_features(world, frame):
    hist = np.stack([world["daily"][COMP_SEQ].shift(k).reindex(frame.index).to_numpy(dtype=np.float32)
                     for k in range(COMP_LEN - 1, -1, -1)], axis=1)
    static = frame[world["ML"]].to_numpy(dtype=np.float32)
    assert np.isfinite(hist).all() and np.isfinite(static).all(), "Historique/variables manquants"
    return hist, static

def comp_data(world, horizon):
    d = build_dataset_p(world, horizon)
    # Même split, et purge de 14 jours dans le constructeur de jeu
    a, b, c = (d[d.split == q] for q in ('train', 'val', 'test'))
    assert len(a) and len(b) and len(c)
    assert (a.index.max() + pd.Timedelta(days=HMAX)) < b.index.min()
    assert (b.index.max() + pd.Timedelta(days=HMAX)) < c.index.min()
    h0, s0 = comp_features(world, a)
    h1, s1 = comp_features(world, b)
    h2, s2 = comp_features(world, c)
    # Normalisation uniquement calculée sur le train.
    hm = h0.reshape(-1, h0.shape[-1]).mean(0); hs = h0.reshape(-1, h0.shape[-1]).std(0) + 1e-6
    sm = s0.mean(0); ss = s0.std(0) + 1e-6
    hn = [((x - hm)/hs).astype(np.float32) for x in (h0, h1, h2)]
    sn = [((x - sm)/ss).astype(np.float32) for x in (s0, s1, s2)]
    xf = [np.hstack([x.reshape(len(x), -1), y]).astype(np.float32) for x, y in zip(hn, sn)]
    # Correcteur résiduel : même X + dose et état FAO (informations physiques annoncées).
    phy_cols = ['fao_dr', 'fao_H', 'fao_probe_H']
    phy = [q[phy_cols].to_numpy(dtype=np.float32) for q in (a, b, c)]
    phy_m = phy[0].mean(0); phy_s = phy[0].std(0) + 1e-6
    xhy = [np.hstack([x, ((p - phy_m)/phy_s).astype(np.float32)]) for x,p in zip(xf, phy)]
    return dict(df=(a,b,c),seq=hn,stat=sn,x=xf,xhy=xhy,world=world,H=horizon)

def comp_predict_nn(net, xseq, xstat, sy):
    net.eval()
    with torch.no_grad():
        return net(torch.from_numpy(np.ascontiguousarray(xseq)),
                   torch.from_numpy(np.ascontiguousarray(xstat))).cpu().numpy() * sy

def comp_tune_nn(kind, pack, seed):
    (a,b,c)=pack['df']; seq=pack['seq']; stat=pack['stat']; scale=float(a.y.std()) or 1.
    Xq=[torch.from_numpy(np.ascontiguousarray(s)) for s in seq]
    Xs=[torch.from_numpy(np.ascontiguousarray(s)) for s in stat]
    yy=torch.from_numpy((a.y.values.astype(np.float32)/scale))
    best=(float('inf'),None,None)
    candidates=[(32,0.001),(64,0.001),(32,0.003),(64,0.003)][:COMP_TRIALS]
    for width,lr in candidates:
        torch.manual_seed(seed)
        net = LSTMReg(Xq[0].shape[-1], Xs[0].shape[-1], width) if kind=='LSTM' else TCNReg(Xq[0].shape[-1], Xs[0].shape[-1], width)
        opt=torch.optim.Adam(net.parameters(),lr=lr)
        score_best=float('inf'); patience=0; snapshot=None
        for epoch in range(COMP_EPOCHS):
            net.train(); gen=torch.Generator().manual_seed(seed+epoch)
            perm=torch.randperm(len(yy),generator=gen)
            for j in range(0,len(yy),COMP_BATCH):
                ids=perm[j:j+COMP_BATCH];opt.zero_grad()
                loss=((net(Xq[0][ids], Xs[0][ids])-yy[ids])**2).mean()
                loss.backward();opt.step()
            preds=comp_predict_nn(net,seq[1],stat[1],scale)
            score=rmse(b.y.values,clipH(preds,pack['H']))
            if score < score_best - 0.001:
                score_best=score;patience=0;snapshot=copy.deepcopy(net.state_dict())
            else:
                patience+=1
                if patience>=6:break
        if score_best<best[0]:
            best=(score_best,(width,lr,epoch+1),snapshot)
    width,lr,n_epochs=best[1]
    net = LSTMReg(Xq[0].shape[-1], Xs[0].shape[-1], width) if kind=='LSTM' else TCNReg(Xq[0].shape[-1], Xs[0].shape[-1], width)
    net.load_state_dict(best[2]);net.eval()
    return (lambda i:comp_predict_nn(net,seq[i],stat[i],scale)), dict(width=width,lr=lr,stop_epoch=n_epochs)

# ---- cell 99 ----
# PROTOCOLE PRINCIPAL — sélection égale à 4 essais, critères identiques
from sklearn.model_selection import ParameterSampler
from sklearn.ensemble import RandomForestRegressor
from catboost import CatBoostRegressor

def comp_fit_all(pack, seed):
    a,b,c=pack['df']; H=pack['H']; xa,xb,xc=pack['x'];ha,hb,hc=pack['xhy']
    A,B,C=[q.y.to_numpy() for q in (a,b,c)]
    pval={};pte={};tsec={};chosen={}
    def reg(name, pred_val, pred_test, sec, params):
        pval[name]=clipH(np.asarray(pred_val),H);pte[name]=clipH(np.asarray(pred_test),H)
        tsec[name]=sec;chosen[name]=params
    def lat(fn):
        fn();times=[]
        for _ in range(3):
            tick=time.perf_counter();fn();times.append(time.perf_counter()-tick)
        return min(times)*1e6/len(c)
    reg('FAO-56 sans sonde',b.fao_H.values,c.fao_H.values,lat(lambda:c.fao_H.values),{})
    reg('FAO-56 + sonde',b.fao_probe_H.values,c.fao_probe_H.values,lat(lambda:c.fao_probe_H.values),{})
    days=a.index.dayofyear.to_numpy()
    climate=np.array([a.y.to_numpy()[np.minimum(abs(days-d),365-abs(days-d))<=7].mean() for d in range(1,367)])
    reg('Climatologie',climate[b.index.dayofyear-1],climate[c.index.dayofyear-1],lat(lambda:climate[c.index.dayofyear-1]),{})
    rf_pars=list(ParameterSampler({'max_depth':[8,14,None],'min_samples_leaf':[1,3,8], 'max_features':[0.6,1.]},n_iter=COMP_TRIALS,random_state=seed))
    def rfmod(p):return RandomForestRegressor(n_estimators=160,n_jobs=COMP_N_JOBS,random_state=seed,**p)
    fits=[rfmod(p).fit(xa,A) for p in rf_pars]
    ind=int(np.argmin([rmse(B,clipH(z.predict(xb),H)) for z in fits]));mdl=fits[ind]
    reg('Random Forest',mdl.predict(xb),mdl.predict(xc),lat(lambda:mdl.predict(xc)),rf_pars[ind])
    # La validation est le seul jeu utilisé pour l'arrêt anticipé et l'optimisation.
    gbpars=list(ParameterSampler({'max_depth':[3,5,7],'learning_rate':[.03,.06,.1],'min_child_weight':[5,10]},n_iter=COMP_TRIALS,random_state=seed))
    def fitx(xa,xb,ya,yb,offset_b=None):
        models=[];scores=[]
        for p in gbpars:
            m=xgb.XGBRegressor(n_estimators=360, tree_method='hist', random_state=seed,n_jobs=COMP_N_JOBS,
                 subsample=.85,colsample_bytree=.85,reg_lambda=1.0,early_stopping_rounds=20,**p)
            m.fit(xa,ya,eval_set=[(xb,yb)],verbose=False)
            models.append(m);scores.append(rmse((yb if offset_b is None else yb+offset_b),clipH(m.predict(xb)+(0 if offset_b is None else offset_b),H)))
        j=int(np.argmin(scores));return models[j],gbpars[j]
    gb,pr=fitx(xa,xb,A,B)
    reg('XGBoost',gb.predict(xb),gb.predict(xc),lat(lambda:gb.predict(xc)),pr)
    cb_pars=list(ParameterSampler({'depth':[4,6],'learning_rate':[.03,.07], 'l2_leaf_reg':[3,10]},n_iter=COMP_TRIALS,random_state=seed))
    cb_models=[];cb_scores=[]
    for p in cb_pars:
        m=CatBoostRegressor(iterations=360,verbose=False,thread_count=COMP_N_JOBS,random_seed=seed,**p)
        m.fit(xa,A,eval_set=(xb,B),early_stopping_rounds=20,use_best_model=True)
        cb_models.append(m);cb_scores.append(rmse(B,clipH(m.predict(xb),H)))
    j=int(np.argmin(cb_scores));cb=cb_models[j]
    reg('CatBoost',cb.predict(xb),cb.predict(xc),lat(lambda:cb.predict(xc)),cb_pars[j])
    residual_a=A-a.fao_probe_H.values;residual_b=B-b.fao_probe_H.values
    hy,ph=fitx(ha,hb,residual_a,residual_b,offset_b=b.fao_probe_H.values)
    reg('Hybride',b.fao_probe_H.values+hy.predict(hb),c.fao_probe_H.values+hy.predict(hc),lat(lambda:c.fao_probe_H.values+hy.predict(hc)),ph)
    for kind in ('LSTM','TCN'):
        pfn,pr=comp_tune_nn(kind,pack,seed)
        reg(kind,pfn(1),pfn(2),lat(lambda:pfn(2)),pr)
    assert set(COMP_NAMES)==set(pte), 'Comparaison incomplète'
    results=[]
    for nm in COMP_NAMES:
        met=metrics(c,pte[nm],H)
        results.append({'modele':nm,'RMSE_saison':float(met['RMSE_saison']),'MAE_saison':float(met['MAE_saison']),
                        'R2_saison':float(met['R2_saison']),'Sous_irrig_%':float(met['Sous_irrig_%']),
                        'latence_ms_1000':float(tsec[nm]),'bias_mm':float(met['Biais_saison'])})
    return results,dict(val=pval,test=pte,df_val=b.copy(),df_test=c.copy(),hyper=chosen)

# ---- cell 100 ----
# Configuration des répétitions expérimentales
COMP_SEEDS = [42, 123, 2024, 7, 99]

# Horizons de prévision
COMP_HORIZONS = [3, 7, 14]

print("Graines expérimentales :", COMP_SEEDS)
print("Horizons :", COMP_HORIZONS)
print("Nombre de répétitions :", len(COMP_SEEDS))
# ---- cell 101 ----
# PROTOCOLE PRINCIPAL — à lancer : 5 graines × 3 horizons × 9 méthodes.
# Cette cellule peut prendre longtemps sur CPU ; n'afficher QUE les métriques calculées.
def varied_world(seed):
    if seed==SEED: return W0
    rg=np.random.default_rng(seed)
    w=wx.copy()
    # Perturbations simulées autour de la météo historique, non nouvelles observations.
    delta=rg.normal(0,0.8,len(w))
    for col in ('tmean','tmax','tmin'): w[col]=w[col]+delta
    w['p']=w.p*np.exp(rg.normal(0,.15,len(w)))
    w['et0']=et0_pm(w.tmean.values,w.tmax.values,w.tmin.values,w.rh.values,w.u2.values,w.rs.values,w.index.dayofyear.values,LAT,ELEV)
    cfg=dict(TAW=float(rg.uniform(65,110)),probe_noise=float(rg.uniform(1.5,6)),fc_noise=float(rg.uniform(.75,1.25)))
    return make_world(seed=seed,wx_in=w,om_in=OM,cfg=cfg)
comp_rows=[];COMP_DETAILS={}
for source_seed in COMP_SEEDS:
    real = WEATHER_SOURCE != 'synthétique'
    world = varied_world(source_seed)
    for horizon in COMP_HORIZONS:
        pack=comp_data(world,horizon)
        row,det=comp_fit_all(pack,source_seed)
        for item in row:
            item.update(graine_simulation=source_seed,graine_entrainement=source_seed,horizon_j=horizon,
                        source_meteo=WEATHER_SOURCE, cible='simulee')
        comp_rows.extend(row);COMP_DETAILS[(source_seed,horizon)]=det
        pd.DataFrame(comp_rows).to_csv(f'{OUT}/comparaison_complete_checkpoint.csv',index=False)
        print(f'OK : graine {source_seed}, H={horizon}, {len(row)} méthodes',flush=True)
COMP_TABLE=pd.DataFrame(comp_rows)
COMP_TABLE.to_csv(f'{OUT}/comparaison_complete_5graines_3horizons.csv',index=False)
COMP_SUMMARY=COMP_TABLE.groupby(['horizon_j','modele']).agg(
    n=('RMSE_saison','count'),RMSE_moy=('RMSE_saison','mean'),RMSE_sd=('RMSE_saison','std'),
    MAE_moy=('MAE_saison','mean'),MAE_sd=('MAE_saison','std'),
    R2_moy=('R2_saison','mean'),R2_sd=('R2_saison','std'),
    Sous_irrig_moy=('Sous_irrig_%','mean'),Sous_irrig_sd=('Sous_irrig_%','std'),
    Latence_moy=('latence_ms_1000','mean'),Latence_sd=('latence_ms_1000','std')).reset_index()
for var in ['RMSE','Sous_irrig']:
    mu=COMP_SUMMARY[f'{var}_moy'];sd=COMP_SUMMARY[f'{var}_sd'];half=student_t.ppf(.975,4)*sd/np.sqrt(5)
    COMP_SUMMARY[f'{var}_IC95_inf']=mu-half
    COMP_SUMMARY[f'{var}_IC95_sup']=mu+half
COMP_SUMMARY.to_csv(f'{OUT}/comparaison_synthese_5graines.csv',index=False)
display(COMP_SUMMARY.round(3))
# ---- cell 103 ----
# Traçabilité du protocole principal : hyperparamètres retenus, scores de validation, prédictions par date, configurations du simulateur
OUT_P = f"{OUT}/tracabilite_protocole_principal"; os.makedirs(OUT_P, exist_ok=True)
hyp, pred_rows, cfg_rows = [], [], []
for (s, h), det in COMP_DETAILS.items():
    yv = det["df_val"].y.values
    for m, pars in det["hyper"].items():
        hyp.append(dict(graine=s, horizon_j=h, modele=m, n_essais=COMP_TRIALS, RMSE_validation=rmse(yv, det["val"][m]), **{f"hp_{k}": v for k, v in pars.items()}))
    for split, key in (("val", "df_val"), ("test", "df_test")):
        d = det[key]; w = pd.DataFrame({"date": d.index, "graine": s, "horizon_j": h, "split": split, "saison": d.season.values, "y": d.y.values})
        for m in det[split]: w[f"pred_{m}"] = np.asarray(det[split][m])
        pred_rows.append(w)
pd.DataFrame(hyp).to_csv(f"{OUT_P}/hyperparametres_retenus_et_scores_validation.csv", index=False)
pd.concat(pred_rows).to_csv(f"{OUT_P}/predictions_par_date_et_par_modele.csv.gz", index=False)
for s in COMP_SEEDS:
    c_ = varied_world(s)["cfg"]; cfg_rows.append(dict(graine_simulation=s, **{k: (str(v) if isinstance(v, (tuple, list)) else v) for k, v in c_.items()}))
pd.DataFrame(cfg_rows).to_csv(f"{OUT_P}/configurations_simulateur_par_graine.csv", index=False)
print("Exporté dans", OUT_P, ":", len(hyp), "lignes d'hyperparamètres,", sum(len(w) for w in pred_rows), "lignes de prédictions,", len(cfg_rows), "configurations")
display(pd.DataFrame(hyp).query("horizon_j == 7 and graine == @COMP_SEEDS[0]").round(4))
# ---- cell 105 ----
# Exécuter uniquement après la comparaison complète ci-dessus
from itertools import combinations
assert (42,7) in COMP_DETAILS, 'Lancer la cellule 38 au préalable'
ref=COMP_DETAILS[(42,7)];d=ref['df_test'];ss=d.season.values;date=d.index[ss];y=d.y.values[ss]
blocks=((date-date.min()).days//14).to_numpy(); bnames=np.unique(blocks)
positions=[np.flatnonzero(blocks==k) for k in bnames]
rng=np.random.default_rng(20261129);N_BOOT=1000
rows=[]
for other in [x for x in COMP_NAMES if x!='LSTM']:
    er_a=(ref['test']['LSTM'][ss]-y)**2;er_b=(ref['test'][other][ss]-y)**2
    obs=np.sqrt(er_a.mean())-np.sqrt(er_b.mean());bt=[]
    for _ in range(N_BOOT):
        indices=np.concatenate([positions[j] for j in rng.integers(0,len(positions),len(positions))])
        bt.append(np.sqrt(er_a[indices].mean())-np.sqrt(er_b[indices].mean()))
    bt=np.array(bt);centered=bt-obs
    pval=min(1.,2*min(np.mean(centered<=-abs(obs)),np.mean(centered>=abs(obs))))
    rows.append(dict(A='LSTM',B=other,delta_rmse=obs,ic95_inf=np.quantile(bt,.025),ic95_sup=np.quantile(bt,.975),p_bilateral=max(pval,1/(N_BOOT+1))))
PAIRED=pd.DataFrame(rows).sort_values('p_bilateral').reset_index(drop=True)
m=len(PAIRED);PAIRED['p_holm']=np.maximum.accumulate(np.minimum(1,PAIRED.p_bilateral.to_numpy()*(m-np.arange(m))))
PAIRED['significatif_holm_5pct']=PAIRED.p_holm<.05
PAIRED.to_csv(f'{OUT}/comparaisons_appariees_H7.csv',index=False)
display(PAIRED.round(4))
# ---- cell 107 ----
# Exécuter après la comparaison complète; utiliser les mêmes prédictions stockées
assert (42,7) in COMP_DETAILS
from math import ceil
p=COMP_DETAILS[(42,7)];a=p['df_val'];b=p['df_test'];H=7

def q90(x):
    x=np.asarray(x,dtype=float)
    k=min(1.,np.ceil((len(x)+1)*.9)/len(x))
    return float(np.quantile(x,k,method='higher'))

CALIB_ROWS=[]
CALIB_INTERVALS={}
for name in ('LSTM','Hybride'):
    pv=np.asarray(p['val'][name]);pt=np.asarray(p['test'][name]);r_val=np.abs(a.y.values-pv)
    glob=q90(r_val)
    seas={m:q90(r_val[a.season.values==m]) for m in (False,True)}
    vint=np.r_[a.index.values,b.index.values]; all_err=np.r_[a.y.values-pv,b.y.values-pt]
    season=np.r_[a.season.values,b.season.values]
    lo={x:[] for x in ('global','saisonniere','glissante')};hi={x:[] for x in lo}
    for i,(date,pred,is_sea) in enumerate(zip(b.index,pt,b.season.values)):
        idx=len(a)+i
        age=(vint<=np.datetime64(date)-np.timedelta64(H,'D')) & (vint>np.datetime64(date)-np.timedelta64(365,'D'))
        local=all_err[age & (season==is_sea)]
        if len(local)<40:local=all_err[age]
        if len(local)<40:local=all_err[:len(a)]
        qs={'global':glob,'saisonniere':seas[bool(is_sea)],'glissante':q90(np.abs(local))}
        for k,q in qs.items():lo[k].append(pred-q);hi[k].append(pred+q)
    hot_threshold=a[a.season].tmax_m7.quantile(.95)
    truth=W0['truth'].dr_true.reindex(b.index).to_numpy()
    hydric=(truth>=W0['cfg']['TAW']*.5)
    hot=(b.tmax_m7.to_numpy()>=hot_threshold)
    conditions={'tous':np.ones(len(b),bool),'saison':b.season.values,
                'forte_chaleur':hot,'stress_hydrique_simule':hydric,
                'normal':~(hot|hydric)}
    for strat in lo:
        l=np.asarray(lo[strat]);u=np.asarray(hi[strat]);CALIB_INTERVALS[(name,strat)]=(l,u)
        for cond,mask in conditions.items():
            if mask.sum()==0:continue
            good=(b.y.values[mask]>=l[mask])&(b.y.values[mask]<=u[mask])
            CALIB_ROWS.append(dict(modele=name,strategie=strat,condition=cond,n=int(mask.sum()),
                         couverture=float(good.mean()),largeur_moyenne_mm=float((u[mask]-l[mask]).mean())))
CALIB=pd.DataFrame(CALIB_ROWS)
CALIB.to_csv(f'{OUT}/calibration_strategies_conditions_H7.csv',index=False)
display(CALIB.round(3))
# Un tracé fidèle aux prédictions de cette NOUVELLE expérience (sans substituer les chiffres de l'ancienne).
ix=b.index.year==2023
fig,ax=plt.subplots(figsize=(12,4.5));xx=b.index[ix]
ax.plot(xx,b.y.values[ix],label='besoin simulé',color='black',lw=1)
ax.plot(xx,p['test']['LSTM'][ix],label='LSTM',color='#156082',lw=.9)
lo,hi=CALIB_INTERVALS[('LSTM','glissante')]
ax.fill_between(xx,lo[ix],hi[ix],alpha=.2,color='#156082',label='90 % glissant')
ax.set(title='Prédiction et couverture — LSTM — 2023',ylabel='dose (mm / 7 j)')
ax.legend();plt.tight_layout();plt.savefig(f'{OUT}/figures/19_lstm_conformal_nouveau.png',dpi=150);plt.show()
# ---- cell 109 ----
factor=[]
for H in COMP_HORIZONS:
    for sim_seed,train_seed in [(42,s) for s in COMP_SEEDS]+[(s,42) for s in COMP_SEEDS if s!=42]:
        if sim_seed==train_seed==42:
            rec=COMP_TABLE[(COMP_TABLE.horizon_j==H)&(COMP_TABLE.graine_simulation==42)].to_dict('records')
        else:
            rec,_=comp_fit_all(comp_data(varied_world(sim_seed),H),train_seed)
        for v in rec: factor.append(dict(v,graine_simulation=sim_seed,graine_entrainement=train_seed,horizon_j=H))
        pd.DataFrame(factor).to_csv(f'{OUT}/sensibilite_checkpoint.csv',index=False)
        print(f'Sensibilité H={H}, simulation={sim_seed}, entraînement={train_seed}',flush=True)
FACTOR=pd.DataFrame(factor)
FACTOR.to_csv(f'{OUT}/sensibilite_separee.csv',index=False)
for col,fixed in [('graine_simulation','graine_entrainement'),('graine_entrainement','graine_simulation')]:
    print('Écart-type conditionnel :',col)
    display(FACTOR[FACTOR[fixed]==42].groupby(['horizon_j','modele']).RMSE_saison.std().unstack().round(3))
annual=[]
for (seed,H),det in COMP_DETAILS.items():
    d=det['df_test']
    for year in (2022,2023,2024):
        mask=(d.index.year==year)&d.season.values
        for name,pred in det['test'].items():
            annual.append(dict(graine=seed,horizon_j=H,annee=year,modele=name,RMSE_saison=rmse(d.y.values[mask],pred[mask])))
ANNUAL=pd.DataFrame(annual); ANNUAL.to_csv(f'{OUT}/resultats_par_campagne.csv',index=False)
display(ANNUAL.groupby(['horizon_j','annee','modele']).RMSE_saison.mean().unstack().round(3))
# ---- cell 111 ----
# Synthèse principale et traçabilité pour le rapport
categories={'Climatologie':'Référence','FAO-56 sans sonde':'Physique','FAO-56 + sonde':'Physique','Random Forest':'ML','XGBoost':'ML','CatBoost':'ML','LSTM':'DL','TCN':'DL','Hybride':'Hybride'}
FINAL=COMP_SUMMARY.assign(famille=COMP_SUMMARY.modele.map(categories)).sort_values(['horizon_j','RMSE_moy'])
FINAL.to_csv(f'{OUT}/TABLEAU_PRINCIPAL_RAPPORT.csv',index=False)
for H in COMP_HORIZONS:
    tab=FINAL[FINAL.horizon_j==H]; print(f'\nHorizon {H} jours — meilleur RMSE moyenne : {tab.iloc[0].modele}')
    display(tab[['famille','modele','n','RMSE_moy','RMSE_sd','MAE_moy','R2_moy','Sous_irrig_moy','Latence_moy']].round(3))
    fig,ax=plt.subplots(figsize=(10,4)); ax.barh(tab.modele,tab.RMSE_moy,xerr=tab.RMSE_sd); ax.invert_yaxis(); ax.set_xlabel('RMSE saisonnière (mm), moyenne ± écart-type'); ax.set_title(f'Comparaison — {H} jours'); savefig(f'final_comparaison_H{H}')
manifest=dict(source_meteo=WEATHER_SOURCE,empreintes=DATA_HASHES,cible='simulée',n_lignes=len(COMP_TABLE),n_graines=len(COMP_SEEDS),horizons=COMP_HORIZONS,validation_terrain=False,latence='inférence sur entrées déjà préparées; FAO: lecture des doses précalculées',repertoire=OUT)
assert len(COMP_TABLE)==5*3*9 and (FINAL.n==5).all()
with open(f'{OUT}/manifest_final.json','w',encoding='utf-8') as f: json.dump(manifest,f,ensure_ascii=False,indent=2)
print('EXÉCUTION COMPLÈTE — résultats expérimentaux exportés dans',OUT)
# ---- cell 112 ----
# 41. Robustesse statistique complémentaire
## Stabilité du classement sur les cinq graines et les trois horizons
# ---- cell 113 ----
from pathlib import Path

desktop = Path.home() / "Desktop"

dossiers = [
    desktop / "outputs",
    desktop / "OLV3" / "outputs"
]

for dossier in dossiers:
    print("\nDossier :", dossier)
    print("Existe :", dossier.exists())

    if dossier.exists():
        fichiers = list(dossier.rglob(
            "comparaison_complete_5graines_3horizons.csv"
        ))

        for fichier in fichiers:
            print("Fichier trouvé :", fichier)
# ---- cell 114 ----

import pandas as pd
import numpy as np
import matplotlib.pyplot as plt
from pathlib import Path

# 41. Robustesse statistique complémentaire

RUN = (
    Path.home() / "Desktop" / "outputs"
    / "run_20261203T083636792506Z"
)

ROBUST = pd.read_csv(
    RUN / "comparaison_complete_5graines_3horizons.csv"
)

# 1. Vérification de l'intégrité
assert len(ROBUST) == 135
assert ROBUST["RMSE_saison"].notna().all()

assert not ROBUST.duplicated(
    ["horizon_j", "graine_simulation", "modele"]
).any()

effectifs = ROBUST.groupby(
    ["horizon_j", "graine_simulation"]
).size()

assert len(effectifs) == 15
assert (effectifs == 9).all()

print("Contrôle d'intégrité : OK")
print("Nombre de résultats :", len(ROBUST))

# 2. Classement pour chaque expérience
ROBUST["rang"] = ROBUST.groupby(
    ["horizon_j", "graine_simulation"]
)["RMSE_saison"].rank(method="average")

ROBUST["victoire"] = (
    ROBUST["rang"] == 1
).astype(int)

ROBUST["top3"] = (
    ROBUST["rang"] <= 3
).astype(int)

# 3. Analyse de stabilité
STABILITE = ROBUST.groupby(
    ["horizon_j", "modele"]
).agg(
    rang_moyen=("rang", "mean"),
    rang_ecart_type=("rang", "std"),
    meilleur_rang=("rang", "min"),
    pire_rang=("rang", "max"),
    nombre_victoires=("victoire", "sum"),
    nombre_top3=("top3", "sum")
).reset_index()

STABILITE = STABILITE.sort_values(
    ["horizon_j", "rang_moyen"]
)

display(STABILITE.round(3))

# 4. Dossier d'export
DEST = RUN / "robustesse_complementaire"
DEST.mkdir(parents=True, exist_ok=True)

# 5. Graphiques par horizon
for H in [3, 7, 14]:

    tab = STABILITE[
        STABILITE.horizon_j == H
    ].sort_values("rang_moyen")

    plt.figure(figsize=(10, 5))

    plt.barh(
        tab.modele,
        tab.rang_moyen,
        xerr=tab.rang_ecart_type,
        capsize=4,
        color="steelblue"
    )

    plt.gca().invert_yaxis()
    plt.xlabel("Rang moyen (plus faible = meilleur)")
    plt.title(f"Stabilité du classement - {H} jours")
    plt.tight_layout()

    plt.savefig(
        DEST / f"stabilite_H{H}.png",
        dpi=200,
        bbox_inches="tight"
    )

    plt.show()

# 6. Export du tableau
STABILITE.to_csv(
    DEST / "stabilite_classement.csv",
    index=False
)

print("Analyse de stabilité terminée.")
print("Résultats sauvegardés dans :", DEST)

# ---- cell 115 ----
from pathlib import Path

desktop = Path.home() / "Desktop"

chemins = [
    desktop / "outputs",
    desktop / "OLV3" / "outputs"
]

for chemin in chemins:
    print("\nDossier :", chemin)

    if chemin.exists():
        print("Dossier trouvé")
        for fichier in chemin.iterdir():
            print(fichier.name)
    else:
        print("Dossier introuvable")
# ---- cell 116 ----
from pathlib import Path

RUN = Path.home() / "Desktop" / "outputs" / "run_20261203T083636792506Z"

print("Dossier existe :", RUN.exists())

if RUN.exists():
    for fichier in RUN.iterdir():
        print(fichier.name)
# ---- cell 117 ----
import pandas as pd

fichier = RUN / "comparaison_complete_5graines_3horizons.csv"

if fichier.exists():
    COMP_TABLE = pd.read_csv(fichier)

    print("Résultats chargés avec succès")
    print("Dimensions :", COMP_TABLE.shape)
    print("Graines :", COMP_TABLE["graine_simulation"].unique())
    print("Horizons :", COMP_TABLE["horizon_j"].unique())

    display(COMP_TABLE.head())
else:
    print("Fichier introuvable :", fichier)
# ---- cell 118 ----
# 42. Comparaisons statistiques multi-graines et multi-horizons
# ---- cell 119 ----

import pandas as pd
import numpy as np

from pathlib import Path
from itertools import combinations
from scipy.stats import friedmanchisquare, wilcoxon

# Chargement des résultats sauvegardés
RUN = (
    Path.home() / "Desktop" / "outputs"
    / "run_20261203T083636792506Z"
)

ROBUST = pd.read_csv(
    RUN / "comparaison_complete_5graines_3horizons.csv"
)

DEST = RUN / "robustesse_complementaire"
DEST.mkdir(parents=True, exist_ok=True)

# Correction de Holm
def holm_correction(p_values):

    p = np.asarray(p_values, dtype=float)
    m = len(p)

    ordre = np.argsort(p)

    ajustees = np.maximum.accumulate(
        (m - np.arange(m)) * p[ordre]
    )

    resultat = np.empty(m)
    resultat[ordre] = np.minimum(ajustees, 1)

    return resultat

friedman_rows = []
pairwise_rows = []

# Modèles principaux à comparer
MODELES = ["LSTM", "TCN", "Hybride"]

for H in [3, 7, 14]:

    print(f"\n=== Horizon {H} jours ===")

    tab = ROBUST[
        ROBUST["horizon_j"] == H
    ].pivot(
        index="graine_simulation",
        columns="modele",
        values="RMSE_saison"
    ).sort_index()

    assert tab.shape == (5, 9)
    assert not tab.isna().any().any()

    # 1. Test global de Friedman
    stat, p = friedmanchisquare(
        *[tab[col].values for col in tab.columns]
    )

    friedman_rows.append({
        "horizon_j": H,
        "statistique": stat,
        "p_value": p,
        "nombre_repetitions": len(tab),
        "nombre_modeles": len(tab.columns)
    })

    # 2. Comparaisons appariées
    for A, B in combinations(MODELES, 2):

        a = tab[A].values
        b = tab[B].values

        differences = a - b

        if np.all(differences == 0):
            stat_w, p_w = 0.0, 1.0
        else:
            stat_w, p_w = wilcoxon(
                a,
                b,
                alternative="two-sided",
                method="exact"
            )

        pairwise_rows.append({
            "horizon_j": H,
            "modele_A": A,
            "modele_B": B,
            "RMSE_A": a.mean(),
            "RMSE_B": b.mean(),
            "difference_moyenne": differences.mean(),
            "difference_mediane": np.median(differences),
            "victoires_A": int((differences < 0).sum()),
            "victoires_B": int((differences > 0).sum()),
            "egalites": int((differences == 0).sum()),
            "statistique_W": stat_w,
            "p_value": p_w
        })

# 3. Synthèse Friedman
FRIEDMAN = pd.DataFrame(friedman_rows)

FRIEDMAN["p_value_Holm"] = holm_correction(
    FRIEDMAN["p_value"]
)

# 4. Synthèse Wilcoxon
PAIRWISE = pd.DataFrame(pairwise_rows)

PAIRWISE["p_value_Holm"] = holm_correction(
    PAIRWISE["p_value"]
)

PAIRWISE["significatif_5pct"] = (
    PAIRWISE["p_value_Holm"] < 0.05
)

# 5. Affichage
print("\n=== TEST GLOBAL DE FRIEDMAN ===")
display(FRIEDMAN.round(6))

print("\n=== COMPARAISONS APPARIEES ===")
display(PAIRWISE.round(6))

# 6. Export des résultats
FRIEDMAN.to_csv(
    DEST / "friedman_multi_horizons.csv",
    index=False
)

PAIRWISE.to_csv(
    DEST / "wilcoxon_multi_horizons.csv",
    index=False
)

print("\nAnalyse statistique terminée.")
print("Résultats sauvegardés dans :", DEST)

# ---- cell 120 ----
# 43. Vérification des artefacts expérimentaux
# ---- cell 121 ----
from pathlib import Path
import json

RUN = (
    Path.home() / "Desktop" / "outputs"
    / "run_20261203T083636792506Z"
)

print("=== FICHIERS EXPERIMENTAUX ===")

for fichier in sorted(RUN.iterdir()):
    if fichier.is_file():
        print(
            fichier.name,
            "|",
            round(fichier.stat().st_size / 1024, 2),
            "Ko"
        )

print("\n=== MODELES SAUVEGARDES ===")

models_dir = RUN / "models"

if models_dir.exists():
    for fichier in sorted(models_dir.rglob("*")):
        if fichier.is_file():
            print(fichier.relative_to(RUN))

print("\n=== MANIFESTE EXPERIMENTAL ===")

manifest = RUN / "manifest_final.json"

if manifest.exists():
    with open(manifest, encoding="utf-8") as f:
        contenu = json.load(f)

    print(json.dumps(
        contenu,
        indent=2,
        ensure_ascii=False
    ))

print("\nCOMP_DETAILS en mémoire :",
      "COMP_DETAILS" in globals())
# ---- cell 122 ----
import json
from pathlib import Path

RUN = (
    Path.home() / "Desktop" / "outputs"
    / "run_20261203T083636792506Z"
)

for nom in ["results.json", "config.json"]:

    print(f"\n=== {nom} ===")

    with open(RUN / nom, encoding="utf-8") as f:
        data = json.load(f)

    if isinstance(data, dict):
        for cle, valeur in data.items():

            if isinstance(valeur, (list, dict)):
                print(
                    cle,
                    "| Type :", type(valeur).__name__,
                    "| Taille :", len(valeur)
                )

                if isinstance(valeur, dict):
                    print("  Sous-clés :", list(valeur.keys())[:20])

                elif len(valeur) > 0:
                    print("  Exemple :", str(valeur[0])[:300])

            else:
                print(cle, ":", str(valeur)[:200])
    else:
        print("Type :", type(data).__name__)
        print("Taille :", len(data))
# ---- cell 123 ----
# 45. Analyse du changement de distribution
## Comparaison des périodes Train, Validation et Test
# ---- cell 124 ----

import pandas as pd
import numpy as np
import matplotlib.pyplot as plt
import json
from pathlib import Path

# Récupération des résultats existants
RUN = (
    Path.home() / "Desktop" / "outputs"
    / "run_20261203T083636792506Z"
)

with open(RUN / "results.json", encoding="utf-8") as f:
    RESULTS = json.load(f)

DRIFT = pd.DataFrame(RESULTS["distributions"])

DEST = RUN / "analyse_drift"
DEST.mkdir(parents=True, exist_ok=True)

print("=== DISTRIBUTIONS DES DONNEES ===")
display(DRIFT.round(4))

# Comparaison des moyennes
MOYENNES = DRIFT.pivot(
    index="variable",
    columns="ensemble",
    values="moyenne"
)

print("\n=== COMPARAISON DES MOYENNES ===")
display(MOYENNES.round(4))

# Analyse du test Kolmogorov-Smirnov
KS = DRIFT[
    DRIFT["KS_vs_train"].notna()
].copy()

KS["derive_significative_brute"] = KS["p_KS"] < 0.05

print("\n=== DETECTION DE LA DERIVE VS TRAIN ===")

display(
    KS[
        [
            "variable",
            "ensemble",
            "KS_vs_train",
            "p_KS",
            "derive_significative_brute"
        ]
    ].round(6)
)

# Visualisation des distributions résumées
for variable in DRIFT["variable"].unique():

    tab = DRIFT[
        DRIFT["variable"] == variable
    ]

    plt.figure(figsize=(7, 4))

    plt.bar(
        tab["ensemble"],
        tab["moyenne"],
        yerr=tab["ecart_type"],
        capsize=5,
        color="steelblue"
    )

    plt.title(f"Evolution de la variable : {variable}")
    plt.ylabel(variable)
    plt.xlabel("Partition temporelle")
    plt.tight_layout()

    plt.savefig(
        DEST / f"drift_{variable}.png",
        dpi=200,
        bbox_inches="tight"
    )

    plt.show()
    plt.close()

# Export des résultats
DRIFT.to_csv(
    DEST / "distributions_completes.csv",
    index=False
)

KS.to_csv(
    DEST / "analyse_KS.csv",
    index=False
)

MOYENNES.to_csv(
    DEST / "comparaison_moyennes.csv"
)

print("\nAnalyse de distribution terminée.")
print("Résultats sauvegardés dans :", DEST)

# ---- cell 125 ----
# 46. Analyse comparative de la calibration en conditions extrêmes
# ---- cell 126 ----

import pandas as pd
from pathlib import Path

RUN = (
    Path.home() / "Desktop" / "outputs"
    / "run_20261203T083636792506Z"
)

CALIBRATION = pd.read_csv(
    RUN / "calibration_strategies_conditions_H7.csv"
)

print("=== DIMENSIONS ===")
print(CALIBRATION.shape)

print("\n=== COLONNES ===")
print(CALIBRATION.columns.tolist())

print("\n=== RESULTATS DE CALIBRATION ===")
display(CALIBRATION)

print("\n=== DONNEES MANQUANTES ===")
display(CALIBRATION.isna().sum())

print("\n=== CONDITIONS EXPERIMENTALES ===")

for col in CALIBRATION.select_dtypes(
    include=["object", "string"]
).columns:
    print(col, ":", CALIBRATION[col].unique())

# ---- cell 127 ----

import pandas as pd
import matplotlib.pyplot as plt
from pathlib import Path

RUN = (
    Path.home() / "Desktop" / "outputs"
    / "run_20261203T083636792506Z"
)

CAL = pd.read_csv(
    RUN / "calibration_strategies_conditions_H7.csv"
)

DEST = RUN / "calibration_complementaire"
DEST.mkdir(parents=True, exist_ok=True)

# Indicateurs complémentaires
CAL["couverture_pct"] = CAL["couverture"] * 100

CAL["ecart_objectif_pp"] = (
    CAL["couverture_pct"] - 90
)

CAL["observations_couvertes"] = (
    CAL["couverture"] * CAL["n"]
).round().astype(int)

CAL["observations_non_couvertes"] = (
    CAL["n"] - CAL["observations_couvertes"]
)

# Comparaison avec la calibration globale
BASE = CAL[
    CAL["strategie"] == "global"
][[
    "modele", "condition",
    "couverture_pct",
    "largeur_moyenne_mm"
]].rename(columns={
    "couverture_pct": "couverture_reference",
    "largeur_moyenne_mm": "largeur_reference"
})

CAL = CAL.merge(
    BASE,
    on=["modele", "condition"],
    validate="many_to_one"
)

CAL["gain_couverture_pp"] = (
    CAL["couverture_pct"]
    - CAL["couverture_reference"]
)

CAL["variation_largeur_pct"] = (
    CAL["largeur_moyenne_mm"]
    / CAL["largeur_reference"] - 1
) * 100

print("=== COMPROMIS COUVERTURE-LARGEUR ===")

display(CAL[[
    "modele",
    "strategie",
    "condition",
    "n",
    "couverture_pct",
    "largeur_moyenne_mm",
    "gain_couverture_pp",
    "variation_largeur_pct",
    "observations_non_couvertes"
]].round(3))

# Graphiques
for condition in ["saison", "forte_chaleur"]:

    tab = CAL[CAL["condition"] == condition]

    fig, axes = plt.subplots(1, 2, figsize=(13, 5))

    couverture = tab.pivot(
        index="strategie",
        columns="modele",
        values="couverture_pct"
    ).reindex(["global", "saisonniere", "glissante"])

    largeur = tab.pivot(
        index="strategie",
        columns="modele",
        values="largeur_moyenne_mm"
    ).reindex(["global", "saisonniere", "glissante"])

    couverture.plot(
        kind="bar", ax=axes[0], rot=0
    )

    axes[0].axhline(
        90, color="red", linestyle="--",
        label="Objectif 90 %"
    )

    axes[0].set_ylim(0, 100)
    axes[0].set_ylabel("Couverture empirique (%)")
    axes[0].legend()

    largeur.plot(
        kind="bar", ax=axes[1], rot=0
    )

    axes[1].set_ylabel("Largeur moyenne (mm)")

    fig.suptitle(
        f"Comparaison de calibration : {condition}"
    )

    plt.tight_layout()

    plt.savefig(
        DEST / f"calibration_{condition}.png",
        dpi=200,
        bbox_inches="tight"
    )

    plt.show()
    plt.close()

# Export
CAL.to_csv(
    DEST / "compromis_couverture_largeur.csv",
    index=False
)

print("Analyse terminée.")
print("Résultats sauvegardés dans :", DEST)

# ---- cell 128 ----
# 48. Analyse des performances agronomiques
## Consommation d'eau et stress hydrique
# ---- cell 129 ----

import pandas as pd
import json
import matplotlib.pyplot as plt
from pathlib import Path

RUN = (
    Path.home() / "Desktop" / "outputs"
    / "run_20261203T083636792506Z"
)

with open(RUN / "results.json", encoding="utf-8") as f:
    RESULTS = json.load(f)

AGRO = pd.DataFrame(RESULTS["closed_loop"])

DEST = RUN / "validation_agronomique"
DEST.mkdir(parents=True, exist_ok=True)

print("=== RESULTATS AGRONOMIQUES SIMULES ===")
display(AGRO)

print("\n=== COLONNES DISPONIBLES ===")
print(AGRO.columns.tolist())

print("\n=== MODELES EVALUES ===")
print(AGRO["modele"].tolist())

# Visualisation des indicateurs agronomiques
indicateurs = {
    "eau_m3ha": "Consommation d'eau (m³/ha)",
    "jours_stress": "Nombre moyen de jours de stress",
    "deficit_max": "Déficit hydrique maximal (mm)",
    "episodes": "Nombre moyen d'épisodes de stress"
}

for variable, titre in indicateurs.items():

    tab = AGRO.sort_values(variable)

    plt.figure(figsize=(11, 5))

    plt.barh(
        tab["modele"],
        tab[variable],
        color="steelblue"
    )

    plt.gca().invert_yaxis()
    plt.xlabel(titre)
    plt.title(titre + " - Simulation agronomique")
    plt.tight_layout()

    plt.savefig(
        DEST / f"{variable}.png",
        dpi=200,
        bbox_inches="tight"
    )

    plt.show()
    plt.close()

AGRO.to_csv(
    DEST / "resultats_agronomiques.csv",
    index=False
)

print("\nAnalyse agronomique terminée.")
print("Résultats sauvegardés dans :", DEST)

# ---- cell 130 ----

# ---- cell 133 ----
# III-1. Configuration, méthodes exécutées, provenance et disponibilité des variables, test anti-fuite
import json, platform
from scipy.stats import t as student_t, wilcoxon
assert HAS_XGB, "XGBoost est requis pour la partie III"
P3_SEEDS = list(COMP_SEEDS)              # 42, 123, 2024, 7, 99 (identiques au protocole principal)
P3_HORIZONS = list(COMP_HORIZONS)
P3_H = 7
P3_BOOT = 1000
P3_TOLS = [0.5, 1.0, 1.5, 2.0]            # tolérances de sous-dose, en multiples de H (mm par jour d'horizon) ; 1.5 -> 10.5 mm à 7 jours
PHY = ["fao_dr", "fao_H", "fao_probe_H"]
if os.environ.get("OLV3_P3_QUICK", "0") == "1":            # essai rapide de débogage uniquement
    P3_SEEDS, P3_HORIZONS, P3_BOOT = P3_SEEDS[:int(os.environ.get("OLV3_P3_NSEEDS", "2"))], [7], 200
OUT3 = f"{OUT}/partie3_remarques"; os.makedirs(OUT3, exist_ok=True)
print("Graines :", P3_SEEDS, "| horizons :", P3_HORIZONS, "| sortie :", OUT3)

def _v(m):
    try: return __import__(m).__version__
    except Exception: return "non installé"
gbn = globals().get("GB_NAME", "XGBoost")
P3_METHODES = pd.DataFrame([
    dict(methode="FAO-56 sans sonde", famille="Physique", implementation="bilan FAO-56 du notebook", executee=True, cible="—", entrees="météo ≤ t, prévisions synthétiques"),
    dict(methode="FAO-56 + sonde", famille="Physique", implementation="bilan FAO-56 recalé sur la dernière mesure de sonde", executee=True, cible="—", entrees="sonde simulée, prévisions synthétiques"),
    dict(methode="Climatologie", famille="Référence", implementation="moyenne de y par jour de l'année (±7 j)", executee=True, cible="dose simulée", entrees="jour de l'année"),
    dict(methode="Random Forest", famille="ML", implementation=f"sklearn {_v('sklearn')}", executee=True, cible="dose simulée", entrees="fenêtre 14 j aplatie + variables statiques"),
    dict(methode="XGBoost direct", famille="ML", implementation=f"xgboost {_v('xgboost')} (hist)", executee=True, cible="dose simulée", entrees="fenêtre 14 j aplatie + variables statiques"),
    dict(methode="XGBoost direct enrichi", famille="ML", implementation=f"xgboost {_v('xgboost')} (hist)", executee=True, cible="dose simulée", entrees="mêmes entrées que le résiduel : + fao_dr, fao_H, fao_probe_H"),
    dict(methode="Boosting résiduel (hybride)", famille="Hybride", implementation=f"xgboost {_v('xgboost')} (hist)", executee=True, cible="dose simulée − FAO-56 recalé ; prédiction = FAO-56 recalé + correction", entrees="mêmes entrées que le direct enrichi"),
    dict(methode="CatBoost", famille="ML", implementation=f"catboost {_v('catboost')}", executee=bool(globals().get("HAS_CB")), cible="dose simulée", entrees="fenêtre 14 j aplatie + variables statiques"),
    dict(methode="LSTM", famille="DL séquentiel", implementation=f"PyTorch {_v('torch')} (CPU)", executee=bool(HAS_TORCH), cible="dose simulée", entrees="séquence de 14 j (6 variables) + variables statiques"),
    dict(methode="TCN", famille="DL séquentiel", implementation=f"PyTorch {_v('torch')} (CPU)", executee=bool(HAS_TORCH), cible="dose simulée", entrees="séquence de 14 j (6 variables) + variables statiques"),
    dict(methode="HistGradientBoosting (repli partie I)", famille="ML", implementation=f"sklearn {_v('sklearn')}", executee=(gbn == "HistGradientBoosting"), cible="dose simulée", entrees="repli si XGBoost est absent ; non utilisé dans les tableaux"),
    dict(methode="MLP sur fenêtre aplatie (repli partie I)", famille="Réseau non séquentiel", implementation="sklearn MLPRegressor", executee=(not HAS_TORCH), cible="dose simulée", entrees="repli si PyTorch est absent ; ne traite pas la séquence"),
])
P3_METHODES.to_csv(f"{OUT3}/methodes_executees.csv", index=False)
print(f"Python {platform.python_version()} | numpy {np.__version__} | pandas {pd.__version__}")
display(P3_METHODES[["methode", "famille", "implementation", "executee"]])

# --- disponibilité des variables à la date d'émission de la recommandation
era = [c for c in W0["ML"] if c.endswith("_lag5")]
rows = []
def add(vs, groupe, dispo, source, statut):
    for v in vs: rows.append(dict(variable=v, groupe=groupe, disponible_a_la_date_emission=dispo, source=source, statut=statut))
add(BASE_FEATS, "météo passée et du jour", "oui (information ≤ t)", "NASA POWER ; ET0 Penman-Monteith calculée", "observé réel (historique)")
add(FC_FEATS, "prévisions météo sur l'horizon H", "oui, en tant que prévision émise à t", "observations futures NASA POWER perturbées (bruit croissant avec l'échéance, pluies oubliées ou annoncées à tort)", "SYNTHÉTIQUE (aucune prévision archivée)")
add(PROBE_FEATS, "sonde d'humidité", "oui (dernière mesure valide ≤ t ; âge en jours)", "déficit racinaire du simulateur + bruit gaussien + pannes", "SIMULÉ (observation directe d'un déficit, pas de conversion humidité → déficit)")
add(era, "réanalyse ERA5-Land", "oui (décalée de 5 jours)", "Open-Meteo Archive", "observé réel (réanalyse)")
add(["fao_dr"], "bilan FAO-56 sans sonde", "oui", "bilan FAO-56 sur météo ≤ t", "calculé")
add(["fao_H", "fao_probe_H"], "dose FAO-56 (sans / avec recalage sonde)", "oui", "bilan FAO-56 + prévisions synthétiques", "calculé (hérite du caractère synthétique des prévisions)")
add(["y (cible)"], "dose de référence", "non : évaluée a posteriori", "simulateur de bilan hydrique (déficit réel futur − 20 mm, / efficience 0,9)", "SIMULÉE → expérience semi-synthétique")
P3_DISPO = pd.DataFrame(rows); P3_DISPO.to_csv(f"{OUT3}/disponibilite_variables.csv", index=False)
display(P3_DISPO[["variable", "disponible_a_la_date_emission", "statut"]].drop_duplicates("statut"))

def p3_check_no_future(W, n=6, seed=11):
    """Modifie toute la météo après t : les variables de la date t ne doivent pas bouger."""
    r = np.random.default_rng(seed); idx = W["wx"].index; dates = idx[(idx > "2008-01-01") & (idx < "2024-06-01")]; mx = 0.0
    cols = BASE_FEATS + ["fao_dr"]
    for t in r.choice(dates, n, replace=False):
        t = pd.Timestamp(t); w2 = W["wx"].copy(); fut = w2.index > t
        for c in ("tmean", "tmax", "tmin", "p", "et0", "rh", "u2", "rs"): w2.loc[fut, c] = w2.loc[fut, c]*1.7 + 1.0
        d2 = daily_features(w2, W["truth"], fao56_state(w2))
        mx = max(mx, float(np.abs(d2.loc[t, cols].values.astype(float) - W["daily"].loc[t, cols].values.astype(float)).max()))
    return mx
mx = p3_check_no_future(W0)
print(f"Test d'indépendance au futur (météo ≥ t+1 modifiée) : écart max = {mx:.2e} ->", "OK" if mx < 1e-9 else "ÉCHEC")
assert mx < 1e-9
print("Partitions : train ≤ 2018-12-17 | val 2019-01-01 → 2021-12-17 | test ≥ 2022-01-01 (purge de 14 jours, contrôlée dans comp_data).")
# ---- cell 135 ----
# III-2. Outils communs : matrices identiques à comp_data, quatre modèles à budget égal, métriques de risque, bootstrap par blocs
def p3_hist_static(world, frame):
    hist = np.stack([world["daily"][COMP_SEQ].shift(k).reindex(frame.index).to_numpy(dtype=np.float32)
                     for k in range(COMP_LEN - 1, -1, -1)], axis=1)
    static = frame[world["ML"]].to_numpy(dtype=np.float32)
    assert np.isfinite(hist).all() and np.isfinite(static).all(), "Historique/variables manquants"
    return hist, static

def p3_stats(world, a):
    h0, s0 = p3_hist_static(world, a); phy = a[PHY].to_numpy(dtype=np.float32)
    return dict(hm=h0.reshape(-1, h0.shape[-1]).mean(0), hs=h0.reshape(-1, h0.shape[-1]).std(0) + 1e-6,
                sm=s0.mean(0), ss=s0.std(0) + 1e-6, pm=phy.mean(0), ps=phy.std(0) + 1e-6)

def p3_matrix(world, frame, st):
    h, s = p3_hist_static(world, frame)
    hn = ((h - st["hm"])/st["hs"]).astype(np.float32); sn = ((s - st["sm"])/st["ss"]).astype(np.float32)
    xf = np.hstack([hn.reshape(len(hn), -1), sn]).astype(np.float32)
    phy = frame[PHY].to_numpy(dtype=np.float32)
    xh = np.hstack([xf, ((phy - st["pm"])/st["ps"]).astype(np.float32)])
    return xf, xh

def p3_pack(world, H):
    d = build_dataset_p(world, H)
    a, b, c = (d[d.split == q] for q in ("train", "val", "test"))
    assert len(a) and len(b) and len(c)
    assert (a.index.max() + pd.Timedelta(days=HMAX)) < b.index.min() and (b.index.max() + pd.Timedelta(days=HMAX)) < c.index.min()
    st = p3_stats(world, a); M = [p3_matrix(world, f, st) for f in (a, b, c)]
    return dict(df=(a, b, c), x=[m[0] for m in M], xhy=[m[1] for m in M], st=st, world=world, H=H)

# --- trois boosting : même famille (XGBoost hist), mêmes lignes, mêmes bornes de dose, même budget (4 essais, mêmes tirages d'hyperparamètres)
def p3_gbpars(seed):
    return list(ParameterSampler({"max_depth": [3, 5, 7], "learning_rate": [.03, .06, .1], "min_child_weight": [5, 10]}, n_iter=COMP_TRIALS, random_state=seed))

def p3_fitx(xa, xb, ya, yb, seed, H, offset_b=None):
    pars = p3_gbpars(seed); models, scores = [], []; off = 0 if offset_b is None else offset_b
    for p in pars:
        m = xgb.XGBRegressor(n_estimators=360, tree_method="hist", random_state=seed, n_jobs=COMP_N_JOBS, subsample=.85,
                             colsample_bytree=.85, reg_lambda=1.0, early_stopping_rounds=20, **p)
        m.fit(xa, ya, eval_set=[(xb, yb)], verbose=False); models.append(m)
        scores.append(rmse(yb + off, clipH(m.predict(xb) + off, H)))
    j = int(np.argmin(scores))
    return models[j], dict(params=pars[j], best_iteration=int(models[j].best_iteration), RMSE_val=float(scores[j]))

def p3_fit_models(pack, seed, val=None):
    """val = (frame, x, xhy) pour régler sur un autre jeu que la validation standard (section III-9)."""
    a, b, c = pack["df"]; xa, xb, xc = pack["x"]; ha, hb, hc = pack["xhy"]; H = pack["H"]
    if val is not None: b, xb, hb = val
    md, i1 = p3_fitx(xa, xb, a.y.values, b.y.values, seed, H)                                         # direct : entrées du protocole principal
    me, i2 = p3_fitx(ha, hb, a.y.values, b.y.values, seed, H)                                         # direct enrichi : + variables FAO-56
    mr, i3 = p3_fitx(ha, hb, a.y.values - a.fao_probe_H.values, b.y.values - b.fao_probe_H.values, seed, H, offset_b=b.fao_probe_H.values)  # résiduel
    return dict(direct=md, enrichi=me, residuel=mr, info={"XGBoost direct": i1, "XGBoost direct enrichi": i2, "Boosting résiduel": i3})

def p3_predict(mods, frame, x, xh, H):
    return {"FAO-56 sans sonde": clipH(frame.fao_H.values, H), "FAO-56 + sonde": clipH(frame.fao_probe_H.values, H),
            "XGBoost direct": clipH(mods["direct"].predict(x), H), "XGBoost direct enrichi": clipH(mods["enrichi"].predict(xh), H),
            "Boosting résiduel": clipH(frame.fao_probe_H.values + mods["residuel"].predict(xh), H)}

# --- métriques de risque (lignes de saison ; sous-dose = dose recommandée inférieure à la dose de référence)
def p3_metrics(frame, pred, H, mask=None, taw=85.0):
    s = frame.season.values if mask is None else mask
    y = frame.y.values[s]; p = np.asarray(pred)[s]; e = p - y; short = np.maximum(y - p, 0.0)
    over = np.maximum(e, 0.0); tol_stress = (0.5*taw - D_TARGET)/EFF                # sous-dose (dose brute) qui fait entrer le simulateur en stress
    out = dict(n=int(len(y)), RMSE=float(np.sqrt(np.mean(e**2))), MAE=float(np.mean(np.abs(e))), Biais=float(e.mean()),
               Sur_irrig_mm=float(over.mean()), Ecart_identite_sur=float(abs(over.mean() - (np.mean(np.abs(e)) + e.mean())/2)))
    for k in P3_TOLS: out[f"Sous_{k:g}H_%"] = float(100*np.mean(short > k*H))
    risk = short > 1.5*H
    out.update({"Gravite_sous_doses_risquees_mm": float(short[risk].mean()) if risk.any() else 0.0, "Penurie_moy_mm": float(short.mean()),
                "Penurie_P90_mm": float(np.quantile(short, .9)), "Penurie_max_mm": float(short.max()),
                "Sous_stress_simule_%": float(100*np.mean(short > tol_stress))})
    return out

def p3_agg(df, by, cols):
    g = df.groupby(by)[cols]; m, s, n = g.mean(), g.std(), g.count().iloc[:, 0]
    half = s.mul(student_t.ppf(.975, np.maximum(n.values - 1, 1)), axis=0).div(np.sqrt(n.values), axis=0)
    out = m.add_suffix("_moy").join(s.add_suffix("_sd")).join(half.add_suffix("_IC95")); out["n_graines"] = n
    return out.reset_index()

# --- bootstrap apparié par blocs calendaires de 14 jours, sur les dates communes à tous les modèles
def p3_block_boot(frame, preds, H, mask, pairs, B=None, seed=20261201, block=14):
    B = B or P3_BOOT; dates = frame.index[mask]; y = frame.y.values[mask]
    blk = ((dates - dates.min()).days//block).to_numpy(); ub, inv = np.unique(blk, return_inverse=True); K = len(ub)
    counts = np.random.default_rng(seed).multinomial(K, np.ones(K)/K, size=B).astype(float)
    def bsum(v): return np.bincount(inv, weights=v, minlength=K)
    S = {}
    for m, p in preds.items():
        pm = np.asarray(p)[mask]; e = pm - y; sh = np.maximum(y - pm, 0)
        S[m] = dict(n=bsum(np.ones_like(e)), se=bsum(e**2), sur=bsum(np.maximum(e, 0)), risk=bsum((sh > 1.5*H).astype(float)), short=bsum(sh))
    def metr(m, w):
        n = w @ S[m]["n"]
        return dict(RMSE=np.sqrt(w @ S[m]["se"]/n), Sur_irrig_mm=(w @ S[m]["sur"])/n, **{"Sous_1.5H_%": 100*(w @ S[m]["risk"])/n}, Penurie_moy_mm=(w @ S[m]["short"])/n)
    ones = np.ones((1, K)); rows = []
    for A, Bm in pairs:
        oa, ob = metr(A, ones), metr(Bm, ones); ba, bb = metr(A, counts), metr(Bm, counts)
        for k in oa:
            d = ba[k] - bb[k]; lo, hi = np.percentile(d, [2.5, 97.5])
            rows.append(dict(A=A, B=Bm, metrique=k, diff_obs=float(oa[k][0] - ob[k][0]), IC95_inf=float(lo), IC95_sup=float(hi), IC_exclut_0=bool(lo > 0 or hi < 0), n_blocs=K, n_dates=int(mask.sum())))
    return rows


# --- variantes de monde (sonde et prévisions dégradées) et jeu de test complet (lignes bloquées incluses)
def p3_variant(W, noise_mult=None, out_p=None, out_len=None, fc_mult=None):
    W2 = dict(W)
    if noise_mult is not None or out_p is not None:
        r = np.random.default_rng(W["seed"] + 777)
        pr, age = make_probe(W["truth"].dr_true.values, r, noise=W["cfg"]["probe_noise"]*(noise_mult or 1.0), out_p=out_p or 0.02, out_len=out_len or (1, 7))
        tr = W["truth"].copy(); tr["probe_dr"] = pr; tr["probe_age"] = age
        W2["truth"] = tr; W2["daily"] = daily_features(W["wx"], tr, W["DRB"], OM)
    if fc_mult is not None:
        FE_, FP_, KC_, Y_ = make_forecasts_p(W["wx"], W["seed"] + 2, W2["truth"], W["cfg"]["fc_noise"]*fc_mult, W["cfg"]["d_target"])
        assert np.allclose(Y_, W["Y"], equal_nan=True), "la cible ne doit pas dépendre de l'erreur de prévision"
        W2.update(FE=FE_, FP=FP_, KC=KC_, Y=Y_, PROJ=fao56_projection(W["DRB"], FE_, FP_, KC_, W["cfg"]["d_target"]))
    return W2

def p3_frame_all(world, H, st):
    d = build_dataset_p(world, H, keep_blocked=True); c = d[d.split == "test"]; xf, xh = p3_matrix(world, c, st)
    return c, xf, xh
print("Outils de la partie III définis.")
# ---- cell 137 ----
P3_ROWS, P3_DET, P3_HYP, P3_PRED = [], {}, [], []
t0 = time.time()
for seed in P3_SEEDS:
    world = varied_world(seed)
    for H in P3_HORIZONS:
        pack = p3_pack(world, H); mods = p3_fit_models(pack, seed); a, b, c = pack["df"]
        pred = p3_predict(mods, c, pack["x"][2], pack["xhy"][2], H); pval = p3_predict(mods, b, pack["x"][1], pack["xhy"][1], H)
        P3_DET[(seed, H, "nominal")] = dict(pack=pack, models=mods, test=pred, val=pval)
        for m, pr in pred.items(): P3_ROWS.append(dict(graine=seed, horizon_j=H, scenario="nominal", modele=m, **p3_metrics(c, pr, H, taw=world["cfg"]["TAW"])))
        for m, inf in mods["info"].items(): P3_HYP.append(dict(graine=seed, horizon_j=H, modele=m, n_essais=COMP_TRIALS, **{f"hp_{k}": v for k, v in inf["params"].items()}, best_iteration=inf["best_iteration"], RMSE_validation=inf["RMSE_val"]))
        w = pd.DataFrame({"date": c.index, "graine": seed, "horizon_j": H, "scenario": "nominal", "saison": c.season.values, "y": c.y.values})
        for m, pr in pred.items(): w[f"pred_{m}"] = pr
        P3_PRED.append(w)
    print(f"graine {seed} : ok ({time.time() - t0:.0f} s)", flush=True)
P3_TAB = pd.DataFrame(P3_ROWS); P3_TAB.to_csv(f"{OUT3}/comparaison_controlee_par_graine.csv", index=False)
cols = ["RMSE", "MAE", "Biais", "Sur_irrig_mm", "Sous_1H_%", "Sous_1.5H_%", "Sous_2H_%", "Gravite_sous_doses_risquees_mm", "Penurie_moy_mm", "Penurie_P90_mm", "Sous_stress_simule_%"]
P3_SYN = p3_agg(P3_TAB, ["horizon_j", "scenario", "modele"], cols); P3_SYN.to_csv(f"{OUT3}/comparaison_controlee_synthese.csv", index=False)
order = ["FAO-56 sans sonde", "FAO-56 + sonde", "XGBoost direct", "XGBoost direct enrichi", "Boosting résiduel"]
for H in P3_HORIZONS:
    t = P3_SYN[(P3_SYN.horizon_j == H)].set_index("modele").loc[order]
    print(f"\nH = {H} j — moyenne sur {len(P3_SEEDS)} graines (± IC95 % t de Student)")
    display(pd.DataFrame({"RMSE": t.RMSE_moy.round(3), "±": t.RMSE_IC95.round(3), "Biais": t.Biais_moy.round(2), "Sous>1,5H %": t["Sous_1.5H_%_moy"].round(2),
                          "Gravité mm": t.Gravite_sous_doses_risquees_mm_moy.round(2), "P90 pénurie": t.Penurie_P90_mm_moy.round(2), "Sur-irrig mm": t.Sur_irrig_mm_moy.round(2)}))
# contrôle de reproductibilité : le XGBoost direct doit retrouver le XGBoost du protocole principal
if "COMP_TABLE" in globals():
    cmp = P3_TAB[P3_TAB.modele == "XGBoost direct"].merge(COMP_TABLE[COMP_TABLE.modele == "XGBoost"][["graine_simulation", "horizon_j", "RMSE_saison"]],
                                                          left_on=["graine", "horizon_j"], right_on=["graine_simulation", "horizon_j"])
    dmax = float((cmp.RMSE - cmp.RMSE_saison).abs().max())
    print(f"Écart max |RMSE XGBoost direct (partie III) − RMSE XGBoost (protocole principal)| = {dmax:.4f} mm")
    if dmax > 0.05: print("⚠ écart > 0,05 mm : vérifier la version de xgboost (les arbres ne sont pas garantis identiques d'une version à l'autre).")
# ---- cell 139 ----
rows = []
for seed in P3_SEEDS:
    cf = dict(varied_world(seed)["cfg"]); taw = cf["TAW"]; tol_stress = (0.5*taw - D_TARGET)/EFF; sig = cf["probe_noise"]/EFF
    rows.append(dict(graine=seed, TAW_mm=round(taw, 1), RAW_mm=round(0.5*taw, 1), tolerance_stress_mm=round(tol_stress, 1), seuil_rapport_1_5H_mm=1.5*P3_H,
                     seuil_en_pct_tolerance_stress=round(100*1.5*P3_H/tol_stress, 1), sigma_sonde_dose_brute_mm=round(sig, 2), seuil_en_sigma_sonde=round(1.5*P3_H/sig, 1)))
P3_SEUIL = pd.DataFrame(rows); P3_SEUIL.to_csv(f"{OUT3}/justification_seuil_risque.csv", index=False); display(P3_SEUIL)
print("Le seuil 10,5 mm reste inférieur à la tolérance de stress du simulateur pour toutes les graines :", bool((P3_SEUIL.seuil_rapport_1_5H_mm < P3_SEUIL.tolerance_stress_mm).all()))
t = P3_TAB[P3_TAB.horizon_j == P3_H].groupby("modele")[[f"Sous_{k:g}H_%" for k in P3_TOLS]].mean().loc[order]
t.columns = [f"> {k:g}·H = {k*P3_H:g} mm" for k in P3_TOLS]; t.to_csv(f"{OUT3}/sous_doses_plusieurs_tolerances_H7.csv"); print("\nFréquence des sous-doses (%) selon la tolérance, H = 7 j :"); display(t.round(2))
ident = P3_TAB.groupby("modele").Ecart_identite_sur.max()
print("Écart maximal à l'identité Sur_irrig = (MAE + biais)/2 :", float(ident.max()))
assert ident.max() < 1e-9
# ---- cell 141 ----
metrics_eff = ["RMSE", "Sous_1.5H_%", "Penurie_moy_mm", "Sur_irrig_mm"]
E = []
for met in metrics_eff:
    w = P3_TAB.pivot_table(index=["graine", "horizon_j", "scenario"], columns="modele", values=met)
    e = pd.DataFrame({"effet_entrees (direct − enrichi)": w["XGBoost direct"] - w["XGBoost direct enrichi"],
                      "effet_cible (enrichi − résiduel)": w["XGBoost direct enrichi"] - w["Boosting résiduel"],
                      "effet_total (direct − résiduel)": w["XGBoost direct"] - w["Boosting résiduel"],
                      "gain_vs_FAO+sonde (FAO − résiduel)": w["FAO-56 + sonde"] - w["Boosting résiduel"]})
    e = e.stack().rename("valeur").reset_index().rename(columns={"level_3": "effet"}); e["metrique"] = met; E.append(e)
E = pd.concat(E); P3_EFF = E.groupby(["horizon_j", "scenario", "metrique", "effet"]).valeur.agg(moyenne="mean", sd="std", n_graines="count", n_graines_positif=lambda v: int((v > 0).sum())).reset_index()
P3_EFF.to_csv(f"{OUT3}/effets_separes.csv", index=False)
print("Effets moyens (positif = amélioration) :"); display(P3_EFF[P3_EFF.metrique.isin(["RMSE", "Sous_1.5H_%"])].round(3))

pairs = [("Boosting résiduel", "XGBoost direct enrichi"), ("Boosting résiduel", "XGBoost direct"), ("XGBoost direct enrichi", "XGBoost direct"), ("Boosting résiduel", "FAO-56 + sonde")]
BT = []
for (seed, H, sc), det in P3_DET.items():
    c = det["pack"]["df"][2]
    for r in p3_block_boot(c, det["test"], H, c.season.values, pairs): BT.append(dict(graine=seed, horizon_j=H, scenario=sc, mode="entraîné et testé en nominal", **r))
P3_BOOT_TAB = pd.DataFrame(BT); P3_BOOT_TAB.to_csv(f"{OUT3}/bootstrap_apparie_par_graine.csv", index=False)
g = P3_BOOT_TAB.groupby(["horizon_j", "scenario", "mode", "A", "B", "metrique"])
P3_PERSIST = g.agg(diff_moyenne=("diff_obs", "mean"), diff_sd=("diff_obs", "std"), n_graines=("graine", "count"), n_A_meilleur=("diff_obs", lambda v: int((v < 0).sum())),
                   n_IC_exclut_0_en_faveur_de_A=("IC95_sup", lambda v: 0)).reset_index()
P3_PERSIST["n_IC_exclut_0_en_faveur_de_A"] = g["IC95_sup"].apply(lambda v: int((v < 0).sum())).values
P3_PERSIST.to_csv(f"{OUT3}/bootstrap_persistance_entre_graines.csv", index=False)
print("Bootstrap par blocs de 14 j — H = 7 j, nominal : A meilleur que B si la différence (A − B) est négative")
display(P3_PERSIST[(P3_PERSIST.horizon_j == P3_H) & P3_PERSIST.metrique.isin(["RMSE", "Sous_1.5H_%"])].round(3))
# ---- cell 143 ----
SCEN = {"nominal": {},
        "sonde dégradée (modérée)": dict(noise_mult=1.5, out_p=0.035, out_len=(2, 10)),
        "sonde dégradée (sévère)": dict(noise_mult=2.5, out_p=0.06, out_len=(4, 20)),
        "prévisions dégradées (modérées)": dict(fc_mult=1.5),
        "prévisions dégradées (sévères)": dict(fc_mult=2.5)}
MODE_N, MODE_R = "modèle entraîné en nominal (choc)", "ré-entraîné sur le scénario"

P3_SC = {}; t0 = time.time()
for seed in P3_SEEDS:
    W = varied_world(seed); nom = P3_DET[(seed, P3_H, "nominal")]
    for name, kw in SCEN.items():
        W2 = p3_variant(W, **kw)
        for mode in (MODE_N, MODE_R):
            if name == "nominal" and mode == MODE_R: continue
            if mode == MODE_N: st_m, mods_m = nom["pack"]["st"], nom["models"]
            else: pk = p3_pack(W2, P3_H); st_m, mods_m = pk["st"], p3_fit_models(pk, seed)
            c, xf, xh = p3_frame_all(W2, P3_H, st_m)
            P3_SC[(seed, name, mode)] = dict(frame=c, pred=p3_predict(mods_m, c, xf, xh, P3_H), taw=W2["cfg"]["TAW"], world=W2)
    print(f"scénarios graine {seed} : ok ({time.time() - t0:.0f} s)", flush=True)

# dates communes : servies (âge ≤ 3 j) et en saison dans TOUS les scénarios de la graine
common = {}
for seed in P3_SEEDS:
    m = None
    for (s, name, mode), o in P3_SC.items():
        if s != seed: continue
        z = (~o["frame"].blocked.values) & o["frame"].season.values; m = z if m is None else (m & z)
    common[seed] = m
R = []
for (seed, name, mode), o in P3_SC.items():
    c = o["frame"]; sea = c.season.values; served = ~c.blocked.values
    for m, p in o["pred"].items():
        base = dict(graine=seed, scenario=name, mode=mode, modele=m, disponibilite_pct=float(100*(sea & served).sum()/sea.sum()))
        R.append(dict(base, jeu="jours servis", **p3_metrics(c, p, P3_H, mask=sea & served, taw=o["taw"])))
        R.append(dict(base, jeu="dates communes", **p3_metrics(c, p, P3_H, mask=common[seed], taw=o["taw"])))
P3_SCT = pd.DataFrame(R); P3_SCT.to_csv(f"{OUT3}/scenarios_degrades_par_graine.csv", index=False)
cols = ["RMSE", "Biais", "Sous_1.5H_%", "Gravite_sous_doses_risquees_mm", "Penurie_P90_mm", "Sur_irrig_mm", "disponibilite_pct"]
P3_SCS = p3_agg(P3_SCT, ["jeu", "scenario", "mode", "modele"], cols); P3_SCS.to_csv(f"{OUT3}/scenarios_degrades_synthese.csv", index=False)
for jeu in ("jours servis", "dates communes"):
    t = P3_SCS[P3_SCS.jeu == jeu].pivot_table(index=["scenario", "mode"], columns="modele", values="RMSE_moy")[order[1:]]
    print(f"\nRMSE saisonnier moyen à 7 j — {jeu} (lignes : scénario × régime)"); display(t.round(2))
t = P3_SCS[(P3_SCS.jeu == "jours servis") & (P3_SCS.modele == "Boosting résiduel")][["scenario", "mode", "disponibilite_pct_moy", "RMSE_moy", "Sous_1.5H_%_moy"]]
print("\nDisponibilité (recommandations émises) et erreur sur les jours servis — boosting résiduel :"); display(t.round(2))

# --- pluies annoncées à tort, pluies manquées, fortes demandes
def p3_groups(o, H):
    c = o["frame"]; w = o["world"]; pf = w["wx"].p.rolling(H).sum().shift(-H).reindex(c.index).values   # pluie réelle sur [t+1, t+H]
    q90 = float(np.nanquantile(c.y.values[c.season.values], .9))
    return {"toutes lignes de saison": np.ones(len(c), bool), "pluie annoncée à tort (≥ 5 mm prévus, < 1 mm réels)": (c.fc_p_sum.values >= 5) & (pf < 1),
            "pluie manquée (< 1 mm prévu, ≥ 5 mm réels)": (c.fc_p_sum.values < 1) & (pf >= 5), "forte demande (y ≥ P90 saison)": c.y.values >= q90}
G = []
for (seed, name, mode), o in P3_SC.items():
    if mode != MODE_N: continue
    c = o["frame"]; base = c.season.values & ~c.blocked.values
    for gname, gm in p3_groups(o, P3_H).items():
        mk = base & gm
        if mk.sum() < 5: continue
        for m, p in o["pred"].items():
            r = p3_metrics(c, p, P3_H, mask=mk, taw=o["taw"]); G.append(dict(graine=seed, scenario=name, groupe=gname, modele=m, n=r["n"], RMSE=r["RMSE"], Biais=r["Biais"], **{"Sous_1.5H_%": r["Sous_1.5H_%"]}, Penurie_moy_mm=r["Penurie_moy_mm"]))
P3_GR = pd.DataFrame(G); P3_GRS = P3_GR.groupby(["scenario", "groupe", "modele"])[["n", "RMSE", "Biais", "Sous_1.5H_%", "Penurie_moy_mm"]].mean().reset_index(); P3_GRS.to_csv(f"{OUT3}/pluies_a_tort_et_fortes_demandes.csv", index=False)
print("\nPluies annoncées à tort et fortes demandes (moyenne sur graines) :")
display(P3_GRS[P3_GRS.scenario.isin(["nominal", "prévisions dégradées (sévères)"]) & P3_GRS.modele.isin(["FAO-56 + sonde", "XGBoost direct enrichi", "Boosting résiduel"])].round(2))

# --- bootstrap apparié par blocs dans chaque scénario (dates servies de la graine, saison)
BT2 = []
for (seed, name, mode), o in P3_SC.items():
    c = o["frame"]; mk = c.season.values & ~c.blocked.values
    for r in p3_block_boot(c, o["pred"], P3_H, mk, pairs): BT2.append(dict(graine=seed, horizon_j=P3_H, scenario=name, mode=mode, **r))
P3_BOOT2 = pd.DataFrame(BT2); P3_BOOT2.to_csv(f"{OUT3}/bootstrap_apparie_scenarios.csv", index=False)
g = P3_BOOT2.groupby(["scenario", "mode", "A", "B", "metrique"])
P3_PERS2 = g.agg(diff_moyenne=("diff_obs", "mean"), n_graines=("graine", "count"), n_A_meilleur=("diff_obs", lambda v: int((v < 0).sum()))).reset_index()
P3_PERS2["n_IC_exclut_0_en_faveur_de_A"] = g["IC95_sup"].apply(lambda v: int((v < 0).sum())).values
P3_PERS2.to_csv(f"{OUT3}/bootstrap_persistance_scenarios.csv", index=False)
print("\nPersistance du gain (résiduel vs direct enrichi) entre scénarios — RMSE :")
display(P3_PERS2[(P3_PERS2.A == "Boosting résiduel") & (P3_PERS2.B == "XGBoost direct enrichi") & (P3_PERS2.metrique == "RMSE")].round(3))
# ---- cell 145 ----
def p3_outage_duration(age):
    age = np.asarray(age); dur = np.zeros(len(age), int); i, n = 0, len(age)
    while i < n:
        if age[i] == 0: i += 1; continue
        j = i
        while j < n and age[j] > 0: j += 1
        dur[i:j] = j - i; i = j
    return dur
age_bins = [(0, 0, "0 j"), (1, 1, "1 j"), (2, 2, "2 j"), (3, 3, "3 j"), (4, 6, "4–6 j"), (7, 99, "≥ 7 j")]
dur_bins = [(0, 0, "pas de panne"), (1, 3, "panne 1–3 j"), (4, 7, "panne 4–7 j"), (8, 99, "panne ≥ 8 j")]
A, B_, C_ = [], [], []
for (seed, name, mode), o in P3_SC.items():
    if mode != MODE_N or name not in ("nominal", "sonde dégradée (sévère)"): continue
    c = o["frame"]; sea = c.season.values; age = c.probe_age.values
    dur = p3_outage_duration(o["world"]["truth"].probe_age.values)[o["world"]["wx"].index.get_indexer(c.index)]
    for m in ("FAO-56 + sonde", "XGBoost direct enrichi", "Boosting résiduel"):
        p = o["pred"][m]
        for lo, hi, lab in age_bins:
            mk = sea & (age >= lo) & (age <= hi)
            if mk.sum() >= 5: r = p3_metrics(c, p, P3_H, mask=mk, taw=o["taw"]); A.append(dict(graine=seed, scenario=name, modele=m, age_derniere_mesure=lab, n=r["n"], RMSE=r["RMSE"], Biais=r["Biais"], **{"Sous_1.5H_%": r["Sous_1.5H_%"]}))
        for lo, hi, lab in dur_bins:
            mk = sea & (dur >= lo) & (dur <= hi)
            if mk.sum() >= 5: r = p3_metrics(c, p, P3_H, mask=mk, taw=o["taw"]); B_.append(dict(graine=seed, scenario=name, modele=m, duree_panne=lab, n=r["n"], RMSE=r["RMSE"], Biais=r["Biais"], **{"Sous_1.5H_%": r["Sous_1.5H_%"]}))
    # (a) règle d'abstention : seuil d'âge, taux d'émission et erreur sur les jours servis (boosting résiduel)
    for k in (1, 2, 3, 5, 7, 10, 999):
        mk = sea & (age <= k)
        if mk.sum() >= 5:
            r = p3_metrics(c, o["pred"]["Boosting résiduel"], P3_H, mask=mk, taw=o["taw"])
            C_.append(dict(graine=seed, scenario=name, regle=f"abstention si âge > {k} j" if k < 999 else "aucune abstention", taux_emission_pct=100*mk.sum()/sea.sum(), RMSE_jours_servis=r["RMSE"], **{"Sous_1.5H_%_jours_servis": r["Sous_1.5H_%"]}, Penurie_P90_mm=r["Penurie_P90_mm"]))
P3_AGE = pd.DataFrame(A).groupby(["scenario", "modele", "age_derniere_mesure"])[["n", "RMSE", "Biais", "Sous_1.5H_%"]].mean().reset_index(); P3_AGE.to_csv(f"{OUT3}/erreur_par_age_mesure.csv", index=False)
P3_DUR = pd.DataFrame(B_).groupby(["scenario", "modele", "duree_panne"])[["n", "RMSE", "Biais", "Sous_1.5H_%"]].mean().reset_index(); P3_DUR.to_csv(f"{OUT3}/erreur_par_duree_panne.csv", index=False)
P3_ABS = pd.DataFrame(C_).groupby(["scenario", "regle"])[["taux_emission_pct", "RMSE_jours_servis", "Sous_1.5H_%_jours_servis", "Penurie_P90_mm"]].mean().reset_index(); P3_ABS.to_csv(f"{OUT3}/regle_abstention.csv", index=False)
print("(a) Règle d'abstention — boosting résiduel :"); display(P3_ABS.round(2))
print("Erreur selon l'âge de la dernière mesure (nominal) :"); display(P3_AGE[P3_AGE.scenario == "nominal"].pivot_table(index="age_derniere_mesure", columns="modele", values="RMSE", sort=False).round(2))
print("Erreur selon la durée totale de la panne (sonde dégradée sévère) :"); display(P3_DUR[P3_DUR.scenario == "sonde dégradée (sévère)"].pivot_table(index="duree_panne", columns="modele", values="RMSE", sort=False).round(2))
# (b) mode de secours, évalué sur TOUTES les lignes de saison
S_ = []
for (seed, name, mode), o in P3_SC.items():
    if mode != MODE_N or name not in ("nominal", "sonde dégradée (sévère)"): continue
    c = o["frame"]; sea = c.season.values; blk = c.blocked.values; p = o["pred"]["Boosting résiduel"]
    for lab, pp, mk in (("abstention (jours bloqués non servis)", p, sea & ~blk), ("secours : FAO-56 sans sonde", np.where(blk, o["pred"]["FAO-56 sans sonde"], p), sea),
                        ("secours : modèle avec mesure périmée", p, sea)):
        r = p3_metrics(c, pp, P3_H, mask=mk, taw=o["taw"]); rb = p3_metrics(c, pp, P3_H, mask=sea & blk, taw=o["taw"]) if (sea & blk).sum() >= 5 else None
        S_.append(dict(graine=seed, scenario=name, strategie=lab, taux_emission_pct=100*mk.sum()/sea.sum(), RMSE=r["RMSE"], **{"Sous_1.5H_%": r["Sous_1.5H_%"]}, Penurie_P90_mm=r["Penurie_P90_mm"], RMSE_jours_bloques=(rb["RMSE"] if rb else np.nan)))
P3_SEC = pd.DataFrame(S_).groupby(["scenario", "strategie"]).mean(numeric_only=True).drop(columns="graine").reset_index(); P3_SEC.to_csv(f"{OUT3}/mode_de_secours.csv", index=False)
print("(b) Mode de secours (boosting résiduel) :"); display(P3_SEC.round(2))
# ---- cell 147 ----
def p3_weather(seed):
    if seed == SEED: return wx.copy()
    rg = np.random.default_rng(seed); w = wx.copy(); delta = rg.normal(0, 0.8, len(w))
    for col in ("tmean", "tmax", "tmin"): w[col] = w[col] + delta
    w["p"] = w.p*np.exp(rg.normal(0, .15, len(w)))
    w["et0"] = et0_pm(w.tmean.values, w.tmax.values, w.tmin.values, w.rh.values, w.u2.values, w.rs.values, w.index.dayofyear.values, LAT, ELEV)
    return w

def p3_world_cfg(seed, cfg, out_p, out_len):
    W = make_world(seed=seed, wx_in=p3_weather(seed), om_in=OM, cfg=cfg)
    return p3_variant(W, noise_mult=1.0, out_p=out_p, out_len=out_len)

TR_ROWS = []; P3_TRCFG = []
for seed in P3_SEEDS:
    rt = np.random.default_rng(seed + 5000)
    c_tr = dict(TAW=float(rt.uniform(65, 85)), kc_scale=float(rt.uniform(.90, 1.00)), probe_noise=float(rt.uniform(1.5, 3.0))); o_tr = (float(rt.uniform(.01, .02)), (1, 7))
    c_te = dict(TAW=float(rt.uniform(95, 115)), kc_scale=float(rt.uniform(1.08, 1.20)), probe_noise=float(rt.uniform(4.0, 6.0))); o_te = (float(rt.uniform(.03, .05)), (3, 12))
    P3_TRCFG.append(dict(graine=seed, **{f"train_{k}": v for k, v in c_tr.items()}, train_out_p=o_tr[0], **{f"test_{k}": v for k, v in c_te.items()}, test_out_p=o_te[0]))
    W_tr = p3_world_cfg(seed, c_tr, *o_tr); W_te = p3_world_cfg(seed + 1000, c_te, *o_te)       # monde de test généré indépendamment
    pk = p3_pack(W_tr, P3_H); mods = p3_fit_models(pk, seed); st = pk["st"]
    for lab, Wx in (("même configuration (test de la config. d'entraînement)", W_tr), ("configuration de test disjointe (transfert)", W_te)):
        d = build_dataset_p(Wx, P3_H); c = d[d.split == "test"]; xf, xh = p3_matrix(Wx, c, st); pred = p3_predict(mods, c, xf, xh, P3_H)
        for m, p in pred.items(): TR_ROWS.append(dict(graine=seed, evaluation=lab, modele=m, **p3_metrics(c, p, P3_H, taw=Wx["cfg"]["TAW"])))
    print(f"transfert graine {seed} : ok", flush=True)
pd.DataFrame(P3_TRCFG).to_csv(f"{OUT3}/transfert_configurations_parcelles.csv", index=False)
P3_TRT = pd.DataFrame(TR_ROWS); P3_TRT.to_csv(f"{OUT3}/transfert_par_graine.csv", index=False)
P3_TRS = p3_agg(P3_TRT, ["evaluation", "modele"], ["RMSE", "Biais", "Sous_1.5H_%", "Gravite_sous_doses_risquees_mm", "Sur_irrig_mm"]); P3_TRS.to_csv(f"{OUT3}/transfert_synthese.csv", index=False)
display(P3_TRS[["evaluation", "modele", "RMSE_moy", "RMSE_IC95", "Biais_moy", "Sous_1.5H_%_moy", "Gravite_sous_doses_risquees_mm_moy"]].round(2))
# ---- cell 149 ----
def q90(x):
    x = np.asarray(x, dtype=float); k = min(1.0, np.ceil((len(x) + 1)*.9)/len(x)); return float(np.quantile(x, k, method="higher"))
H = P3_H; CUT = pd.Timestamp("2020-12-31"); CAL = []
for seed in P3_SEEDS:
    det = P3_DET[(seed, H, "nominal")]; pack = det["pack"]; a, b, c = pack["df"]; xb, xc = pack["x"][1], pack["x"][2]; hb, hc = pack["xhy"][1], pack["xhy"][2]
    m1 = b.index <= CUT - pd.Timedelta(days=HMAX); m2 = b.index > CUT
    assert (b.index[m2].min() - b.index[m1].max()).days > HMAX and m1.sum() > 100 and m2.sum() > 100
    V1 = (b[m1], xb[m1], hb[m1]); V2 = (b[m2], xb[m2], hb[m2])
    mods = p3_fit_models(pack, seed, val=V1)                                   # réglage et arrêt anticipé sur V1 uniquement
    pv2 = p3_predict(mods, V2[0], V2[1], V2[2], H); pt = p3_predict(mods, c, xc, hc, H)
    for name in ("Boosting résiduel", "XGBoost direct enrichi", "XGBoost direct"):
        r2 = np.abs(V2[0].y.values - pv2[name]); s2 = V2[0].season.values; d2 = V2[0].index
        glob = q90(r2); seas = {f: (q90(r2[s2 == f]) if (s2 == f).sum() >= 40 else glob) for f in (False, True)}
        et = c.y.values - pt[name]; dates = c.index; sea_t = c.season.values
        Q = {"globale": np.full(len(c), glob), "saisonnière": np.array([seas[bool(f)] for f in sea_t]), "glissante": np.zeros(len(c))}
        pool_d = np.r_[d2.values, dates.values]; pool_e = np.r_[r2, np.abs(et)]; pool_s = np.r_[s2, sea_t]
        for i, (t, f) in enumerate(zip(dates, sea_t)):
            ok = (pool_d + np.timedelta64(H, "D") <= np.datetime64(t)) & (pool_d > np.datetime64(t) - np.timedelta64(365, "D"))   # horizon terminé, cible disponible
            loc = pool_e[ok & (pool_s == f)]
            if len(loc) < 40: loc = pool_e[ok]
            Q["glissante"][i] = q90(loc) if len(loc) >= 40 else glob
        # référence non disjointe : modèle réglé ET calibré sur la validation complète
        rfull = np.abs(b.y.values - det["val"][name]); Q["globale (réglage et calibration non disjoints)"] = np.full(len(c), q90(rfull))
        for strat, q in Q.items():
            lo = np.maximum(pt[name] - q, 0.0); up = np.minimum(pt[name] + q, 9*H); y = c.y.values
            for cond, mk in (("test complet", np.ones(len(c), bool)), ("saison (avril–octobre)", sea_t)):
                CAL.append(dict(graine=seed, modele=name, calibration=strat, condition=cond, n=int(mk.sum()), couverture_pct=100*np.mean((y[mk] >= lo[mk]) & (y[mk] <= up[mk])),
                                largeur_moy_mm=float(np.mean(up[mk] - lo[mk])), dose_au_dessus_borne_haute_pct=100*np.mean(y[mk] > up[mk]), dose_sous_borne_basse_pct=100*np.mean(y[mk] < lo[mk])))
    print(f"calibration graine {seed} : ok", flush=True)
P3_CALT = pd.DataFrame(CAL); P3_CALT.to_csv(f"{OUT3}/calibration_par_graine.csv", index=False)
P3_CALS = p3_agg(P3_CALT, ["modele", "calibration", "condition"], ["couverture_pct", "largeur_moy_mm", "dose_au_dessus_borne_haute_pct", "dose_sous_borne_basse_pct"]); P3_CALS.to_csv(f"{OUT3}/calibration_synthese.csv", index=False)
display(P3_CALS[P3_CALS.modele == "Boosting résiduel"][["calibration", "condition", "couverture_pct_moy", "couverture_pct_IC95", "largeur_moy_mm_moy", "dose_au_dessus_borne_haute_pct_moy", "dose_sous_borne_basse_pct_moy"]].round(2))
# ---- cell 151 ----
det = P3_DET[(SEED, H_MAIN, "nominal")]; pk = det["pack"]; Wc = pk["world"]; mods = det["models"]; st = pk["st"]
assert Wc is W0
HIST = np.stack([Wc["daily"][COMP_SEQ].shift(k).to_numpy(dtype=np.float32) for k in range(COMP_LEN - 1, -1, -1)], axis=1); ipr = COMP_SEQ.index("probe_dr")
def p3_row_x(row):
    i = Wc["daily"].index.get_loc(row.index[0]); h = HIST[i].copy(); h[-1, ipr] = row.probe_dr.values[0]; s = row[Wc["ML"]].to_numpy(dtype=np.float32)[0]
    xf = np.hstack([((h - st["hm"])/st["hs"]).reshape(-1), (s - st["sm"])/st["ss"]]).astype(np.float32)
    phy = row[PHY].to_numpy(dtype=np.float32)[0]; xh = np.hstack([xf, (phy - st["pm"])/st["ps"]]).astype(np.float32)
    return xf[None, :], xh[None, :]
POL3 = {"Oracle (besoin réel)": None, "Pluvial (aucune irrigation)": lambda r: 0.0,
        "FAO-56 sans sonde": lambda r: r.fao_H.values[0], "FAO-56 + sonde": lambda r: r.fao_probe_H.values[0],
        "XGBoost direct": lambda r: mods["direct"].predict(p3_row_x(r)[0])[0],
        "XGBoost direct enrichi": lambda r: mods["enrichi"].predict(p3_row_x(r)[1])[0],
        "Boosting résiduel": lambda r: r.fao_probe_H.values[0] + mods["residuel"].predict(p3_row_x(r)[1])[0]}
t0 = time.perf_counter(); rows = []
for nm, pol in POL3.items():
    for rep in range(5):
        res = closed_loop(pol, seed=100 + rep); res["modele"] = nm; res["rep"] = rep; rows.append(res)
print(f"boucle fermée : {len(POL3)} politiques × 5 réplicats × 3 campagnes en {time.perf_counter() - t0:.0f} s")
CL3 = pd.concat(rows); CL3["eau_m3ha"] = CL3.eau_mm*10; P3_CL_RAW = CL3.copy(); P3_CL_RAW.to_csv(f"{OUT3}/boucle_fermee_par_campagne.csv", index=False)
g = CL3.groupby("modele")[["eau_m3ha", "stress", "jours_stress", "deficit_max", "episodes"]]
P3_CL = g.mean().round(1).join(g.std().round(1), rsuffix="_sd").reindex(list(POL3)); orc = P3_CL.loc["Oracle (besoin réel)"]
P3_CL["eau_vs_oracle_%"] = (100*(P3_CL.eau_m3ha/orc.eau_m3ha - 1)).round(1); P3_CL.reset_index().to_csv(f"{OUT3}/boucle_fermee_synthese.csv", index=False); display(P3_CL)
# ---- cell 153 ----
import hashlib
P3_HYPT = pd.DataFrame(P3_HYP); P3_HYPT.to_csv(f"{OUT3}/hyperparametres_retenus_partie3.csv", index=False)
pd.concat(P3_PRED).to_csv(f"{OUT3}/predictions_par_date_nominal.csv.gz", index=False)
rows = []
for (seed, name, mode), o in P3_SC.items():
    c = o["frame"]; w = pd.DataFrame({"date": c.index, "graine": seed, "scenario": name, "mode": mode, "saison": c.season.values, "age_derniere_mesure": c.probe_age.values, "servi": ~c.blocked.values, "y": c.y.values})
    for m, p in o["pred"].items(): w[f"pred_{m}"] = p
    rows.append(w)
pd.concat(rows).to_csv(f"{OUT3}/predictions_par_date_scenarios_H7.csv.gz", index=False)
cf = []
for seed in P3_SEEDS:
    c_ = varied_world(seed)["cfg"]; cf.append(dict(graine_simulation=seed, **{k: (str(v) if isinstance(v, (tuple, list)) else v) for k, v in c_.items()}))
pd.DataFrame(cf).to_csv(f"{OUT3}/configurations_simulateur_par_graine.csv", index=False)
CHK = [("1.1", "Direct / direct enrichi / résiduel, mêmes lignes, famille, bornes, budget", "III-3, III-5", "comparaison_controlee_synthese.csv ; effets_separes.csv"),
       ("1.2", "Disponibilité des variables, prévisions synthétiques identifiées, météo historique, statut semi-synthétique", "III-1", "disponibilite_variables.csv"),
       ("1.2", "Configurations de parcelle séparées (entraînement / test), plusieurs graines", "III-8", "transfert_synthese.csv ; transfert_configurations_parcelles.csv"),
       ("1.3", "Seuil justifié, plusieurs tolérances, gravité, sur-irrigation définie et identité vérifiée", "III-4", "justification_seuil_risque.csv ; sous_doses_plusieurs_tolerances_H7.csv"),
       ("2.1", "Fréquence d'émission, âge de mesure, durée de panne, abstention séparée du secours", "III-6, III-7", "regle_abstention.csv ; erreur_par_age_mesure.csv ; erreur_par_duree_panne.csv ; mode_de_secours.csv"),
       ("2.2", "Calibration distincte du réglage ; globale / saison / glissante ; borne haute", "III-9", "calibration_synthese.csv"),
       ("3", "Scénarios nominal / sonde dégradée / prévisions dégradées, mêmes dates, pluies à tort, bootstrap par blocs", "III-6, III-5", "scenarios_degrades_synthese.csv ; pluies_a_tort_et_fortes_demandes.csv ; bootstrap_persistance_scenarios.csv"),
       ("Ext.", "Simulation séquentielle : volume total et jours de stress", "III-10", "boucle_fermee_synthese.csv"),
       ("4", "Méthodes exécutées nommées, hyperparamètres, prédictions, graines, configurations", "III-1, III-11", "methodes_executees.csv ; hyperparametres_retenus_partie3.csv ; predictions_par_date_*.csv.gz ; configurations_simulateur_par_graine.csv"),
       ("4", "LSTM et TCN séquentiels, mêmes entrées et partitions", "protocole principal (cellules 97-100)", "comparaison_complete_5graines_3horizons.csv")]
P3_CHK = pd.DataFrame(CHK, columns=["remarque", "exigence", "section", "fichiers"])
P3_CHK["fichiers_presents"] = [all(os.path.exists(f"{OUT3}/{f.strip()}") or "*" in f or f.strip().startswith(("comparaison_complete", "predictions_par_date_")) for f in fs.split(";")) for fs in P3_CHK.fichiers]
P3_CHK.to_csv(f"{OUT3}/MATRICE_CONFORMITE_FICHE.csv", index=False); display(P3_CHK[["remarque", "exigence", "section", "fichiers_presents"]])
man = dict(graines=P3_SEEDS, horizons=P3_HORIZONS, n_bootstrap=P3_BOOT, trials=COMP_TRIALS, versions=dict(python=platform.python_version(), numpy=np.__version__, pandas=pd.__version__, sklearn=_v("sklearn"), xgboost=_v("xgboost"), torch=_v("torch")),
           meteo=WEATHER_SOURCE, statut="semi-synthétique : météo historique, prévisions synthétiques, dose de référence simulée",
           fichiers={f: hashlib.sha256(open(f"{OUT3}/{f}", "rb").read()).hexdigest() for f in sorted(os.listdir(OUT3)) if f != "manifest_partie3.json"})
json.dump(man, open(f"{OUT3}/manifest_partie3.json", "w"), ensure_ascii=False, indent=1); print("Manifest écrit :", len(man["fichiers"]), "fichiers")