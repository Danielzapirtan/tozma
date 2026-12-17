#!/usr/bin/env python3
"""Polite, long-running web search for footwear-repair material suppliers."""

from __future__ import annotations

import argparse
import html
from html.parser import HTMLParser
import json
import os
from pathlib import Path
import sys
import tempfile
import time
import unicodedata
from datetime import datetime, timezone
from urllib.error import HTTPError, URLError
from urllib.parse import parse_qs, parse_qsl, urlencode, urlparse, urlunparse
from urllib.request import Request, urlopen
import xml.etree.ElementTree as ET


USER_AGENT = "TozmaWarehouseFinder/1.0 (personal research; paced public search)"
DEFAULT_OUTPUT = Path(__file__).with_name("results.json")

SEARCH_TERMS = (
    "depozit materiale cizmărie",
    "depozit materiale pentru încălțăminte",
    "furnituri cizmărie",
    "materiale cizmărie",
    "furnizor piele naturală tăbăcărie",
    "depozit piele naturală",
    "tălpi flecuri accesorii încălțăminte en-gros",
    "furnizor materiale reparat pantofi",
    "magazin consumabile cizmărie",
    "distribuitor articole cizmărie",
    "materiale pentru pantofari",
    "producător distribuitor tălpi",
    "depozit marochinărie materiale",
    "adezivi și materiale încălțămint"e,
)

AREAS = (
    "București",
    "Ilfov",
    "Voluntari",
    "Chitila",
    "Otopeni",
    "Pantelimon",
    "Popești-Leordeni",
    "Bragadiru",
    "Buftea",
    "Chiajna",
    "Mogoșoaia",
    "Jilava",
    "Afumați",
)

RELEVANCE_TERMS = (
    "cizmar",
    "cizmarie",
    "incaltaminte",
    "pantofar",
    "talpa",
    "flec",
    "marochinar",
    "tabacar",
    "piele",
    "furnitura",
    "material",
    "depozit",
    "en gros",
    "en-gros",
    "distribuitor",
    "furnizor",
)

RELEVANCE_TERMS = (
        "talpi",
        "flecuri",
        "durocol",
)


def fold_text(value: str) -> str:
    decomposed = unicodedata.normalize("NFKD", value.casefold())
    return "".join(char for char in decomposed if not unicodedata.combining(char))


def build_queries(extra_terms: list[str]) -> list[str]:
    terms = list(SEARCH_TERMS)
    terms.extend(term.strip() for term in extra_terms if term.strip())
    return [f"{term} {area}" for term in terms for area in AREAS]


def canonical_url(value: str) -> str | None:
    value = html.unescape(value.strip())
    parsed = urlparse(value)
    if parsed.hostname and (
        parsed.hostname == "duckduckgo.com" or parsed.hostname.endswith(".duckduckgo.com")
    ) and parsed.path == "/l/":
        value = parse_qs(parsed.query).get("uddg", [value])[0]
        parsed = urlparse(value)
    if parsed.scheme not in ("http", "https") or not parsed.hostname:
        return None
    clean_query = [
        (key, val)
        for key, val in parse_qsl(parsed.query)
        if not key.casefold().startswith("utm_") and key.casefold() not in {"fbclid", "gclid"}
    ]
    return urlunparse(
        (parsed.scheme.lower(), parsed.netloc.lower(), parsed.path or "/", "", urlencode(clean_query), "")
    )


def relevance_score(title: str, snippet: str, url: str) -> int:
    text = fold_text(f"{title} {snippet} {url}")
    return sum(2 if term in text else 0 for term in RELEVANCE_TERMS)


class DuckDuckGoParser(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.results: list[dict[str, str]] = []
        self._active: tuple[str, str, list[str], str] | None = None

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        attributes = dict(attrs)
        classes = set((attributes.get("class") or "").split())
        if "result__a" in classes and tag == "a":
            self._active = ("title", tag, [], attributes.get("href") or "")
        elif "result__snippet" in classes:
            self._active = ("snippet", tag, [], "")

    def handle_data(self, data: str) -> None:
        if self._active:
            self._active[2].append(data)

    def handle_endtag(self, tag: str) -> None:
        if not self._active or tag != self._active[1]:
            return
        kind, _, pieces, href = self._active
        text = " ".join(" ".join(pieces).split())
        if kind == "title" and text and href:
            self.results.append({"title": text, "url": href, "snippet": ""})
        elif kind == "snippet" and text and self.results:
            self.results[-1]["snippet"] = text
        self._active = None


def parse_duckduckgo(payload: str) -> list[dict[str, str]]:
    parser = DuckDuckGoParser()
    parser.feed(payload)
    results = []
    for item in parser.results:
        url = canonical_url(item["url"])
        if url:
            results.append({**item, "url": url})
    return results


def parse_bing_rss(payload: bytes) -> list[dict[str, str]]:
    root = ET.fromstring(payload)
    results = []
    for item in root.iter():
        if item.tag.rsplit("}", 1)[-1] != "item":
            continue
        fields = {child.tag.rsplit("}", 1)[-1]: (child.text or "").strip() for child in item}
        url = canonical_url(fields.get("link", ""))
        if url and fields.get("title"):
            results.append(
                {
                    "title": html.unescape(fields["title"]),
                    "url": url,
                    "snippet": html.unescape(fields.get("description", "")),
                }
            )
    return results


def fetch(url: str, timeout: float) -> bytes:
    request = Request(url, headers={"User-Agent": USER_AGENT, "Accept": "text/html, application/rss+xml"})
    with urlopen(request, timeout=timeout) as response:
        return response.read()


def search_engine(engine: str, query: str, page: int, timeout: float) -> list[dict[str, str]]:
    offset = page * 30
    if engine == "duckduckgo":
        url = "https://html.duckduckgo.com/html/?" + urlencode({"q": query, "s": offset, "kl": "ro-ro"})
        return parse_duckduckgo(fetch(url, timeout).decode("utf-8", errors="replace"))
    url = "https://www.bing.com/search?" + urlencode(
        {"q": query, "format": "rss", "first": offset + 1, "count": 10, "setlang": "ro"}
    )
    return parse_bing_rss(fetch(url, timeout))


def now_utc() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def load_results(path: Path, resume: bool) -> dict[str, dict]:
    if not resume or not path.exists():
        return {}
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        rows = data.get("results", [])
        if not isinstance(rows, list):
            raise ValueError("results must be a list")
        return {row["url"]: row for row in rows if isinstance(row, dict) and row.get("url")}
    except (OSError, json.JSONDecodeError, KeyError, ValueError) as error:
        raise ValueError(f"Cannot resume from {path}: {error}") from error


def save_results(path: Path, results: dict[str, dict], metadata: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    content = json.dumps(
        {**metadata, "results": sorted(results.values(), key=lambda row: (-row["score"], row["title"].casefold()))},
        ensure_ascii=False,
        indent=2,
    )
    temporary_path: str | None = None
    try:
        with tempfile.NamedTemporaryFile(
            "w", encoding="utf-8", dir=path.parent, prefix=f".{path.name}.", delete=False
        ) as temporary:
            temporary.write(content + "\n")
            temporary_path = temporary.name
        os.replace(temporary_path, path)
    finally:
        if temporary_path and os.path.exists(temporary_path):
            os.unlink(temporary_path)


def add_results(
    results: dict[str, dict], found: list[dict[str, str]], engine: str, query: str, timestamp: str
) -> int:
    additions = 0
    for item in found:
        url = canonical_url(item["url"])
        if not url:
            continue
        row = results.get(url)
        if row is None:
            row = {
                **item,
                "score": relevance_score(item["title"], item["snippet"], url),
                "first_seen": timestamp,
                "last_seen": timestamp,
                "engines": [],
                "queries": [],
            }
            results[url] = row
            additions += 1
        else:
            if len(item["snippet"]) > len(row.get("snippet", "")):
                row["snippet"] = item["snippet"]
            if len(item["title"]) > len(row.get("title", "")):
                row["title"] = item["title"]
            row["score"] = relevance_score(row["title"], row["snippet"], url)
            row["last_seen"] = timestamp
        if engine not in row["engines"]:
            row["engines"].append(engine)
        if query not in row["queries"]:
            row["queries"].append(query)
    return additions


def positive_float(value: str) -> float:
    try:
        parsed = float(value)
    except ValueError as error:
        raise argparse.ArgumentTypeError("must be a number") from error
    if parsed <= 0:
        raise argparse.ArgumentTypeError("must be greater than zero")
    return parsed


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Search public web results for cizmărie/footwear-material suppliers around Bucharest."
    )
    parser.add_argument("--minutes", type=positive_float, default=20, help="time budget, maximum 120 (default: 20)")
    parser.add_argument("--delay", type=positive_float, default=2.0, help="seconds between requests (minimum 1.5)")
    parser.add_argument("--pages", type=int, default=3, help="result pages per query and engine (1-10, default: 3)")
    parser.add_argument("--timeout", type=positive_float, default=15, help="request timeout in seconds")
    parser.add_argument("--max-requests", type=int, default=0, help="request cap; 0 means no extra cap")
    parser.add_argument("--engines", default="bing,duckduckgo", help="comma-separated: bing,duckduckgo")
    parser.add_argument("--extra-query", action="append", default=[], help="add a search phrase; may be repeated")
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT, help=f"JSON output (default: {DEFAULT_OUTPUT})")
    parser.add_argument("--resume", action="store_true", help="merge new findings into an existing output file")
    args = parser.parse_args(argv)
    if args.minutes > 120:
        parser.error("--minutes cannot exceed 120")
    if args.delay < 1.5:
        parser.error("--delay must be at least 1.5 seconds to avoid overloading public search services")
    if not 1 <= args.pages <= 10:
        parser.error("--pages must be between 1 and 10")
    if args.max_requests < 0:
        parser.error("--max-requests cannot be negative")
    args.engines = [engine.strip().lower() for engine in args.engines.split(",") if engine.strip()]
    if not args.engines or any(engine not in {"bing", "duckduckgo"} for engine in args.engines):
        parser.error("--engines must contain bing and/or duckduckgo")
    return args


def run(args: argparse.Namespace) -> int:
    try:
        results = load_results(args.output, args.resume)
    except ValueError as error:
        print(error, file=sys.stderr)
        return 2
    queries = build_queries(args.extra_query)
    plan = [
        (query, page, engine)
        for page in range(args.pages)
        for query in queries
        for engine in args.engines
    ]
    deadline = time.monotonic() + args.minutes * 60
    metadata = {
        "project": "Tozma warehouse finder",
        "search_started": now_utc(),
        "region": "Bucharest and nearby Ilfov",
        "engines": args.engines,
        "query_count": len(queries),
        "pages_per_query": args.pages,
        "minimum_request_delay_seconds": args.delay,
        "verification": "Search results are leads, not verified business listings.",
        "errors": [],
        "requests_completed": 0,
    }

    print(
        f"Starting {len(plan)} paced searches ({len(queries)} query variants; "
        f"{args.minutes:g}-minute budget). Results: {args.output}",
        flush=True,
    )
    if args.resume and results:
        print(f"Resuming with {len(results)} existing result URLs.", flush=True)

    last_request = 0.0
    additions = 0
    disabled_engines: set[str] = set()
    try:
        for index, (query, page, engine) in enumerate(plan, start=1):
            if engine in disabled_engines:
                continue
            if time.monotonic() >= deadline or (
                args.max_requests and metadata["requests_completed"] >= args.max_requests
            ):
                break
            wait = args.delay - (time.monotonic() - last_request)
            if last_request and wait > 0:
                if time.monotonic() + wait >= deadline:
                    break
                time.sleep(wait)
            try:
                found = search_engine(engine, query, page, args.timeout)
                additions += add_results(results, found, engine, query, now_utc())
            except HTTPError as error:
                message = f"{engine} page {page + 1}, {query!r}: HTTP {error.code}"
                metadata["errors"].append(message)
                print(f"Search failed: {message}", file=sys.stderr, flush=True)
                if error.code in {403, 429, 503}:
                    disabled_engines.add(engine)
                    print(
                        f"Pausing {engine} for this run after an access/rate-limit response.",
                        file=sys.stderr,
                        flush=True,
                    )
            except (URLError, TimeoutError, OSError, ET.ParseError, ValueError) as error:
                message = f"{engine} page {page + 1}, {query!r}: {error}"
                metadata["errors"].append(message)
                print(f"Search failed: {message}", file=sys.stderr, flush=True)
            last_request = time.monotonic()
            metadata["requests_completed"] += 1
            metadata["last_saved"] = now_utc()
            save_results(args.output, results, metadata)
            print(
                f"[{index}/{len(plan)}] {engine} p{page + 1}: "
                f"{len(results)} unique results (+{additions} new) — {query}",
                flush=True,
            )
    except KeyboardInterrupt:
        print("\nStopped by user; saving current results.", flush=True)
    metadata["search_finished"] = now_utc()
    metadata["unique_results"] = len(results)
    metadata["new_results_this_run"] = additions
    save_results(args.output, results, metadata)
    print(
        f"Finished: {len(results)} unique leads ({additions} new this run). "
        f"Review {args.output}; check each business before trusting or visiting.",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(run(parse_args()))
