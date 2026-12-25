# SPDX-License-Identifier: GPL-3.0-only
"""Build the static site offline or use --latest to resolve GitHub release assets."""
import argparse
import json
import re
import shutil
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WEB = ROOT / 'website'


def theme():
    palette = json.loads((ROOT/'branding/palette.json').read_text('utf8'))

    def block(name):
        props = dict(palette['fixed'], **palette[name])
        return 'color-scheme:'+name+';' + ''.join('--'+k+':'+v+';' for k,v in props.items())

    dark = block('dark')
    return (':root{'+block('light')+'}\n@media(prefers-color-scheme:dark){:root:not([data-theme]){'+dark+'}}\n'
            ':root[data-theme=dark]{'+dark+'}\n')


def downloads(repo, release):
    """Allow only the public channel and an exact pair of assets for one stable tag."""
    if not release or release.get('draft') or release.get('prerelease'):
        return None
    tag = release.get('tag_name','')
    if not re.fullmatch(r'v[0-9]+\.[0-9]+\.[0-9]+',tag):
        return None
    files = []
    for name in [f'Kadr-AI-{tag[1:]}.apk',f'Kadr-Windows-{tag[1:]}-x64.zip','SHA256SUMS']:
        url = f'https://github.com/{repo}/releases/download/{tag}/{name}'
        if not any(a.get('name') == name and a.get('browser_download_url') == url
                   and a.get('state') == 'uploaded' and a.get('size',0)>0 for a in release.get('assets',[])):
            return None
        files.append(url)
    return tag, *files


def latest(repo):
    with urllib.request.urlopen('https://api.github.com/repos/'+repo+'/releases/latest',timeout=20) as response:
        result = downloads(repo,json.load(response))
    if not result:
        raise ValueError('Missing stable release files. Keep the previous site online.')
    return result


def render(lang, repo, url, release):
    ru = lang=='ru'
    base = '../' if ru else ''
    seo = ''
    title = 'Кадр AI' if ru else 'Kadr AI'
    if release:
        topcta,herocta,downloadtitle = (('Скачать','Скачать Кадр AI','Скачать Кадр AI') if ru
            else ('Download','Download Kadr AI','Download Kadr AI'))
    else:
        topcta,herocta,downloadtitle = (('Сборка','Как собрать Кадр','Сборка Кадра AI') if ru
            else ('Build','Build Kadr AI','Build Kadr AI'))
    if url:
        address = url+('ru/' if ru else '')
        seo = f'<link rel="canonical" href="{address}">\n<meta property="og:url" content="{address}">\n'
        seo += f'<meta property="og:image" content="{url}social.png">\n<meta name="twitter:card" content="summary_large_image">\n'
        for language,alternate in [('en',url),('ru',url+'ru/'),('x-default',url)]:
            seo += f'<link rel="alternate" hreflang="{language}" href="{alternate}">\n'
        seo += '<meta property="og:site_name" content="Kadr AI">\n'
        seo += f'<meta property="og:locale" content="{"ru_RU" if ru else "en_US"}">\n'
        seo += f'<meta property="og:locale:alternate" content="{"en_US" if ru else "ru_RU"}">\n'
        seo += '<meta property="og:image:width" content="1280">\n<meta property="og:image:height" content="640">\n'
        app = {
            '@context': 'https://schema.org', '@type': 'SoftwareApplication',
            '@id': url+'#software', 'name': title, 'alternateName': 'Kadr AI' if ru else 'Кадр AI',
            'url': address, 'image': url+'social.png', 'isAccessibleForFree': True,
            'description': ('Кадр AI объединяет снимки задачи, ищет по лекциям и показывает ответы по номерам.'
                            if ru else 'Kadr AI groups screenshots, searches lecture notes and shows answers by question number.'),
            'applicationCategory': 'EducationalApplication', 'inLanguage': ['en', 'ru'],
            'operatingSystem': ['Android 9+', 'Windows 10/11 x64'],
            'license': 'https://spdx.org/licenses/GPL-3.0-only.html'
        }
        if release:
            app.update(softwareVersion=release[0][1:], downloadUrl=list(release[1:3]),
                       offers={'@type':'Offer','price':0,'url':address+'#get'})
        seo += '<script type="application/ld+json">'+json.dumps(app,ensure_ascii=False).replace('<',r'\u003c')+'</script>\n'
    github = 'https://github.com/'+repo
    link = f'<a href="{github}">GitHub</a>' if repo else ''
    if release:
        tag,apk,win,sums = release
        action = f"""<div class="actions"><a class="primary" href="{apk}">Android APK · {tag}</a>
<a class="primary" href="{win}">Windows x64 · {tag}</a></div>
<p>[[Compare the file hash with|Сверьте хеш файла с]] <a href="{sums}">SHA256SUMS</a>.
[[Extract the entire Windows ZIP. Executables are unsigned.|Распакуйте весь ZIP для Windows. У файлов нет подписи Authenticode.]]</p>
<a href="{github}/releases/tag/{tag}">[[Source, dependencies and release notes|Исходники, зависимости и описание выпуска]]</a>"""
    else:
        action = r"""<h3>[[Build from source|Сборка из исходников]]</h3>
<p>[[Downloads will appear after the first public release. On Windows with JDK 17, run the command for your platform from the source root.|Ссылки на скачивание появятся после первого публичного выпуска. В Windows с JDK 17 выполните команду для своей платформы из папки исходников.]]</p>
<p>Android SDK 35<br><code>.\gradlew.bat :app:assembleDebug</code></p>
<p>Windows x64 · Python 3.10+<br><code>py windows/standalone/build.py</code></p>
[[See docs/BUILD.md for prerequisites.|Полный список зависимостей есть в docs/BUILD.md.]]"""
    if repo:
        doc = 'START.md' if ru else 'START.en.md'
        faq = 'FAQ.md#ru' if ru else 'FAQ.md'
        action += f'<p><a href="{github}/blob/HEAD/docs/{doc}">[[Installation and setup|Установка и настройка]]</a> · <a href="{github}/blob/HEAD/docs/{faq}">[[Troubleshooting|Помощь при ошибках]]</a></p>'
    page = (WEB/'page.html').read_text('utf8').replace('{{download}}',action)
    for name in ['faq','clients','comparison','features','shots']:
        page = page.replace('{{'+name+'}}',(WEB/(name+'.html')).read_text('utf8'))
    switch_url = ('../' if ru else 'ru/') + ('' if url else 'index.html')
    fields = dict(base=base,lang=lang,repo=link,seo=seo,switch_url=switch_url,suffix='' if ru else '-en',
                  arrow='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m5 9 7 7 7-7"/></svg>')
    fields.update(topcta=topcta,herocta=herocta,downloadtitle=downloadtitle,
        thumbs='<span>r &nbsp; sₓ &nbsp; sᵧ</span><span>1. b<br>2. R²</span>',
        cursor='<svg class="cursor" viewBox="0 0 24 24" aria-hidden="true"><path d="m3 2 17 10-8 1-3 8Z"/></svg>',
        up='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 20V4m-7 7 7-7 7 7"/></svg>')
    page = re.sub(r'\[\[([^|]+)\|([^\]]+)\]\]',lambda m:m[2 if ru else 1],page)
    return re.sub(r'\{\{(\w+)\}\}',lambda m:fields[m[1]],page)


def build(out,repo='',url='',fetch=False):
    if repo and not re.fullmatch(r'[A-Za-z0-9-]+/[A-Za-z0-9_][A-Za-z0-9_.-]*',repo):
        raise ValueError('Expected owner/repo')
    if url:
        url = url.rstrip('/')+'/'
        if not re.fullmatch(r'https://[a-zA-Z0-9.-]+/[a-zA-Z0-9_./-]*',url) or '..' in url:
            raise ValueError('Expected HTTPS site base')
    if fetch and not repo:
        raise ValueError('Repository required')
    release = latest(repo) if fetch else None
    out = Path(out)
    if out.exists() and any(out.iterdir()):
        raise ValueError('Choose an empty site output folder')
    (out/'ru').mkdir(parents=True,exist_ok=True)
    for lang,path in [('en','index.html'),('ru','ru/index.html')]:
        (out/path).write_text(render(lang,repo,url,release),encoding='utf8')
    (out/'theme.css').write_text(theme(),encoding='utf8')
    for f in ('demo.js','site.css','latin.woff2','cyrillic.woff2','Manrope-OFL.txt'):
        shutil.copyfile(WEB/f,out/f)
    for f in ['android','android-en','windows','windows-en']:
        shutil.copyfile(ROOT/'docs/images'/(f+'.png'),out/(f+'.png'))
    for f in ['branding/logo/kadr.svg','branding/icons/micro.svg','branding/social.png']:
        shutil.copyfile(ROOT/f,out/Path(f).name)
    shutil.copyfile(ROOT/'LICENSE',out/'LICENSE.txt')
    if url:
        (out/'sitemap.xml').write_text('<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">'+
            ''.join(f'<url><loc>{url}{suffix}</loc></url>' for suffix in ('','ru/'))+'</urlset>',encoding='utf8')


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('output',type=Path)
    parser.add_argument('--repository',default='')
    parser.add_argument('--url',default='')
    parser.add_argument('--latest',action='store_true')
    args=parser.parse_args()
    build(args.output,args.repository,args.url,args.latest)
