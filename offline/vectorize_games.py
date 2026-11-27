"""Offline feature vectorization pipeline for 607 Polish scouting games (1917-1945).

Supports:
  - Stratified calibration batches: --batch <size> --offset <start_index> --out <path>
  - Full production run with checkpoint resume: --all --workers 10
"""

import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

from schema import ALLOWED_TAGS, DIMENSION_DESCRIPTIONS, VECTOR_DIMENSIONS

sys.stdout.reconfigure(encoding="utf-8")

ROOT_DIR = Path(__file__).resolve().parent.parent
DEFAULT_SOURCE = Path(r"C:\FRANEK\Harcerstwo\ZHP\Mężni\baza_gier\games.json")
PROGRESS_FILE = ROOT_DIR / "offline" / "progress_vectorization.json"
CATALOG_OUTPUT = ROOT_DIR / "data" / "games_catalog.json"

OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions"


def load_env(env_path: Path) -> None:
    if not env_path.exists():
        return
    for raw_line in env_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        os.environ.setdefault(k.strip(), v.strip())


def stratified_order(games: list[dict]) -> list[dict]:
    """Interleave games across all 8 source books so any slice [offset:offset+N] is diverse."""
    by_book: dict[str, list[dict]] = {}
    for g in games:
        key = g.get("zrodlo_tytul", "unknown")
        by_book.setdefault(key, []).append(g)

    ordered = []
    buckets = [by_book[k] for k in sorted(by_book.keys())]
    idx = 0
    while True:
        added = False
        for b in buckets:
            if idx < len(b):
                ordered.append(b[idx])
                added = True
        if not added:
            break
        idx += 1
    return ordered


def build_system_prompt() -> str:
    dims_text = "\n".join(
        f'  - "{dim}": {DIMENSION_DESCRIPTIONS[dim]}'
        for dim in VECTOR_DIMENSIONS
    )
    tags_text = ", ".join(sorted(ALLOWED_TAGS))
    return (
        "Jestes doswiadczonym instruktorem metodyki harcerskiej ZHP i inzynierem danych ML.\n"
        "Analizujesz historyczna gre harcerska (1917-1945) na podstawie jej pelnego tekstu zasad.\n"
        "Oceniasz OSTRO I OBIEKTYWNIE na podstawie FAKTYCZNYCH ZASAD GRY (ignoruj stare bledne etykiety).\n\n"
        "Zwracasz WYLACZNIE poprawny obiekt JSON o dokladnej strukturze:\n"
        "{\n"
        '  "summary": "Krotki, wspolczesny opis dla druzynowego w 1 zdaniu (max 160 znakow).",\n'
        '  "features": { <wszystkie 24 klucze z wartosciami float 0.0 - 1.0 z krokiem 0.1> },\n'
        '  "tags": [ <od 5 do 9 tagow WYBIERANYCH WYLACZNIE z dozwolonej listy> ]\n'
        "}\n\n"
        "WYMIARY WEKTORA (24 klucze, kazdy wymagany, zakres 0.0 do 1.0):\n"
        f"{dims_text}\n\n"
        "TWARDE ZASADY KALIBRACJI SKALI (KRYTYCZNE DLA COSINE SIMILARITY):\n"
        "1. ZAKAZ dawania 'bezpiecznego 0.5' na wyrost! Uzywaj kotwic: 0.0 (brak), 0.2-0.3 (slabo/posrednio), 0.6-0.8 (wyraznie), 0.9-1.0 (esencja gry).\n"
        "2. TEREN — CZYTAJ FIZYCZNE WYMAGANIA ZASAD: nie sugeruj sie tytulem ksiazki! Jesli gra wymaga dystansu kilkudziesieciu metrow (np. 50-90 m), lasu, ulicy lub wystawy sklepowej, harcowka MUSI wynosic 0.0-0.1!\n"
        "3. 'zima' = 0.0 dla kazdej gry, ktora nie wykorzystuje sniegu, lodu ani warunkow zimowych (gra w harcowce lub miescie bez sniegu ma zima=0.0!).\n"
        "4. 'noc' = 0.0 dla kazdej gry w sali/harcowce, przy swietle, czytaniu, rysowaniu czy z pocztowkami (wieczorne czytanie przy lampie to NIE jest gra nocna -> noc=0.0!). noc >= 0.7 TYLKO dla gier terenowych wykorzystujacych ciemnosc, skradanie po zmroku, ognisko/alarm nocny.\n"
        "5. ROZDZIELENIE 'zmysly_umysl' vs 'spryt_samodzielnosc':\n"
        "   - zmysly_umysl = pamiec, wzrok, sluch, wech, zagadki, zapamietywanie pocztowki/przedmiotow.\n"
        "   - spryt_samodzielnosc = inicjatywa, podstep, taktyka, maskowanie, samodzielne radzenie sobie w terenie. Zwykle zapamietywanie pocztowki, rozpoznawanie zapachow lub sluchanie odczytu ma spryt_samodzielnosc = 0.0-0.2!\n"
        "6. CNOTY (odwaga, rycerskosc_fair_play, braterstwo_sluzba, spryt_samodzielnosc) — TWARDA RUBRYKA:\n"
        "   - Gra pamieciowa na kartce / zwykla zgadywanka / odczyt ma odwaga=0.0, rycerskosc_fair_play=0.0, braterstwo_sluzba=0.0!\n"
        "   - rycerskosc_fair_play >= 0.7 TYLKO gdy gra wymaga honorowego przyznawania sie bez sedziego, rycerskich zasad walki/turnieju lub szczegolnej uczciwosci.\n"
        "   - Wiekszosc gier ma maksymalnie 1-2 cnoty >= 0.6, a pozostale 2-3 cnoty musza miec 0.0 lub 0.1.\n"
        "7. WIEK: dla prostej zabawy dzieciecej (kolko, spiewanka) daj dla_zuchow=0.9-1.0, dla_wedrownikow=0.0. Dla powaznych manewrow/podchodow/taktyki: dla_harcerzy=0.8-1.0, dla_wedrownikow=0.7-1.0, dla_zuchow=0.0-0.3.\n"
        "8. Tagi dla Jaccarda: wybierz 5-9 najbardziej trafnych tagow z listy, zawsze podajac min. 1 tag terenu, pory, stylu, wieku, czasu i sprzetu.\n\n"
        f"DOZWOLONA LISTA TAGOW (uzyj WYLACZNIE tagow z tej listy):\n[{tags_text}]"
    )


def build_user_prompt(game: dict) -> str:
    sprzet = game.get("sprzet") or []
    sprzet_str = ", ".join(sprzet) if isinstance(sprzet, list) else str(sprzet)
    return (
        f"ID: {game['id']}\n"
        f"Tytul: {game.get('tytul', '')}\n"
        f"Zrodlo: {game.get('zrodlo_autor', '')} - {game.get('zrodlo_tytul', '')} ({game.get('zrodlo_rok', '')})\n"
        f"Wykryty sprzet ze zrodla: {sprzet_str or 'brak danych'}\n\n"
        f"Pelny tekst zasad gry:\n\"\"\"\n{(game.get('zasady_tekst') or '').strip()}\n\"\"\""
    )


def validate_and_normalize(raw: dict) -> dict:
    features_raw = raw.get("features")
    if not isinstance(features_raw, dict):
        raise ValueError("Missing or invalid 'features' object")

    features = {}
    for dim in VECTOR_DIMENSIONS:
        if dim not in features_raw:
            raise ValueError(f"Missing dimension: {dim}")
        val = float(features_raw[dim])
        val = max(0.0, min(1.0, round(val, 2)))
        features[dim] = val

    tags_raw = raw.get("tags")
    if not isinstance(tags_raw, list):
        raise ValueError("Missing or invalid 'tags' list")
    tags = sorted({str(t).strip() for t in tags_raw if str(t).strip() in ALLOWED_TAGS})
    if not tags:
        raise ValueError("No valid tags from ALLOWED_TAGS returned")

    summary = str(raw.get("summary") or "").strip()
    if not summary:
        raise ValueError("Empty summary")

    return {
        "summary": summary[:220],
        "features": features,
        "vector": [features[dim] for dim in VECTOR_DIMENSIONS],
        "tags": tags,
    }


def call_openrouter(
    api_key: str,
    model: str,
    system_prompt: str,
    user_prompt: str,
    max_retries: int = 4,
) -> dict:
    payload = {
        "model": model,
        "messages": [
            {"role": "system", "content": system_prompt},
            {"role": "user", "content": user_prompt},
        ],
        "temperature": 0.1,
        "response_format": {"type": "json_object"},
    }
    body = json.dumps(payload).encode("utf-8")

    last_err = None
    for attempt in range(max_retries):
        try:
            req = urllib.request.Request(
                OPENROUTER_URL,
                data=body,
                headers={
                    "Authorization": f"Bearer {api_key}",
                    "Content-Type": "application/json",
                    "HTTP-Referer": "https://scouting4men.pl",
                    "X-Title": "Harce Reco Offline Pipeline",
                },
            )
            with urllib.request.urlopen(req, timeout=45) as resp:
                data = json.loads(resp.read().decode("utf-8"))
                content = data["choices"][0]["message"]["content"].strip()
                if content.startswith("```json"):
                    content = content[7:]
                elif content.startswith("```"):
                    content = content[3:]
                if content.endswith("```"):
                    content = content[:-3]
                parsed = json.loads(content.strip())
                return validate_and_normalize(parsed)
        except urllib.error.HTTPError as e:
            err_body = e.read().decode("utf-8", errors="ignore")[:300]
            last_err = RuntimeError(f"HTTP {e.code}: {err_body}")
            if e.code in (429, 500, 502, 503, 504):
                time.sleep(2.0 * (2 ** attempt))
                continue
            raise last_err
        except Exception as e:
            last_err = e
            time.sleep(1.5 * (attempt + 1))

    raise RuntimeError(f"Failed after {max_retries} attempts: {last_err}")


def build_catalog_entry(game: dict, enriched: dict) -> dict:
    return {
        "id": game["id"],
        "title": game.get("tytul", ""),
        "summary": enriched["summary"],
        "sourceAuthor": game.get("zrodlo_autor", ""),
        "sourceTitle": game.get("zrodlo_tytul", ""),
        "sourceYear": game.get("zrodlo_rok"),
        "sourcePage": game.get("zrodlo_strona_start"),
        "scanFile": game.get("plik_wycinka", ""),
        "category": game.get("kategoria", ""),
        "equipment": game.get("sprzet") if isinstance(game.get("sprzet"), list) else [],
        "features": enriched["features"],
        "vector": enriched["vector"],
        "tags": enriched["tags"],
    }


def run_parallel(
    games_slice: list[dict],
    api_key: str,
    model: str,
    system_prompt: str,
    workers: int,
    checkpoint_path: Path | None = None,
) -> tuple[dict[str, dict], list[tuple[str, str]]]:
    progress: dict[str, dict] = {}
    if checkpoint_path and checkpoint_path.exists():
        progress = json.loads(checkpoint_path.read_text(encoding="utf-8"))
        print(f"Loaded checkpoint: {len(progress)} already done.")

    todo = [g for g in games_slice if g["id"] not in progress]
    t0 = time.time()
    errors: list[tuple[str, str]] = []

    def process_one(g: dict) -> tuple[str, dict]:
        enriched = call_openrouter(api_key, model, system_prompt, build_user_prompt(g))
        return g["id"], build_catalog_entry(g, enriched)

    done_count = len([g for g in games_slice if g["id"] in progress])
    total = len(games_slice)
    with ThreadPoolExecutor(max_workers=workers) as pool:
        futures = {pool.submit(process_one, g): g["id"] for g in todo}
        for fut in as_completed(futures):
            gid = futures[fut]
            try:
                _, entry = fut.result()
                progress[gid] = entry
                done_count += 1
                if checkpoint_path and (done_count % 25 == 0 or done_count == total):
                    checkpoint_path.write_text(
                        json.dumps(progress, ensure_ascii=False, indent=2),
                        encoding="utf-8",
                    )
                if done_count % 10 == 0 or done_count == total:
                    print(f"  Progress: {done_count}/{total} ({round(time.time() - t0, 1)}s)", flush=True)
            except Exception as e:
                errors.append((gid, str(e)))
                print(f"  ERROR [{gid}]: {e}", file=sys.stderr, flush=True)

    if checkpoint_path:
        checkpoint_path.write_text(json.dumps(progress, ensure_ascii=False, indent=2), encoding="utf-8")

    return progress, errors


def main() -> None:
    parser = argparse.ArgumentParser(description="Vectorize scouting games via OpenRouter")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--batch", type=int, help="Run a stratified calibration batch of N games")
    group.add_argument("--all", action="store_true", help="Run on all games with checkpointing")
    parser.add_argument("--offset", type=int, default=0, help="Start offset in stratified order (for --batch)")
    parser.add_argument("--out", type=Path, default=None, help="Output JSON path (for --batch)")
    parser.add_argument("--fresh", action="store_true", help="Ignore existing checkpoint on --all")
    parser.add_argument("--source", type=Path, default=DEFAULT_SOURCE)
    parser.add_argument("--workers", type=int, default=10)
    parser.add_argument("--model", type=str, default=None)
    args = parser.parse_args()

    load_env(ROOT_DIR / ".env")
    api_key = os.environ.get("OPENROUTER_API_KEY", "").strip()
    if not api_key:
        print("ERROR: Missing OPENROUTER_API_KEY in environment or .env", file=sys.stderr)
        sys.exit(1)

    model = args.model or os.environ.get("OPENROUTER_MODEL", "google/gemini-3.5-flash-lite")
    games = json.loads(args.source.read_text(encoding="utf-8"))
    system_prompt = build_system_prompt()

    if args.batch is not None:
        ordered_all = stratified_order(games)
        selected = ordered_all[args.offset : args.offset + args.batch]
        out_path = args.out or (ROOT_DIR / "offline" / f"batch_{args.offset}_{args.batch}.json")
        print(f"=== CALIBRATION BATCH: offset={args.offset}, size={len(selected)}, model={model} ===")
        t0 = time.time()
        res_map, errors = run_parallel(selected, api_key, model, system_prompt, workers=min(args.workers, len(selected)))
        ordered_res = [res_map[g["id"]] for g in selected if g["id"] in res_map]
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(ordered_res, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"Done in {round(time.time() - t0, 1)}s | OK={len(ordered_res)}/{len(selected)} | Errors={len(errors)} | Saved={out_path}")
        if errors:
            sys.exit(1)
        return

    if args.fresh and PROGRESS_FILE.exists():
        PROGRESS_FILE.unlink()

    print(f"=== FULL VECTORIZATION: total={len(games)}, workers={args.workers}, model={model} ===")
    t0 = time.time()
    progress, errors = run_parallel(games, api_key, model, system_prompt, workers=args.workers, checkpoint_path=PROGRESS_FILE)
    ordered = [progress[g["id"]] for g in games if g["id"] in progress]
    catalog = {
        "schemaVersion": "1.0",
        "model": model,
        "dimensions": VECTOR_DIMENSIONS,
        "games": ordered,
    }
    CATALOG_OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    CATALOG_OUTPUT.write_text(json.dumps(catalog, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"\nFinished in {round(time.time() - t0, 1)}s | Vectorized: {len(ordered)}/{len(games)} | Errors: {len(errors)}")
    print(f"Saved catalog: {CATALOG_OUTPUT}")
    if errors:
        sys.exit(1)


if __name__ == "__main__":
    main()
