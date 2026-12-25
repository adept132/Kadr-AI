# SPDX-License-Identifier: GPL-3.0-only
"""No user credentials or live requests. Check Pages routes and both binary channels."""
import importlib.util
import json
import re
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

root = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('landing', root/'scripts/site.py')
site = importlib.util.module_from_spec(spec)
spec.loader.exec_module(site)
repo = 'example/Kadr-AI'
version = re.search(r"versionName '([^']+)'", (root/'app/build.gradle').read_text('utf8'))[1]
tag = 'v'+version
url = f'https://github.com/{repo}/releases/download/{tag}/'


def asset(name):
    return dict(name=name, state='uploaded', size=100, browser_download_url=url+name)


assets = [asset(f'Kadr-AI-{version}.apk'), asset(f'Kadr-Windows-{version}-x64.zip'), asset('SHA256SUMS')]
release = dict(tag_name=tag, assets=assets)
assert site.downloads(repo,release)
for invalid in [dict(prerelease=True),dict(draft=True),dict(tag_name=tag+'-rc'),dict(assets=assets[:2]),
                dict(assets=[asset(f'Kadr-AI-Test-{version}.apk'),*assets[1:]]),
                dict(assets=[dict(assets[0],browser_download_url='https://example.com'),*assets[1:]]),
                dict(assets=[dict(assets[0],size=0),*assets[1:]])]:
    assert site.downloads(repo,dict(release,**invalid)) is None

with TemporaryDirectory() as temp:
    for n,base in enumerate(['','https://example.github.io/Kadr-AI/','https://example.org/']):
        # Resolve Windows short names in TEMP just as we resolve linked files below.
        out = Path(temp).resolve()/str(n)
        with patch.object(site.urllib.request,'urlopen') as call:
            call.return_value.__enter__.return_value.read.return_value = json.dumps(release)
            site.build(out,repo if base else '',base,bool(base))
            assert call.call_count == int(bool(base))
        for lang in ['en','ru']:
            page = out/('ru/index.html' if lang=='ru' else 'index.html')
            html = page.read_text('utf8')
            assert f'lang="{lang}"' in html and '[[' not in html and '{{' not in html
            assert (url in html) == bool(base) and 'Kadr-AI-Test' not in html
            code = 'EN' if lang=='ru' else 'RU'
            switch = ('../' if lang=='ru' else 'ru/') + ('' if base else 'index.html')
            assert f'aria-label="{code} · ' in html and f'href="{switch}">{code}</a>' in html
            if base:
                assert base+'social.png' in html and base+'ru/' in html
                address=base+('ru/' if lang=='ru' else '')
                assert f'<link rel="canonical" href="{address}">' in html
                for locale,href in [('ru',base+'ru/'),('en',base),('x-default',base)]:
                    assert f'hreflang="{locale}" href="{href}"' in html
                assert re.findall(r'<loc>(.*?)</loc>',(out/'sitemap.xml').read_text())==[base,base+'ru/']
                app=json.loads(re.search(r'<script type="application/ld\+json">(.*?)</script>',html)[1])
                assert app['url']==address and app['softwareVersion']==version
                assert app['downloadUrl']==[a['browser_download_url'] for a in assets[:2]]
                assert app['@id']==base+'#software' and app['offers']['url']==address+'#get'
                assert {app['name'],app['alternateName']}=={'Kadr AI','Кадр AI'}
                assert app['isAccessibleForFree'] and app['offers']['price']==0
                assert 'review' not in app and 'aggregateRating' not in app
                assert ('Скачать Кадр AI' if lang=='ru' else 'Download Kadr AI') in html
                assert ('docs/FAQ.md#ru' if lang=='ru' else 'docs/FAQ.md') in html
                assert app['@type']=='SoftwareApplication' and app['inLanguage']==['en','ru']
                draft=site.render(lang,repo,base,None)
                assert 'downloadUrl' not in draft and 'softwareVersion' not in draft
                assert '"offers"' not in draft and 'releases/download' not in draft
                assert ('Как собрать Кадр' if lang=='ru' else 'Build Kadr AI') in draft
                assert all(item['browser_download_url'] in html for item in assets)
            else:
                assert 'assembleDebug' in html and 'canonical' not in html
            ids = re.findall(r' id="([^"]+)"',html)
            assert len(ids)==len(set(ids))
            assert html.count('<h1>')==1
            for section in ('windows','android','notes','offline'):
                assert f'href="#{section}"' in html
            assert 'fetch(' not in (out/'demo.js').read_text('utf8')
            assert 'workflow' in ids and 'href="#workflow"' in html
            assert 'benchmarks' not in ids and 'paired-results.csv' not in html
            assert ('Авто · до пяти' if lang=='ru' else 'Auto · up to five') in html
            assert html.count('class="scene"') == 10
            assert html.count('class="chapter"') == 6
            targets = re.findall(r'aria-controls="([^"]+)"',html)
            assert all(t in ids for t in targets) and len(set(targets))==len(targets)
            assert {'course','general','paid','local','q5','integral','uncertain','full'} <= set(targets)
            assert ('С учётом материалов' if lang=='ru' else 'Use materials') in html
            for link in re.findall(r'(?:href|src)="([^"]+)"',html):
                if link.startswith('#'):
                    assert link[1:] in ids,link
                elif not link.startswith('https://'):
                    file = (page.parent/link).resolve()
                    if link.endswith('/'):file = file/'index.html'
                    assert file.is_relative_to(out) and file.is_file(),file
        assert all((out/f).is_file() for f in re.findall(r'url\((.*?)\)',(out/'site.css').read_text('utf8')))
for name,suffix in [('README.md','-en'), ('README.ru.md','')]:
    markdown=(root/name).read_text('utf8')
    for variant in ('','-mobile'):
        for ext in ('png','gif'):
            image=f'docs/images/comparison{variant}{suffix}.{ext}'
            assert image in markdown and (root/image).is_file()
    assert 'prefers-reduced-motion: reduce' in markdown
print('PASS comparison assets and interactive examples')
print('PASS offline preview, project prefix, domain root, anchor links, both locales and stable release filter')
