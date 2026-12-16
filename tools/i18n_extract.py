#!/usr/bin/env python
"""APP-64 L2 helper: moves the English texts of a Kotlin file into the catalog.

  python tools/i18n_extract.py FILE --prefix log.attacks --calls note,rollNote [--all] [--dry] [--skip-line N,N] [--skip-pat REGEX]
  python tools/i18n_extract.py --merge BATCH.json          # adds Spanish texts ({key: text}) to es.json (checks the placeholders)

Without --all only the literals inside calls of --calls are converted; with --all every text-like literal of the file is.
A literal with ${expr} becomes `Tr.t("key", "name" to expr)`, a known data name inside the text becomes a placeholder filled by Names.*.
--dry prints what it would do and writes nothing. Not part of the build or the tests.
"""
import json, re, sys, os, argparse

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAT = os.path.join(ROOT, 'engine/src/main/resources/i18n')
DATA = os.path.join(ROOT, 'engine/src/main/resources/data/v1.1')


def load_json(p):
    with open(p, encoding='utf-8') as f:
        return json.load(f)


def save_catalog(p, d):
    text = json.dumps(dict(sorted(d.items())), indent=1, ensure_ascii=False) + '\n'   # built first: a failure never truncates the file
    with open(p, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)


# ---------------------------------------------------------------- Kotlin literal scanner
ESC = {'n': '\n', 't': '\t', '"': '"', '\\': '\\', '$': '$', "'": "'", 'r': '\r', 'b': '\b'}


def match_brace(s, i):
    """i is just after a `${`; returns the index of its closing brace."""
    depth = 1
    while i < len(s):
        c = s[i]
        if c == '"':
            if s.startswith('"""', i):
                i = s.index('"""', i + 3) + 3
                continue
            _, i = parse_string(s, i)
            continue
        if c == "'":
            j = i + 1
            if s[j] == '\\':
                j += 2
                while s[j] != "'":
                    j += 1
            else:
                j += 1
            if s[j] == "'":
                i = j + 1
                continue
        if c == '{':
            depth += 1
        elif c == '}':
            depth -= 1
            if depth == 0:
                return i
        i += 1
    raise ValueError('unbalanced ${')


def parse_string(s, i):
    """s[i] is a quote. Returns (parts, end) with parts a list of ('t', text) / ('e', expr)."""
    parts, buf, j = [], [], i + 1
    while True:
        c = s[j]
        if c == '\\':
            n = s[j + 1]
            if n == 'u':
                cp = int(s[j + 2:j + 6], 16)
                j += 6
                if 0xD800 <= cp <= 0xDBFF and s.startswith('\\u', j):
                    lo = int(s[j + 2:j + 6], 16)
                    cp = 0x10000 + ((cp - 0xD800) << 10) + (lo - 0xDC00)
                    j += 6
                buf.append(chr(cp))
            else:
                buf.append(ESC[n])
                j += 2
        elif c == '"':
            if buf:
                parts.append(('t', ''.join(buf)))
            return parts, j + 1
        elif c == '$' and s[j + 1] == '{':
            if buf:
                parts.append(('t', ''.join(buf)))
                buf = []
            k = match_brace(s, j + 2)
            parts.append(('e', s[j + 2:k]))
            j = k + 1
        elif c == '$' and (s[j + 1].isalpha() or s[j + 1] == '_'):
            m = re.match(r'[A-Za-z_][A-Za-z0-9_]*', s[j + 1:])
            if buf:
                parts.append(('t', ''.join(buf)))
                buf = []
            parts.append(('e', m.group()))
            j += 1 + len(m.group())
        else:
            buf.append(c)
            j += 1


# ---------------------------------------------------------------- data names
def data_names():
    """{english name: (kind helper, id)} for the names that may stand inside a text."""
    out = {}
    def add(items, kind):
        for it in items:
            n = it['name'].split(' (')[0]
            if len(n) > 3 and n != n.upper():
                out.setdefault(n, (kind, it['id']))
    add(load_json(DATA + '/rules.json')['items'], 'rule')
    add(load_json(DATA + '/weapons.json')['items'], 'weapon')
    add(load_json(DATA + '/models.json')['items'], 'model')
    return out


# words that are a name in the data and also ordinary text, a keyword or a term kept in English (the glossary)
STOP = {'Warband', 'Turn', 'Fireteam', 'Trench Companion', 'Fear', 'Shield', 'Charge', 'Armour', 'Down', 'Fire', 'Block', 'Cover'}


class Run:
    def __init__(self, a, names):
        self.a, self.names = a, names
        self.catalog = {}          # key -> template, new ones from this run
        self.byTemplate = {}       # (template) -> key
        self.skipped = []
        self.warn = []
        self.en = load_json(CAT + '/en.json')

    def key_for(self, template, line):
        if template in self.byTemplate:
            return self.byTemplate[template]
        # an identical English text already in the catalog is reused
        for k, v in self.en.items():
            if v == template and k.startswith(self.a.prefix + '.'):
                self.byTemplate[template] = k
                return k
        words = re.findall(r'[a-z]+', re.sub(r'\{[^}]*\}', ' ', template).lower())
        slug = '_'.join(words[:5]) or 'text'
        key = f'{self.a.prefix}.{slug}'
        n = 2
        while key in self.catalog or key in self.en:
            key = f'{self.a.prefix}.{slug}_{n}'
            n += 1
        self.catalog[key] = template
        self.byTemplate[template] = key
        return key

    # placeholder name from an expression
    def ph_name(self, expr, used):
        e = expr.strip()
        m = re.fullmatch(r'name\((\w+)\)', e)
        if m:
            base = m.group(1)
        elif re.fullmatch(r'[A-Za-z_]\w*', e):
            base = e
        elif re.fullmatch(r'(\w+)\.name', e):
            base = 'weapon' if m is None and e.split('.')[0] in ('w', 'weapon') else e.split('.')[0] + 'Name'
        elif re.fullmatch(r'(\w+)\.(\w+)', e):
            a, b = e.split('.')
            base = b if len(b) > 2 else a + b.capitalize()
        else:
            base = 'v'
        base = re.sub(r'[^A-Za-z0-9]', '', base) or 'v'
        if not base[0].isalpha():
            base = 'v' + base
        name, n = base, 2
        while name in used and used[name] != expr:
            name = f'{base}{n}'
            n += 1
        used[name] = expr
        return name

    def qualifies(self, parts):
        text = ''.join(t for k, t in parts if k == 't')
        if not re.search(r'[A-Za-z]{2}', text):
            return False
        if re.fullmatch(r'[a-z0-9_.:/-]+', text) and len(parts) == 1:
            return False                      # an id
        if re.fullmatch(r'[+-][a-z0-9-]+', text):
            return False                      # a tag
        if not self.a.caps and re.fullmatch(r"[A-Z0-9 ()'/+-]+", text) and not any(k == 'e' for k, _ in parts):
            return False                      # a CAPS keyword
        if self.a.skip_pat and re.search(self.a.skip_pat, text):
            return False
        return True

    def convert_code(self, code, base_line, in_call):
        """Walks Kotlin code; converts the qualifying literals. in_call: the code is already inside a converted region."""
        out, i = [], 0
        while i < len(code):
            c = code[i]
            if c == '"' and not code.startswith('"""', i):
                parts, end = parse_string(code, i)
                line = base_line + code.count('\n', 0, i)
                before = code[:i].rstrip()
                after = code[end:].lstrip()
                compared = (before.endswith(('==', '!=')) or re.search(r'(?<![\w])(in|!in)$', before) is not None
                            or re.search(r'\.(startsWith|endsWith|contains|removePrefix|removeSuffix|substringAfter|substringBefore|equals|indexOf|split|replace|trim|trimStart|trimEnd)\($', before) is not None
                            or after.startswith('->') or (after.startswith(',') and re.match(r',\s*"[^"]*"\s*(,\s*"[^"]*"\s*)*->', after) is not None))
                compared = compared or after.startswith('to ') or re.search(r'(Tr\.t|Tr\.n|Names\.\w+)\($', before) is not None
                if self.qualifies(parts) and line not in self.a.skip_lines and (not self.a.only_lines or line in self.a.only_lines) and not compared:
                    out.append(self.build(parts, line))
                else:
                    out.append(code[i:end])
                i = end
            elif c == "'" and i + 2 < len(code) and (code[i + 2] == "'" or code[i + 1] == '\\'):
                j = code.index("'", i + 2 if code[i + 1] != '\\' else i + 3)
                out.append(code[i:j + 1])
                i = j + 1
            elif c == '/' and code.startswith('/*', i):
                j = code.find('*/', i + 2)
                j = len(code) if j < 0 else j + 2
                out.append(code[i:j])
                i = j
            elif c == '/' and code.startswith('//', i):
                j = code.find('\n', i)
                j = len(code) if j < 0 else j
                out.append(code[i:j])
                i = j
            else:
                out.append(c)
                i += 1
        return ''.join(out)

    def build(self, parts, line):
        used, tpl, args = {}, [], []
        for kind, v in parts:
            if kind == 't':
                tpl.append(v)
            else:
                nm = self.ph_name(v, used)
                tpl.append('{' + nm + '}')
                inner = self.convert_code(v, line, True)
                if re.fullmatch(r'(w|weapon)\.name', v.strip()):
                    inner = f'Names.show(NameKind.WEAPON, {v.strip().split(".")[0]}.id, {v.strip()})'
                args.append((nm, inner))
        template = ''.join(tpl)
        lead = len(template) - len(template.lstrip(' '))
        trail = len(template) - len(template.rstrip(' '))
        template = template.strip(' ')
        # known data names in the plain text become placeholders
        idx = 0
        for nm in sorted(self.names, key=len, reverse=True):
            if nm in STOP or nm not in template:
                continue
            pat = re.compile(r'(?<![\w\'])' + re.escape(nm) + r'(?![\w])')
            segs = re.split(r'(\{[^}]*\})', template)
            hit = False
            for si in range(0, len(segs), 2):
                if pat.search(segs[si]):
                    kind, _id = self.names[nm]
                    idx += 1
                    ph = {'rule': 'rule', 'weapon': 'weapon', 'model': 'model'}[kind] + ('' if idx == 1 else str(idx))
                    segs[si] = pat.sub('{' + ph + '}', segs[si])
                    expr = {'rule': f'Names.rule("{nm}")', 'weapon': f'Names.weaponNamed("{nm}")', 'model': f'Names.modelNamed("{nm}")'}[kind]
                    args.append((ph, expr))
                    hit = True
            if hit:
                template = ''.join(segs)
        if self.a.verbose and re.search(r'\{\w+\}', template) is None and False:
            pass
        if re.fullmatch(r'\{(rule|model|weapon)\d*\}', template) and len(args) == 1 and not pre_needed(lead, trail):
            self.report(line, '(name)', template, args)
            return args[0][1]
        key = self.key_for(template, line)
        pre = ('tc.engine.play.LogText.DETAIL + ' if lead >= 2 else '" " + ' if lead == 1 else '')
        post = (' + " "' if trail else '')
        if len(args) == 0:
            self.report(line, key, template, args)
            return f'{pre}Tr.t("{key}"){post}'
        argtxt = ', '.join(f'"{n}" to {e}' if not re.search(r'[\s?:]|->', e) or whole_paren(e) or e.startswith('Tr.') or e.startswith('Names.') else f'"{n}" to ({e})' for n, e in args)
        self.report(line, key, template, args)
        return f'{pre}Tr.t("{key}", {argtxt}){post}'

    def report(self, line, key, template, args):
        self.skipped.append((line, key, template, [n for n, _ in args]))


def whole_paren(e):
    if not e.startswith('('):
        return False
    depth = 0
    for i, c in enumerate(e):
        depth += c == '('
        depth -= c == ')'
        if depth == 0:
            return i == len(e) - 1
    return False


def pre_needed(lead, trail):
    return lead > 0 or trail > 0


def find_calls(src, names):
    """Yields (start, end) of the argument list of each call `name(` in src (balanced)."""
    pat = re.compile(r'(?<![\w.])(' + '|'.join(re.escape(n) for n in names) + r')\(')
    for m in pat.finditer(src):
        i = m.end()
        depth = 1
        j = i
        while j < len(src) and depth:
            c = src[j]
            if c == '"':
                _, j = parse_string(src, j)
                continue
            if c == "'" and j + 2 < len(src) and (src[j + 2] == "'" or src[j + 1] == '\\'):
                j = src.index("'", j + 2 if src[j + 1] != '\\' else j + 3) + 1
                continue
            if c == '(':
                depth += 1
            elif c == ')':
                depth -= 1
            j += 1
        yield i, j - 1


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    ap = argparse.ArgumentParser()
    ap.add_argument('file', nargs='?')
    ap.add_argument('--prefix')
    ap.add_argument('--calls', default='')
    ap.add_argument('--all', action='store_true')
    ap.add_argument('--dry', action='store_true')
    ap.add_argument('--skip-line', default='')
    ap.add_argument('--skip-pat')
    ap.add_argument('--only-line', default='')
    ap.add_argument('--caps', action='store_true')
    ap.add_argument('--merge')
    ap.add_argument('--verbose', action='store_true')
    a = ap.parse_args()
    if a.merge:
        batch = load_json(a.merge)
        en, es = load_json(CAT + '/en.json'), load_json(CAT + '/es.json')
        ph = re.compile(r'\{([A-Za-z][A-Za-z0-9]*)\}')
        bad = 0
        for k, v in batch.items():
            if k not in en:
                print('NOT IN EN:', k); bad += 1; continue
            if set(ph.findall(en[k])) != set(ph.findall(v)):
                print('PLACEHOLDERS:', k, ph.findall(en[k]), ph.findall(v)); bad += 1; continue
            es[k] = v
        missing = [k for k in en if k not in es]
        if bad:
            print(f'{bad} problems, nothing written'); sys.exit(1)
        save_catalog(CAT + '/es.json', es)
        print(f'merged {len(batch)}; English keys still without Spanish: {len(missing)}')
        return
    a.skip_lines = {int(x) for x in a.skip_line.split(',') if x}
    a.only_lines = {int(x) for x in a.only_line.split(',') if x}
    path = os.path.join(ROOT, a.file)
    with open(path, encoding='utf-8', newline='') as f:
        src = f.read()
    crlf = '\r\n' in src
    src = src.replace('\r\n', '\n')
    r = Run(a, data_names())
    if a.all:
        new = r.convert_code(src, 1, False)
    else:
        calls = [c for c in a.calls.split(',') if c]
        out, last = [], 0
        for s, e in find_calls(src, calls):
            if s < last:
                continue
            out.append(src[last:s])
            out.append(r.convert_code(src[s:e], 1 + src.count('\n', 0, s), True))
            last = e
        out.append(src[last:])
        new = ''.join(out)
    for line, key, tpl, ph in r.skipped:
        print(f'{line}\t{key}\t{tpl!r}')
    print(f'-- {len(r.catalog)} new keys, {len(r.skipped)} literals converted', file=sys.stderr)
    if a.dry:
        return
    if r.catalog:
        en = load_json(CAT + '/en.json')
        en.update(r.catalog)
        save_catalog(CAT + '/en.json', en)
    if '\nimport tc.engine.i18n.Tr' not in new:
        # one import block for the helpers
        imp = '\nimport tc.engine.i18n.Tr\nimport tc.engine.i18n.Names\nimport tc.engine.i18n.NameKind'
        if re.search(r'\nimport [^\n]+', new):
            new = re.sub(r'(\nimport [^\n]+)', imp + r'\1', new, count=1)
        else:
            new = re.sub(r'(\npackage [^\n]+\n)', r'\1' + imp + '\n', new, count=1)
    with open(path, 'w', encoding='utf-8', newline='') as f:
        f.write(new.replace('\n', '\r\n') if crlf else new)


if __name__ == '__main__':
    main()
