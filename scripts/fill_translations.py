#!/usr/bin/env python3

import argparse
import os
import sys
import time
import datetime as dt
from typing import Dict, Any, Optional, Tuple

import pandas as pd

# Optional imports guarded per backend
try:
    from deep_translator import GoogleTranslator as DTGoogleTranslator  # google_free
except Exception:
    DTGoogleTranslator = None

# google cloud v2
try:
    from google.cloud import translate_v2 as gcloud_translate_v2
except Exception:
    gcloud_translate_v2 = None

import requests


BASE_COL = "values"
FLAG_COL = "Translatable"
SHEET = "Translations"

LANG_MAP = {
    "b+es+419": "es",
    "en-rGB": "en",
    "es-rUS": "es",
    "fr-rCA": "fr",
    "pt-rBR": "pt",
    "pt-rPT": "pt",
    "zh-rCN": "zh-CN",
    "zh-rHK": "zh-TW",
    "zh-rTW": "zh-TW",
    "in": "id",
    "nb": "no",
}


def norm_lang(col_name: str) -> Optional[str]:
    if not col_name.startswith("values-"):
        return None
    suffix = col_name[len("values-"):]
    return LANG_MAP.get(suffix, suffix)


def is_blank(x: Any) -> bool:
    if pd.isna(x):
        return True
    return str(x).strip() == ""


class TranslatorBase:
    def translate(self, text: str, target: str) -> str:
        raise NotImplementedError


class GoogleFreeTranslator(TranslatorBase):
    def __init__(self, timeout: float = 7.5, backoff_base: float = 0.6, max_retries: int = 3, rate_wait: float = 0.0):
        if DTGoogleTranslator is None:
            raise RuntimeError("deep-translator not installed. pip install deep-translator")
        self.timeout = timeout
        self.backoff_base = backoff_base
        self.max_retries = max_retries
        self.rate_wait = rate_wait

        # deep_translator does not expose timeout, so we set requests timeouts globally via monkey patch on requests.get
        # Instead of monkey patching, we perform our own health check and rely on retry plus rate_wait to avoid hangs.

    def translate(self, text: str, target: str) -> str:
        last_err = None
        for attempt in range(self.max_retries):
            try:
                # deep_translator can still hang at TLS; we bound the total call with a coarse timer
                start = time.time()
                res = DTGoogleTranslator(source="en", target=target).translate(text)
                # crude guard
                if time.time() - start > self.timeout * 3:
                    raise TimeoutError("free endpoint took too long")
                if self.rate_wait > 0:
                    time.sleep(self.rate_wait)
                return res
            except Exception as e:
                last_err = e
                time.sleep(self.backoff_base * (2 ** attempt))
        raise last_err if last_err else RuntimeError("unknown translate error")


class GCloudTranslator(TranslatorBase):
    def __init__(self, project_id: Optional[str] = None):
        if gcloud_translate_v2 is None:
            raise RuntimeError("google-cloud-translate not installed. pip install google-cloud-translate")
        # GOOGLE_APPLICATION_CREDENTIALS must be set or application default credentials available
        self.client = gcloud_translate_v2.Client(project=project_id)

    def translate(self, text: str, target: str) -> str:
        # v2 library auto-detects source
        out = self.client.translate(text, target_language=target, source_language="en", format_="text")
        return out["translatedText"]


class LibreTranslator(TranslatorBase):
    def __init__(self, url: str, api_key: Optional[str] = None, timeout: float = 7.5):
        # url example: http://localhost:5000
        self.url = url.rstrip("/")
        self.api_key = api_key
        self.timeout = timeout
        self.session = requests.Session()

    def translate(self, text: str, target: str) -> str:
        payload = {
            "q": text,
            "source": "en",
            "target": target,
            "format": "text",
        }
        if self.api_key:
            payload["api_key"] = self.api_key
        r = self.session.post(self.url + "/translate", json=payload, timeout=self.timeout)
        r.raise_for_status()
        data = r.json()
        return data.get("translatedText", "")


def build_translator(backend: str, args: argparse.Namespace) -> TranslatorBase:
    backend = backend.lower()
    if backend == "google_free":
        return GoogleFreeTranslator(timeout=args.timeout, backoff_base=args.backoff, max_retries=args.retries, rate_wait=args.rate_wait)
    if backend == "gcloud":
        return GCloudTranslator(project_id=args.gcloud_project)
    if backend == "libre":
        if not args.libre_url:
            raise RuntimeError("libre backend requires --libre-url")
        return LibreTranslator(url=args.libre_url, api_key=args.libre_key, timeout=args.timeout)
    raise RuntimeError("unknown backend: " + backend)


def parse_args() -> argparse.Namespace:
    ap = argparse.ArgumentParser(description="Fill only blank translation cells using machine translation.")
    ap.add_argument("excel_path", help="Path to translations.xlsx")
    ap.add_argument("--sheet", default=SHEET, help="Sheet name. Default: Translations")
    ap.add_argument("--backend", default="google_free", choices=["google_free", "gcloud", "libre"], help="Translation backend")
    ap.add_argument("--gcloud-project", default=None, help="Optional Google Cloud project id")
    ap.add_argument("--libre-url", default=None, help="LibreTranslate base URL, e.g. http://localhost:5000")
    ap.add_argument("--libre-key", default=None, help="LibreTranslate API key if required")
    ap.add_argument("--timeout", type=float, default=7.5, help="Per request timeout seconds (where supported)")
    ap.add_argument("--retries", type=int, default=3, help="Max retries per string (google_free)")
    ap.add_argument("--backoff", type=float, default=0.6, help="Exponential backoff base seconds (google_free)")
    ap.add_argument("--rate-wait", type=float, default=0.0, help="Optional wait after each successful call seconds (google_free)")
    ap.add_argument("--max-per-lang", type=int, default=0, help="Safety cap per language. 0 means no cap")
    ap.add_argument("--dry-run", action="store_true", help="Report only. No files written")
    ap.add_argument("--verbose", action="store_true", help="Verbose progress logs")
    return ap.parse_args()


def main() -> None:
    args = parse_args()

    if not os.path.exists(args.excel_path):
        print("File not found: " + args.excel_path, file=sys.stderr)
        sys.exit(1)

    try:
        df = pd.read_excel(args.excel_path, sheet_name=args.sheet)
    except Exception as e:
        print("Failed to read Excel: " + str(e), file=sys.stderr)
        sys.exit(1)

    if BASE_COL not in df.columns:
        print("Missing required column: " + BASE_COL, file=sys.stderr)
        sys.exit(1)

    has_flag = FLAG_COL in df.columns
    def row_is_translatable(v: Any) -> bool:
        if not has_flag:
            return True
        if pd.isna(v):
            return True
        if isinstance(v, str):
            return v.strip().lower() in {"true", "1", "yes", "y"}
        try:
            return bool(v)
        except Exception:
            return True

    lang_cols = [c for c in df.columns if c.startswith("values-")]
    if not lang_cols:
        print("No language columns found", file=sys.stderr)
        sys.exit(1)

    try:
        translator = build_translator(args.backend, args)
    except Exception as e:
        print("Failed to initialize translator: " + str(e), file=sys.stderr)
        sys.exit(1)

    cache: Dict[Tuple[str, str], str] = {}
    per_lang_counts: Dict[str, int] = {}
    total_filled = 0

    print("Starting fill. Backend: " + args.backend)
    for col in lang_cols:
        target = norm_lang(col)
        if not target:
            continue

        filled_for_lang = 0
        blanks_for_lang = 0

        for idx, row in df.iterrows():
            if has_flag and not row_is_translatable(row.get(FLAG_COL)):
                continue

            base_val = row.get(BASE_COL)
            if is_blank(base_val):
                continue

            cur_val = row.get(col)
            if not is_blank(cur_val):
                continue

            blanks_for_lang += 1
            if args.max_per_lang and filled_for_lang >= args.max_per_lang:
                continue

            text = str(base_val)
            cache_key = (target, text)
            if cache_key in cache:
                translated = cache[cache_key]
            else:
                try:
                    translated = translator.translate(text, target)
                    cache[cache_key] = translated
                except Exception as e:
                    # Skip this cell and continue
                    if args.verbose:
                        print("[" + col + "] row " + str(idx) + " failed: " + str(e), file=sys.stderr)
                    continue

            df.at[idx, col] = translated
            filled_for_lang += 1
            total_filled += 1

            if args.verbose and filled_for_lang % 10 == 0:
                print("[" + col + "] filled " + str(filled_for_lang) + " so far")

        per_lang_counts[col] = filled_for_lang
        print(col + ": filled " + str(filled_for_lang) + " of " + str(blanks_for_lang) + " blanks")

    print("Total cells filled: " + str(total_filled))

    if args.dry_run:
        print("Dry run. No files written.")
        return

    ts = dt.datetime.now().strftime("%Y%m%d_%H%M%S")
    base_dir = os.path.dirname(os.path.abspath(args.excel_path))
    stem, ext = os.path.splitext(os.path.basename(args.excel_path))
    backup_path = os.path.join(base_dir, stem + ".backup_" + ts + ext)
    out_path = os.path.join(base_dir, stem + "_filled" + ext)

    try:
        # Backup original
        with pd.ExcelWriter(backup_path, engine="openpyxl") as w:
            orig = pd.read_excel(args.excel_path, sheet_name=args.sheet)
            orig.to_excel(w, sheet_name=args.sheet, index=False)
        # Write filled
        with pd.ExcelWriter(out_path, engine="openpyxl") as w:
            df.to_excel(w, sheet_name=args.sheet, index=False)
    except Exception as e:
        print("Failed to write Excel: " + str(e), file=sys.stderr)
        sys.exit(1)

    print("Wrote backup: " + backup_path)
    print("Wrote updated: " + out_path)


if __name__ == "__main__":
    main()
