# SPDX-License-Identifier: GPL-3.0-only
"""Read public provider bulletins. No account access, price changes or publication."""
import argparse
import concurrent.futures
import datetime as dt
import hashlib
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import urllib.request
import urllib.parse

ROOT = Path(__file__).resolve().parents[1]
SOURCES = {
    'OpenAI API': 'https://developers.openai.com/api/docs/deprecations',
    'OpenAI pricing': 'https://developers.openai.com/api/docs/pricing',
    'ChatGPT': 'https://help.openai.com/en/articles/9624314-model-release-notes',
    'Gemini': 'https://ai.google.dev/gemini-api/docs/deprecations',
    'Claude': 'https://platform.claude.com/docs/en/about-claude/model-deprecations',
    'Groq': 'https://console.groq.com/docs/deprecations',
    'Mistral': 'https://docs.mistral.ai/models.md',
    'OpenRouter': 'https://openrouter.ai/changelog',
}
HOSTS = {urllib.parse.urlparse(url).hostname for url in SOURCES.values()} | {
    'aistudio.google.com', 'docs.claude.com', 'platform.openai.com'}
SIGNAL = re.compile(r'deprecat|retir|sunset|shut.?down|discontinu|remov|migration|replac|end.of.life|legacy', re.I)


class Redirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        u = urllib.parse.urlparse(newurl)
        if u.scheme != 'https' or u.hostname not in HOSTS or u.username or u.port:
            raise ValueError('redirect')
        return super().redirect_request(req, fp, code, msg, headers, newurl)


class Page(HTMLParser):
    def __init__(self):
        super().__init__()
        self.skip = 0
        self.parts = []

    def handle_starttag(self, tag, attrs):
        if tag in ('script', 'style', 'nav', 'footer', 'svg'):
            self.skip += 1

    def handle_endtag(self, tag):
        if tag in ('script', 'style', 'nav', 'footer', 'svg'):
            self.skip = max(0, self.skip-1)
        elif tag in ('tr', 'p', 'li', 'h1', 'h2', 'h3', 'article'):
            self.parts.append('\n')

    def handle_data(self, data):
        if not self.skip:
            self.parts.append(data+' ')


def fetch(url):
    req = urllib.request.Request(url, headers={'User-Agent': 'KadrAI-ReleaseWatch/1.0'})
    with urllib.request.build_opener(Redirect).open(req, timeout=20) as response:
        raw = response.read(8_000_001)
        if len(raw) > 8_000_000:
            raise ValueError('oversized page')
    page = Page()
    page.feed(raw.decode('utf8', 'replace'))
    lines = [' '.join(s.split()) for s in ''.join(page.parts).splitlines()]
    if len(''.join(lines)) < 400 or 'just a moment...' in ' '.join(lines[:3]).lower():
        raise ValueError('no usable page')
    return [s for s in lines if s]


def inspect(name, lines, rows):
    ids = {row['id'] for row in rows}
    candidates = []
    hits = set()
    for index, line in enumerate(lines):
        matches = {m for m in ids if re.search(r'(?<![\w./-])'+re.escape(m)+r'(?![\w.-])', line, re.I)}
        if SIGNAL.search(line) or matches:
            # Provider pages sometimes split the deadline, model and price into adjacent cells.
            candidates.extend(lines[max(0,index-4):index+6])
            hits.update(matches)
    if not candidates and name == 'OpenRouter':
        candidates = lines[:150]
    if not candidates:
        raise ValueError('no relevant text')
    return dict(digest=hashlib.sha256('\n'.join(candidates).encode()).hexdigest(),
                models=sorted(hits), lines=len(candidates))


def report(rows, previous, today, reader=fetch):
    state = dict(previous)
    out = ['# Kadr AI · Model watch · '+today.isoformat(), '',
           'Review notices manually. A mention is not a shutdown. No credentials or catalog changes.', '',
           '## Catalog deadlines (UTC)', '']
    for row in sorted(rows, key=lambda r: r['until']):
        if not row['until']:
            continue
        days = (dt.date.fromisoformat(row['until'])-today).days
        if days > 120:
            continue
        when = 'past' if days < 0 else f'{days} days'
        out.append(f"- {row['provider']} `{row['id']}` — {row['until']} ({when}) → `{row['replacement'] or 'manual'}`")
    out += ['', '## Public sources', '']
    failures = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        jobs = {k: pool.submit(reader, u) for k, u in SOURCES.items()}
        for name, job in jobs.items():
            link = f'[{name}]({SOURCES[name]})'
            try:
                item = inspect(name, job.result(), rows)
            except Exception as error:
                failures += 1
                reason = getattr(error, 'code', type(error).__name__)
                out.append(f'- {link} — unavailable ({reason}). Check manually.')
                continue
            old = previous.get(name)
            flag = 'baseline' if not old else 'changed' if item != old else 'unchanged'
            out.append(f"- {link} — {flag}, {item['lines']} relevant lines. IDs mentioned: "
                       + (', '.join(item['models']) or 'none'))
            state[name] = item
    return '\n'.join(out)+'\n', state, failures


if __name__ == '__main__':
    cli = argparse.ArgumentParser()
    cli.add_argument('output', type=Path)
    cli.add_argument('--strict', action='store_true')
    args = cli.parse_args()
    args.output.mkdir(exist_ok=True, parents=True)
    rows = json.loads((ROOT/'catalog/models.json').read_text('utf8'))['models']
    snapshot = args.output/'snapshot.json'
    baseline = snapshot if snapshot.exists() else ROOT/'catalog/watch-baseline.json'
    previous = json.loads(baseline.read_text('utf8')) if baseline.exists() else {}
    text, state, failures = report(rows, previous, dt.datetime.now(dt.timezone.utc).date())
    (args.output/'report.md').write_text(text, encoding='utf8')
    snapshot.write_text(json.dumps(state, indent=2, sort_keys=True)+'\n', encoding='utf8')
    print(f'Model watch · {len(SOURCES)-failures}/{len(SOURCES)} sources · {args.output}')
    if args.strict and failures:
        raise SystemExit(1)
