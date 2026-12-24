"""Takes out of the built page renderer the language and currency tables TeaVM's String.format brings along (the app formats with Locale.US only)."""
import re, sys
f = sys.argv[1]; s = open(f, encoding='utf-8').read(); n0 = len(s)
def end(s, i):   # index past the bracket that closes the one at i (strings skipped)
    d = 0; j = i
    while True:
        c = s[j]
        if c == '"':
            j += 1
            while s[j] != '"': j += 2 if s[j] == '\\' else 1
        elif c in '{[': d += 1
        elif c in '}]':
            d -= 1
            if d == 0: return j + 1
        j += 1
for pat, empty in ((r'return (?=\{"[A-Za-z-]+":\{"value":"[a-z]{2,3}-[A-Z][a-z]{3}-)', '{}'), (r'return (?=\[\{"code":"[A-Z]{3}","numericCode")', '[]'), (r'return (?=\{"[A-Z]{2}":\{"value":"[A-Z]{3}"\})', '{}')):
    m = re.search(pat, s); assert m, pat
    s = s[:m.end()] + empty + s[end(s, m.end()):]
open(f, 'w', encoding='utf-8', newline='\n').write(s); print('post', n0, '->', len(s))
