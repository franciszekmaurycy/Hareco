"""Diagnostic analyzer for calibration batches and final games catalog."""

import json
import math
import statistics
import sys
from collections import Counter
from pathlib import Path

from schema import VECTOR_DIMENSIONS

sys.stdout.reconfigure(encoding="utf-8")


def cosine(a: list[float], b: list[float]) -> float:
    dot = sum(x * y for x, y in zip(a, b))
    na = math.sqrt(sum(x * x for x in a))
    nb = math.sqrt(sum(y * y for y in b))
    return dot / (na * nb) if na > 0 and nb > 0 else 0.0


def analyze(path: Path, show_games: bool = False) -> None:
    raw = json.loads(path.read_text(encoding="utf-8"))
    games = raw["games"] if isinstance(raw, dict) and "games" in raw else raw
    n = len(games)
    print(f"\n================ DIAGNOSTIC REPORT: {path.name} (N={n}) ================")

    print(f"{'Dimension':<23} {'Mean':>6} {'Std':>6} {'%==0':>6} {'%0.4-0.6':>9} {'>=0.7':>6}")
    print("-" * 62)
    flags = []
    for dim in VECTOR_DIMENSIONS:
        vals = [g["features"][dim] for g in games]
        mean = statistics.mean(vals)
        std = statistics.pstdev(vals)
        p0 = 100.0 * sum(1 for v in vals if v <= 0.05) / n
        pmid = 100.0 * sum(1 for v in vals if 0.4 <= v <= 0.6) / n
        phigh = 100.0 * sum(1 for v in vals if v >= 0.7) / n
        print(f"{dim:<23} {mean:6.2f} {std:6.2f} {p0:5.1f}% {pmid:8.1f}% {phigh:5.1f}%")
        if pmid > 45:
            flags.append(f"HIGH-MID-CLUSTERING ({pmid:.0f}% in 0.4-0.6): {dim}")
        if std < 0.15 and n >= 10:
            flags.append(f"LOW-VARIANCE (std={std:.2f}): {dim}")

    # Tag stats
    tag_counts = [len(g["tags"]) for g in games]
    all_tags = Counter(t for g in games for t in g["tags"])
    print(f"\nTags per game: min={min(tag_counts)}, avg={statistics.mean(tag_counts):.1f}, max={max(tag_counts)}")
    print("Top 12 tags:", all_tags.most_common(12))

    # Consistency checks
    anomalies = []
    for g in games:
        f = g["features"]
        if f["harcowka"] >= 0.8 and f["zima"] >= 0.4:
            anomalies.append(f"{g['id']} ({g['title']}): harcowka={f['harcowka']} & zima={f['zima']}")
        if f["harcowka"] >= 0.8 and f["noc"] >= 0.5:
            anomalies.append(f"{g['id']} ({g['title']}): harcowka={f['harcowka']} & noc={f['noc']}")
        if f["szybka_gra"] >= 0.8 and f["dluga_gra"] >= 0.8:
            anomalies.append(f"{g['id']} ({g['title']}): szybka={f['szybka_gra']} & dluga={f['dluga_gra']}")
        if f["dla_zuchow"] >= 0.9 and f["dla_wedrownikow"] >= 0.8:
            anomalies.append(f"{g['id']} ({g['title']}): zuchy={f['dla_zuchow']} & wedrownicy={f['dla_wedrownikow']}")

    print(f"\nFlags ({len(flags)}):")
    for fl in flags:
        print("  !", fl)
    print(f"Logical anomalies ({len(anomalies)}):")
    for an in anomalies[:10]:
        print("  ?", an)

    if show_games:
        print("\nGame summaries & top dimensions:")
        for g in games:
            top = sorted(g["features"].items(), key=lambda kv: kv[1], reverse=True)[:5]
            top_str = ", ".join(f"{k}={v}" for k, v in top)
            cnoty = ", ".join(f"{k[:4]}={g['features'][k]}" for k in ["odwaga", "rycerskosc_fair_play", "braterstwo_sluzba", "spryt_samodzielnosc"])
            print(f"  - [{g['id']}] {g['title']} ({g['sourceYear']})")
            print(f"    {g['summary']}")
            print(f"    top5: {top_str} | cnoty: {cnoty} | zima={g['features']['zima']} noc={g['features']['noc']}")

    # Quick cosine sanity check for 2 realistic leader scenarios (if N >= 10)
    if n >= 10:
        scenarios = {
            "Las + Noc + Skradanie + Harcerze + Bez sprzetu": {"las": 1.0, "noc": 1.0, "zwiad_tropienie": 1.0, "dla_harcerzy": 1.0, "bez_sprzetu": 1.0},
            "Harcowka + Zmysly + Szybka + Bez sprzetu": {"harcowka": 1.0, "zmysly_umysl": 1.0, "szybka_gra": 1.0, "bez_sprzetu": 1.0},
            "Zima + Walka/Ruch + Duza grupa": {"zima": 1.0, "ruch_wysilek": 1.0, "walka_kontakt": 0.8, "duza_grupa": 1.0},
        }
        print("\nCosine ranking sanity check:")
        for name, q in scenarios.items():
            qvec = [q.get(d, 0.0) for d in VECTOR_DIMENSIONS]
            ranked = sorted(games, key=lambda g: cosine(qvec, g["vector"]), reverse=True)[:3]
            hits = " | ".join(f"{g['title']} ({round(cosine(qvec, g['vector'])*100)}%)" for g in ranked)
            print(f"  * {name} -> {hits}")


if __name__ == "__main__":
    p = Path(sys.argv[1])
    show = "--show" in sys.argv
    analyze(p, show_games=show)
