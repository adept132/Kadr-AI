# SPDX-License-Identifier: GPL-3.0-only
import datetime as dt
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]/'scripts'))
import model_watch as watch

today = dt.date(2026, 12, 24)
rows = [dict(id='gpt-5', provider='OPENAI', until='2027-01-14', replacement='example')]
def fixture(url):
    return ['Retirement', 'gpt-5', 'January 14']

text, baseline, errors = watch.report(rows, {}, today, fixture)
assert errors == 0 and len(baseline) == len(watch.SOURCES) and '21 days' in text
text, same, errors = watch.report(rows, baseline, today, fixture)
assert same == baseline and '— changed' not in text
def partial(url):
    if url == watch.SOURCES['ChatGPT']:
        raise TimeoutError()
    return ['Retirement', 'gpt-5.4', 'January 16']
text, changed, errors = watch.report(rows, baseline, today, partial)
assert errors == 1 and '— changed' in text and 'unavailable' in text
assert changed['ChatGPT'] == baseline['ChatGPT'] and not changed['OpenAI API']['models']
print('PASS deadlines, model IDs, changed content, unavailable sources and snapshot recovery')
