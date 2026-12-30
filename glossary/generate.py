"""Run after editing terms.txt. Both builds commit the generated tables."""
import json, re, unicodedata
from pathlib import Path

root = Path(__file__).resolve().parents[1]
terms = {}
for row in (root/'glossary/terms.txt').read_text('utf8').splitlines():
    target, aliases = row.split('=', 1)
    for alias in aliases.split('|'):
        key = ''.join(c for c in alias if unicodedata.category(c) != 'Mn')
        key = key.translate(str.maketrans('يىكأإٱآة‌', 'ییکااااه ')).lower()
        if not key or '?' in key or '=' in key or not target:
            raise ValueError(row)
        if terms.setdefault(key, target) != target:
            raise ValueError((key, terms[key], target))

def write(path, begin, end, body):
    path = root/path
    src = path.read_text('utf8')
    start = src.index(begin) + len(begin)
    path.write_text(src[:start]+'\n'+body+'\n'+src[src.index(end,start):], 'utf8')

quote = lambda s: json.dumps(s, ensure_ascii=False)
write('windows/english-terms.js','  var RAW_BUILTIN = [','  ];',
      '\n'.join(f'    [{quote(k)}, {quote(v)}],' for k,v in terms.items()))
write('android/src/ir/milad/floatingmic/EnglishTerms.java',
      '        Map<String, String> m = new LinkedHashMap<>();','        return Collections.unmodifiableMap(m);',
      '\n'.join(f'        put(m, {quote(k)}, {quote(v)});' for k,v in terms.items()))
print(len(terms),'aliases,',len(set(terms.values())),'outputs')
