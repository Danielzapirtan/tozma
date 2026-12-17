# Warehouse finder

A Python 3.10+ standard-library CLI that searches public Bing RSS and DuckDuckGo
HTML results for footwear-repair material suppliers in Bucharest and nearby
Ilfov towns. It expands Romanian search phrases across locations and result
pages, deduplicates URLs, ranks likely matches, and saves discoveries as it
runs. It does not crawl listing pages or verify that a business is open or
selling the advertised materials.

Run from this directory:

```sh
python3 app.py --minutes 20
```

By default, the tool waits at least two seconds between requests, runs for no
more than 20 minutes, and saves JSON to `results.json` next to the script. It
needs an internet connection; it has no third-party Python dependencies.

Useful options:

```sh
python3 app.py --minutes 30 --output ~/warehouse-leads.json
python3 app.py --minutes 10 --resume --extra-query "furnituri pantofi en gros"
python3 app.py --engines bing --pages 2 --max-requests 80
```

The public search services may limit or change their responses. The tool stops
using an engine for the current run after an HTTP 403, 429, or 503, and does not
try to bypass blocks. Review results manually before adding any listing to the
directory; a search result is only a lead, not a verified supplier.
