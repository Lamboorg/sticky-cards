#!/usr/bin/env python3
"""Builds the app's offline data: assets/dict.db (SQLite) and assets/decks/*.txt

Sources (all free licences, credited in the app's About screen and README):
  JMdict + KANJIDIC2 (EDRDG, CC BY-SA 4.0) via the jamdict-data package
  KanjiVG stroke order (Ulrich Apel, CC BY-SA 3.0)
  Tanaka Corpus / Tatoeba example sentences (CC BY 2.0 FR)
  kanji-data (David Gouveia, MIT) for the new JLPT N levels
  open-anki-jlpt-decks (jamsinclair, based on Jonathan Waller's JLPT lists, CC BY) for JLPT vocab

usage: build_data.py <downloads dir> <assets out dir>
"""
import csv, json, os, re, sqlite3, sys, collections
import xml.etree.ElementTree as ET

DL, OUT = sys.argv[1], sys.argv[2]
JAM = os.path.join(DL, 'jam/jamdict_data-1.5/jamdict_data/jamdict.db')
KVG = os.path.join(DL, 'kanjivg/kanji')
TANAKA = os.path.join(DL, 'tanaka/tanaka-0.1.0/examples.utf')
KDATA = os.path.join(DL, 'kanji.json')

os.makedirs(os.path.join(OUT, 'decks'), exist_ok=True)
DB_PATH = os.path.join(OUT, 'dict.db')
if os.path.exists(DB_PATH):
    os.remove(DB_PATH)

RADICALS = ("一丨丶丿乙亅二亠人儿入八冂冖冫几凵刀力勹匕匚匸十卜卩厂厶又口囗土士夂夊夕大女子宀寸小尢尸屮山巛工己巾干幺广廴廾弋弓彐彡彳"
            "心戈戶手支攴文斗斤方无日曰月木欠止歹殳毋比毛氏气水火爪父爻爿片牙牛犬玄玉瓜瓦甘生用田疋疒癶白皮皿目矛矢石示禸禾穴立竹米糸缶网羊羽"
            "老而耒耳聿肉臣自至臼舌舛舟艮色艸虍虫血行衣襾見角言谷豆豕豸貝赤走足身車辛辰辵邑酉釆里金長門阜隶隹雨靑非面革韋韭音頁風飛食首香馬骨"
            "高髟鬥鬯鬲鬼魚鳥鹵鹿麥麻黃黍黑黹黽鼎鼓鼠鼻齊齒龍龜龠")
assert len(RADICALS) == 214, len(RADICALS)

POS = {
    'noun (common) (futsuumeishi)': 'n', 'noun or participle which takes the aux. verb suru': 'vs',
    'expressions (phrases, clauses, etc.)': 'exp', "nouns which may take the genitive case particle 'no'": 'adj-no',
    'adjectival nouns or quasi-adjectives (keiyodoshi)': 'adj-na', 'transitive verb': 'vt', 'Ichidan verb': 'v1',
    'adverb (fukushi)': 'adv', 'intransitive verb': 'vi', "Godan verb with 'ru' ending": 'v5r',
    "Godan verb with 'su' ending": 'v5s', 'adjective (keiyoushi)': 'adj-i', "adverb taking the 'to' particle": 'adv-to',
    "Godan verb with 'ku' ending": 'v5k', "Godan verb with 'u' ending": 'v5u', 'noun or verb acting prenominally': 'adj-f',
    "Godan verb with 'mu' ending": 'v5m', 'noun, used as a suffix': 'n-suf', 'interjection (kandoushi)': 'int',
    'suffix': 'suf', "'taru' adjective": 'adj-t', 'suru verb - special class': 'vs-s', "Godan verb with 'tsu' ending": 'v5t',
    'prefix': 'pref', 'pronoun': 'pn', 'counter': 'ctr', 'suru verb - included': 'vs-i', 'particle': 'prt',
    'conjunction': 'conj', 'noun, used as a prefix': 'n-pref', "Godan verb with 'gu' ending": 'v5g',
    'pre-noun adjectival (rentaishi)': 'adj-pn', 'auxiliary verb': 'aux-v', "Godan verb with 'bu' ending": 'v5b',
    'Ichidan verb - zuru verb (alternative form of -jiru verbs)': 'vz', 'numeric': 'num',
    'adjective (keiyoushi) - yoi/ii class': 'adj-ix', 'auxiliary': 'aux', 'Godan verb - Iku/Yuku special class': 'v5k-s',
    "Godan verb with 'ru' ending (irregular verb)": 'v5r-i', 'su verb - precursor to the modern suru': 'vs-c',
    'Kuru verb - special class': 'vk', "Godan verb with 'nu' ending": 'v5n', 'Godan verb - -aru special class': 'v5aru',
    "Godan verb with 'u' ending (special class)": 'v5u-s', 'auxiliary adjective': 'aux-adj', 'copula': 'cop',
    'Ichidan verb - kureru special class': 'v1-s', 'irregular nu verb': 'vn', 'irregular ru verb, plain form ends with -ri': 'vr',
}
# verb class codes the app's deinflector understands (kept in the db so the translator can check them)
VERB_CODES = {'v1', 'v1-s', 'v5r', 'v5s', 'v5k', 'v5u', 'v5m', 'v5t', 'v5g', 'v5b', 'v5n', 'v5k-s', 'v5r-i', 'v5aru',
              'v5u-s', 'vk', 'vs-i', 'vs-s', 'vz', 'adj-i', 'adj-ix', 'vs'}

src = sqlite3.connect(JAM)
out = sqlite3.connect(DB_PATH)
out.executescript("""
PRAGMA page_size=4096;
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE entry(id INTEGER PRIMARY KEY, kanji TEXT, kana TEXT, pos TEXT, gloss TEXT, rank INTEGER, kanaonly INTEGER);
CREATE TABLE form(text TEXT, id INTEGER, kana INTEGER);
CREATE TABLE kanji(literal TEXT PRIMARY KEY, onyomi TEXT, kunyomi TEXT, nanori TEXT, meaning TEXT, strokes INTEGER,
                   grade INTEGER, freq INTEGER, jlpt INTEGER, radical TEXT, parts TEXT, similar TEXT, related TEXT);
CREATE TABLE stroke(literal TEXT PRIMARY KEY, paths TEXT);
CREATE TABLE example(id INTEGER PRIMARY KEY, ja TEXT, en TEXT);
CREATE TABLE exword(word TEXT, ex INTEGER, good INTEGER);
""")

# ---------------------------------------------------------------- JMdict
print('JMdict...')
prio = collections.defaultdict(lambda: 99)
def prio_score(tags):
    s = 99
    for t in tags:
        if t.startswith('nf'):
            s = min(s, int(t[2:]))
        elif t in ('news1', 'ichi1', 'spec1', 'gai1'):
            s = min(s, 49)
        elif t in ('news2', 'ichi2', 'spec2', 'gai2'):
            s = min(s, 70)
    return s

kanji_forms = collections.defaultdict(list)   # idseq -> [(id, text)]
for kid, idseq, text in src.execute('select ID, idseq, text from Kanji order by ID'):
    kanji_forms[idseq].append((kid, text))
kana_forms = collections.defaultdict(list)
for kid, idseq, text, nok in src.execute('select ID, idseq, text, nokanji from Kana order by ID'):
    kana_forms[idseq].append((kid, text))
kjp = collections.defaultdict(list)
for kid, t in src.execute('select kid, text from KJP'):
    kjp[kid].append(t)
knp = collections.defaultdict(list)
for kid, t in src.execute('select kid, text from KNP'):
    knp[kid].append(t)
kji = collections.defaultdict(list)   # irregular/rare kanji forms (iK, oK, rK, ateji...)
for kid, t in src.execute('select kid, text from KJI'):
    kji[kid].append(t)

senses = collections.defaultdict(list)  # idseq -> [sid]
for sid, idseq in src.execute('select ID, idseq from Sense order by ID'):
    senses[idseq].append(sid)
sense_pos = collections.defaultdict(list)
for sid, t in src.execute('select sid, text from pos'):
    sense_pos[sid].append(POS.get(t, ''))
sense_gloss = collections.defaultdict(list)
for sid, lang, t in src.execute('select sid, lang, text from SenseGloss'):
    if lang in (None, '', 'eng'):
        sense_gloss[sid].append(t)
sense_misc = collections.defaultdict(list)
for sid, t in src.execute('select sid, text from misc'):
    sense_misc[sid].append(t)

rows, forms = [], []
for (idseq,) in src.execute('select idseq from Entry'):
    ks = [(k, t) for k, t in kanji_forms.get(idseq, [])]
    ns = kana_forms.get(idseq, [])
    if not ns:
        continue
    glosses, pos_all, kanaonly = [], [], 0
    last_pos = []
    for sid in senses.get(idseq, []):
        g = sense_gloss.get(sid)
        if not g:
            continue
        p = [x for x in sense_pos.get(sid, []) if x]
        if p:
            last_pos = p
        else:
            p = last_pos
        for x in p:
            if x not in pos_all:
                pos_all.append(x)
        glosses.append('; '.join(g))
        if 'word usually written using kana alone' in sense_misc.get(sid, []) and len(glosses) == 1:
            kanaonly = 1
    if not glosses:
        continue
    score = 99
    for k, t in ks:
        score = min(score, prio_score(kjp.get(k, [])))
    for k, t in ns:
        score = min(score, prio_score(knp.get(k, [])))
    # irregular / rarely used kanji forms go last
    good_k = [t for k, t in ks if not kji.get(k)] + [t for k, t in ks if kji.get(k)]
    if 'vs' in pos_all and 'n' in pos_all:
        pass
    rows.append((idseq, '|'.join(good_k), '|'.join(t for k, t in ns), ','.join(pos_all[:6]),
                 '\n'.join(glosses[:8]), score, kanaonly))
    for t in dict.fromkeys(good_k):
        forms.append((t, idseq, 0))
    for k, t in ns:
        forms.append((t, idseq, 1))
out.executemany('insert into entry values (?,?,?,?,?,?,?)', rows)
out.executemany('insert into form values (?,?,?)', forms)
out.execute('create index form_text on form(text)')
print('  entries', len(rows), 'forms', len(forms))
entry_rank = {r[0]: r[5] for r in rows}
entry_by_form = collections.defaultdict(list)
for t, i, kana in forms:
    entry_by_form[t].append(i)

# ---------------------------------------------------------------- KANJIDIC + kanji-data
print('KANJIDIC...')
kdata = json.load(open(KDATA, encoding='utf-8'))
kanji_rows = {}
for cid, lit, strokes, grade, freq, jlpt in src.execute('select ID, literal, stroke_count, grade, freq, jlpt from character'):
    on, kun, mean = [], [], []
    for rt, v in src.execute('select r.r_type, r.value from reading r join rm_group g on r.gid=g.id where g.cid=?', (cid,)):
        if rt == 'ja_on':
            on.append(v)
        elif rt == 'ja_kun':
            kun.append(v)
    for v, lang in src.execute('select m.value, m.m_lang from meaning m join rm_group g on m.gid=g.id where g.cid=?', (cid,)):
        if lang in (None, '', 'en'):
            mean.append(v)
    nanori = [r[0] for r in src.execute('select value from nanori where cid=?', (cid,))]
    rad = src.execute("select value from radical where cid=? and rad_type='classical'", (cid,)).fetchone()
    radc = RADICALS[int(rad[0]) - 1] if rad else ''
    kd = kdata.get(lit, {})
    kanji_rows[lit] = dict(on=on, kun=kun, nanori=nanori, meaning=mean, strokes=strokes or kd.get('strokes') or 0,
                           grade=int(grade) if grade else (kd.get('grade') or 0), freq=int(freq) if freq else (kd.get('freq') or 0),
                           jlpt=kd.get('jlpt_new') or 0, radical=radc)

# the set of kanji that gets full data (stroke order, similar, related): anything in a built-in deck or reasonably common
common = {k for k, v in kanji_rows.items() if v['jlpt'] or v['grade'] or (v['freq'] and v['freq'] <= 2500)}
print('  kanji', len(kanji_rows), 'common', len(common))

# ---------------------------------------------------------------- KanjiVG
print('KanjiVG...')
NS = '{http://kanjivg.tagaini.net}'
def kvg_parse(path):
    txt = open(path, encoding='utf-8').read()
    txt = re.sub(r'<!DOCTYPE[^\]]*\]>', '', txt, flags=re.S)
    txt = txt.replace('kvg:', 'kvg_')
    root = ET.fromstring(txt)
    paths = []
    def walk(e):
        for ch in e:
            tag = ch.tag.split('}')[-1]
            if tag == 'path':
                d = ch.get('d')
                # round to 1 decimal to keep the db small
                d = re.sub(r'(\d+\.\d)\d+', r'\1', d)
                paths.append(d)
            elif tag == 'g':
                walk(ch)
    groups = [g for g in root.iter() if g.tag.split('}')[-1] == 'g']
    stroke_group = next(g for g in groups if (g.get('id') or '').startswith('kvg:StrokePaths') or (g.get('id') or '').startswith('kvg_StrokePaths'))
    walk(stroke_group)
    top = next((g for g in stroke_group if g.tag.split('}')[-1] == 'g'), None)
    elements, parts, radical = set(), [], ''
    if top is not None:
        for g in top.iter():
            if g.tag.split('}')[-1] == 'g' and g is not top:
                el = g.get('kvg_original') or g.get('kvg_element')
                if el:
                    elements.add(el)
        def comp_of(g):
            res = []
            for ch in g:
                if ch.tag.split('}')[-1] != 'g':
                    continue
                el = ch.get('kvg_element')
                if not el:
                    res += comp_of(ch)
                    continue
                if ch.get('kvg_variant') == 'true':
                    sub = comp_of(ch)
                    res += sub if sub else [ch.get('kvg_original') or el]
                else:
                    res.append(el)
            return res
        for ch in top:
            if ch.tag.split('}')[-1] == 'g' and ch.get('kvg_radical') in ('general', 'tradit', 'nelson') and not radical:
                radical = ch.get('kvg_original') or ch.get('kvg_element') or ''
        parts = [p for p in comp_of(top)]
    return paths, elements, parts, radical

kvg = {}
for fn in os.listdir(KVG):
    if not re.fullmatch(r'[0-9a-f]{5}\.svg', fn):
        continue
    ch = chr(int(fn[:5], 16))
    try:
        kvg[ch] = kvg_parse(os.path.join(KVG, fn))
    except Exception as e:
        print('  skip', fn, e)
print('  parsed', len(kvg))

HIRA = [chr(c) for c in range(0x3041, 0x3097)]
KATA = [chr(c) for c in range(0x30a1, 0x30fb)]
stroke_set = common | {c for c in HIRA + KATA if c in kvg} | {'々', 'ー'}
srows = []
for ch in stroke_set:
    if ch in kvg:
        srows.append((ch, '|'.join(kvg[ch][0])))
out.executemany('insert into stroke values (?,?)', srows)
print('  strokes stored', len(srows), 'bytes', sum(len(p) for _, p in srows))

# similar-looking kanji among the common set: share the distinctive component(s), close stroke count
print('similar kanji...')
comp_index = collections.defaultdict(set)
for ch in common:
    if ch in kvg:
        for el in kvg[ch][1]:
            comp_index[el].add(ch)
similar = {}
for ch in common:
    if ch not in kvg:
        continue
    els = kvg[ch][1]
    if not els:
        continue
    # IDF-weighted Jaccard over the visual components, minus a stroke-count penalty
    import math
    def w(el):
        return math.log(len(common) / max(1, len(comp_index[el])))
    cands = set()
    for el in els:
        if len(comp_index[el]) <= 400:
            cands |= comp_index[el]
    cands.discard(ch)
    best = []
    for o in cands:
        oe = kvg[o][1]
        inter = sum(w(e) for e in els & oe)
        union = sum(w(e) for e in els | oe)
        if union <= 0:
            continue
        ds = abs((kanji_rows.get(o, {}).get('strokes') or 0) - (kanji_rows[ch]['strokes'] or 0))
        best.append((inter / union - 0.02 * ds, o))
    best.sort(reverse=True)
    similar[ch] = ''.join(o for sc, o in best[:4] if sc > 0.3)

# related words per kanji (common ones first, short first)
print('related words...')
by_char = collections.defaultdict(list)
for idseq, kj, kn, pos, gl, rank, ko in rows:
    if not kj or rank >= 99:
        continue
    first = kj.split('|')[0]
    for ch in set(first):
        if ch in common:
            by_char[ch].append((rank, len(first), idseq))
related = {}
for ch, lst in by_char.items():
    lst.sort()
    related[ch] = ','.join(str(i) for _, _, i in lst[:12])

krows = []
for lit, v in kanji_rows.items():
    kv = kvg.get(lit)
    parts = ''.join(p for p in (kv[2] if kv else []) if p != (kv[3] if kv else ''))
    krows.append((lit, '、'.join(v['on']), '、'.join(v['kun']), '、'.join(v['nanori']), ', '.join(v['meaning']),
                  v['strokes'], v['grade'], v['freq'], v['jlpt'], v['radical'] or (kv[3] if kv else ''), parts,
                  similar.get(lit, ''), related.get(lit, '')))
out.executemany('insert into kanji values (?,?,?,?,?,?,?,?,?,?,?,?,?)', krows)

# ---------------------------------------------------------------- Tanaka corpus
print('examples...')
ex_rows, exw = [], []
lines = open(TANAKA, encoding='utf-8').read().split('\n')
eid = 0
seen = set()
for i in range(0, len(lines) - 1):
    a = lines[i]
    if not a.startswith('A: '):
        continue
    b = lines[i + 1] if lines[i + 1].startswith('B: ') else ''
    m = re.match(r'A: (.*?)\t(.*?)#ID=', a)
    if not m:
        continue
    ja, en = m.group(1).strip(), m.group(2).strip()
    toks = b[3:].split(' ') if b else []
    words = []
    good_any = False
    for t in toks:
        good = t.endswith('~')
        w = re.split(r'[\(\[\{~]', t)[0]
        if not w:
            continue
        words.append((w, 1 if good else 0))
        good_any = good_any or good
    if not good_any or ja in seen:   # keep the checked, "good example" sentences only
        continue
    seen.add(ja)
    eid += 1
    ex_rows.append((eid, ja, en))
    for w, g in dict.fromkeys(words):
        exw.append((w, eid, g))
out.executemany('insert into example values (?,?,?)', ex_rows)
out.executemany('insert into exword values (?,?,?)', exw)
out.execute('create index exword_word on exword(word)')
print('  examples', len(ex_rows), 'links', len(exw))

out.executemany('insert into meta values (?,?)', [
    ('version', '1'), ('jmdict', 'JMdict (EDRDG, CC BY-SA 4.0)'), ('kanjidic', 'KANJIDIC2 (EDRDG, CC BY-SA 4.0)'),
    ('kanjivg', 'KanjiVG (Ulrich Apel, CC BY-SA 3.0)'), ('examples', 'Tanaka Corpus / Tatoeba (CC BY 2.0 FR)')])
out.commit()
out.execute('VACUUM')
out.close()
print('dict.db', os.path.getsize(DB_PATH) // 1024, 'KB')

# ---------------------------------------------------------------- built-in decks
print('decks...')
def write_deck(name, lines_):
    with open(os.path.join(OUT, 'decks', name + '.txt'), 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines_) + '\n')
    print('  ', name, len(lines_))

def by_freq(chars):
    return sorted(chars, key=lambda c: (kanji_rows[c]['freq'] or 9999, kanji_rows[c]['strokes'] or 99, c))

for n in (5, 4, 3, 2, 1):
    write_deck(f'jlpt_kanji_n{n}', by_freq([c for c, v in kanji_rows.items() if v['jlpt'] == n]))
for g in range(1, 7):
    write_deck(f'grade_{g}', by_freq([c for c, v in kanji_rows.items() if v['grade'] == g]))
write_deck('grade_secondary', by_freq([c for c, v in kanji_rows.items() if v['grade'] == 8]))
write_deck('joyo', by_freq([c for c, v in kanji_rows.items() if 1 <= v['grade'] <= 8]))
write_deck('top500', by_freq([c for c, v in kanji_rows.items() if v['freq'] and v['freq'] <= 500]))

ROMA = {}
base = ('a i u e o ka ki ku ke ko sa shi su se so ta chi tsu te to na ni nu ne no ha hi fu he ho ma mi mu me mo '
        'ya yu yo ra ri ru re ro wa wo n ga gi gu ge go za ji zu ze zo da ji zu de do ba bi bu be bo pa pi pu pe po').split()
hira = 'あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをんがぎぐげござじずぜぞだぢづでどばびぶべぼぱぴぷぺぽ'
kata = 'アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲンガギグゲゴザジズゼゾダヂヅデドバビブベボパピプペポ'
assert len(base) == len(hira) == len(kata)
write_deck('hiragana', [f'{h}\t{r}\t{r}' for h, r in zip(hira, base)])
write_deck('katakana', [f'{k}\t{r}\t{r}' for k, r in zip(kata, base)])

for n in (5, 4, 3, 2, 1):
    out_lines = []
    seen_v = set()
    with open(os.path.join(DL, f'n{n}.csv'), encoding='utf-8') as f:
        for r in csv.DictReader(f):
            e, rd, m = r['expression'].strip(), r['reading'].strip(), r['meaning'].strip()
            e = e.split(';')[0].split('、')[0].strip()
            rd = rd.split(';')[0].split('、')[0].strip()
            if not e or (e, rd) in seen_v:
                continue
            seen_v.add((e, rd))
            m = m.replace('\t', ' ').replace('\n', ' ')
            out_lines.append(f'{e}\t{rd}\t{m}')
    write_deck(f'jlpt_vocab_n{n}', out_lines)
print('done')
