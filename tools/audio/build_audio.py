#!/usr/bin/env python3
"""Builds the Sticky Cards voice packs (published on the `audio` branch by .github/workflows/audio.yml).

For every word in the JLPT vocabulary decks it picks real recordings first:
  s  standard-accent recording   (Kanji alive, CC BY 4.0; WaniKani/Tofugu male Tokyo voice, CC BY-SA 4.0)
  k  Kansai-accent recording     (WaniKani/Tofugu female voice, CC BY-SA 4.0)
and, where no standard recording exists, a VOICEVOX clip:
  v  VOICEVOX synthesis (credit: VOICEVOX:<voice>)
Every kanji in the kanji decks gets a clip of its readings (K), read from kana.

A recording is only used when its own word/reading label matches the card's reading. A VOICEVOX clip is only
kept when the engine's pronunciation of the word equals the dictionary reading; otherwise the word is
synthesised from its kana reading, so a clip can never have the wrong reading.

usage: build_audio.py --app <repo root> --tofugu <tofugu repo> --pitch <tofugu_pitch.tsv>
                      [--kanjialive <dir of *.opus> --kadata <ka_data.csv>] [--engine http://127.0.0.1:50021]
                      --out <out dir>
"""
import argparse
import csv
import gzip
import hashlib
import json
import os
import re
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import time
import urllib.parse
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor

# ------------------------------------------------------------------------------------------- kana helpers

def hira(s):
    return ''.join(chr(ord(c) - 0x60) if 'ァ' <= c <= 'ヶ' else c for c in s).replace('～', '〜')


def kata(s):
    return ''.join(chr(ord(c) + 0x60) if 'ぁ' <= c <= 'ゖ' else c for c in s)


def norm_word(w):
    return w.replace('～', '〜').strip()


VOWELS = {}
for v, chars in {'ア': 'アカサタナハマヤラワガザダバパァャヮ', 'イ': 'イキシチニヒミリギジヂビピィヰ',
                 'ウ': 'ウクスツヌフムユルグズヅブプゥュヴ', 'エ': 'エケセテネヘメレゲゼデベペェヱ',
                 'オ': 'オコソトノホモヨロヲゴゾドボポォョ'}.items():
    for ch in chars:
        VOWELS[ch] = v


def pron(s):
    """Pronunciation key: equal for spellings that sound the same (とうきょう / トーキョー, こんにちは / コンニチワ)."""
    s = kata(hira(s))
    s = ''.join(ch for ch in s if ('ァ' <= ch <= 'ヶ') or ch == 'ー')
    s = s.replace('ヲ', 'オ').replace('ヂ', 'ジ').replace('ヅ', 'ズ').replace('ハ', 'ワ').replace('ヘ', 'エ')
    out = []
    for ch in s:
        if ch == 'ー':
            prev = next((VOWELS[c] for c in reversed(out) if c in VOWELS), None)
            if prev:
                out.append(prev)
            continue
        out.append(ch)
    res = []
    for ch in out:
        prev = next((VOWELS[c] for c in reversed(res) if c in VOWELS), None) if res else None
        if ch == 'ウ' and prev == 'オ':
            ch = 'オ'
        elif ch == 'イ' and prev == 'エ':
            ch = 'エ'
        res.append(ch)
    return ''.join(res)


# ------------------------------------------------------------------------------------------- audio helpers

FILTER = ('silenceremove=start_periods=1:start_silence=0.08:start_threshold=-50dB,areverse,'
          'silenceremove=start_periods=1:start_silence=0.12:start_threshold=-50dB,areverse,'
          'loudnorm=I=-18:TP=-1.5:LRA=11')


def transcode(src, dst):
    r = subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-y', '-i', src, '-af', FILTER, '-ac', '1', '-ar', '24000',
                        '-c:a', 'libopus', '-b:a', '24k', '-application', 'audio', dst], capture_output=True)
    return r.returncode == 0 and os.path.exists(dst) and os.path.getsize(dst) > 200


def file_id(*parts):
    return hashlib.sha1('\t'.join(parts).encode()).hexdigest()[:14]


# ------------------------------------------------------------------------------------------- VOICEVOX

class Voicevox:
    def __init__(self, url, name='九州そら', style='ノーマル'):
        self.url = url.rstrip('/')
        for _ in range(120):
            try:
                urllib.request.urlopen(self.url + '/version', timeout=5).read()
                break
            except Exception:
                time.sleep(5)
        speakers = json.loads(urllib.request.urlopen(self.url + '/speakers', timeout=30).read())
        self.id = None
        self.name = None
        for want, wstyle in ((name, style), ('四国めたん', 'ノーマル')):
            for sp in speakers:
                if sp['name'] == want:
                    for st in sp['styles']:
                        if st['name'] == wstyle:
                            self.id, self.name = st['id'], sp['name']
                            break
                if self.id is not None:
                    break
            if self.id is not None:
                break
        if self.id is None:
            raise SystemExit('no usable VOICEVOX voice')
        print('VOICEVOX voice:', self.name, self.id, flush=True)

    def _post(self, path, params, body=None):
        q = urllib.parse.urlencode(params)
        req = urllib.request.Request(f'{self.url}{path}?{q}', data=body if body is not None else b'', method='POST',
                                     headers={'Content-Type': 'application/json'})
        return urllib.request.urlopen(req, timeout=120).read()

    def query(self, text):
        q = json.loads(self._post('/audio_query', {'text': text, 'speaker': self.id}))
        q['speedScale'] = 0.92
        q['prePhonemeLength'] = 0.08
        q['postPhonemeLength'] = 0.12
        return q

    def synth(self, q, dst_wav):
        wav = self._post('/synthesis', {'speaker': self.id}, json.dumps(q).encode())
        with open(dst_wav, 'wb') as f:
            f.write(wav)

    def word(self, word, reading, dst_wav):
        """Synthesise a word; returns how ('text' or 'kana') or None if the reading couldn't be guaranteed."""
        want = pron(reading)
        if not want:
            return None
        text = word.lstrip('〜').strip()
        try:
            q = self.query(text)
            if pron(q.get('kana', '')) == want:
                self.synth(q, dst_wav)
                return 'text'
            q = self.query(kata(hira(reading)).lstrip('〜'))
            if pron(q.get('kana', '')) == want:
                self.synth(q, dst_wav)
                return 'kana'
        except Exception as e:
            print('  voicevox error', word, e, flush=True)
        return None

    def readings(self, text, dst_wav):
        try:
            self.synth(self.query(text), dst_wav)
            return True
        except Exception as e:
            print('  voicevox error', text, e, flush=True)
            return False


# ------------------------------------------------------------------------------------------- main

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--app', required=True)
    ap.add_argument('--tofugu', required=True)
    ap.add_argument('--pitch', required=True)
    ap.add_argument('--kanjialive')
    ap.add_argument('--kadata')
    ap.add_argument('--engine')
    ap.add_argument('--out', help='build the packs here')
    ap.add_argument('--render', help='only render this shard\'s files into this dir (no packs)')
    ap.add_argument('--shard', default='0/1', help='i/N: render the files whose id hashes to i')
    ap.add_argument('--merge', help='dir(s) of rendered files (comma separated): build the packs from them')
    ap.add_argument('--limit', type=int, default=0, help='only N words per deck (testing)')
    ap.add_argument('--jobs', type=int, default=os.cpu_count() or 4)
    a = ap.parse_args()

    if a.out:
        os.makedirs(a.out, exist_ok=True)
    work = tempfile.mkdtemp(prefix='scaudio-')
    assets = os.path.join(a.app, 'app/src/main/assets')

    dbpath = os.path.join(work, 'dict.db')
    with gzip.open(os.path.join(assets, 'dict.db.gz')) as src, open(dbpath, 'wb') as dst:
        shutil.copyfileobj(src, dst)
    db = sqlite3.connect(dbpath)

    # ---- recordings: (word, hira reading) -> [(kind, source path)]
    recs = {}

    def add_rec(word, reading, kind, path):
        recs.setdefault((norm_word(word), hira(reading)), []).append((kind, path))

    pitch = {}
    for line in open(a.pitch, encoding='utf-8'):
        p = line.rstrip('\n').split('\t')
        if len(p) >= 2:
            pitch[p[0]] = float(p[1])
    mp3dir = os.path.join(a.tofugu, 'lib/mp3')
    n_tm = n_tf = 0
    for fn in os.listdir(mp3dir):
        m = re.match(r'(.*)【(.*)】\.mp3$', fn)
        if not m:
            continue
        hz = pitch.get(fn, -1)
        if hz <= 0:
            continue
        kind = 's' if hz < 170 else 'k'
        n_tm += kind == 's'
        n_tf += kind == 'k'
        add_rec(m.group(1), m.group(2), kind, os.path.join(mp3dir, fn))
    print(f'tofugu: {n_tm} Tokyo, {n_tf} Kansai', flush=True)

    n_ka = 0
    if a.kanjialive and a.kadata:
        files = {os.path.splitext(f)[0]: os.path.join(a.kanjialive, f) for f in os.listdir(a.kanjialive)}
        for row in csv.DictReader(open(a.kadata, encoding='utf-8')):
            for i, (jp, _) in enumerate(json.loads(row['examples'])):
                m = re.match(r'(.*)（(.*)）$', jp.strip())
                path = files.get(f"{row['kname']}_06_{'abcdefghijkl'[i]}")
                if m and path:
                    add_rec(m.group(1).strip(), m.group(2).strip(), 's', path)
                    n_ka += 1
    print(f'kanji alive: {n_ka}', flush=True)

    def variants(q, r):
        rh = hira(r)
        forms = {norm_word(q), norm_word(q).lstrip('〜')}
        for kj, kn in db.execute('select e.kanji, e.kana from form f join entry e on e.id = f.id where f.text = ?', (q.lstrip('〜'),)):
            if rh.lstrip('〜') in [hira(x) for x in kn.split('|')]:
                forms |= {x for x in kj.split('|') if x} | set(kn.split('|'))
        keys = []
        for f in forms:
            f = norm_word(f)
            for ff in (f, '〜' + f.lstrip('〜'), f.lstrip('〜')):
                for rr in (rh, '〜' + rh.lstrip('〜'), rh.lstrip('〜')):
                    keys.append((ff, rr))
        return keys

    def best(q, r, kind):
        for key in variants(q, r):
            for k, path in recs.get(key, []):
                if k == kind:
                    return path
        return None

    vv = Voicevox(a.engine) if (a.engine and not a.merge) else None

    # ---- plan the packs
    index = []          # word, reading, kind, pack, file
    jobs = []           # (kind, pack, file id, source path or synth spec)
    used_recs = set()
    packs = [('n5', 'JLPT Vocab N5'), ('n4', 'JLPT Vocab N4'), ('n3', 'JLPT Vocab N3'), ('n2', 'JLPT Vocab N2'), ('n1', 'JLPT Vocab N1')]
    seen_words = set()
    for pid, _ in packs:
        lines = open(os.path.join(assets, f'decks/jlpt_vocab_{pid}.txt'), encoding='utf-8').read().splitlines()
        if a.limit:
            lines = lines[:a.limit]
        for line in lines:
            p = line.split('\t')
            if len(p) < 2 or (p[0], p[1]) in seen_words:
                continue
            seen_words.add((p[0], p[1]))
            q, r = p[0], p[1]
            std = best(q, r, 's')
            kan = best(q, r, 'k')
            for kind, path in (('s', std), ('k', kan)):
                if path:
                    fid = file_id(kind, path)
                    index.append((q, hira(r), kind, pid, fid))
                    if path not in used_recs:
                        jobs.append(('rec', pid, fid, path))
                        used_recs.add(path)
            if not std:
                fid = file_id('v', q, r)
                index.append((q, hira(r), 'v', pid, fid))
                jobs.append(('word', pid, fid, (q, r)))

    # kanji readings
    kanji = []
    for name in ('jlpt_kanji_n5', 'jlpt_kanji_n4', 'jlpt_kanji_n3', 'jlpt_kanji_n2', 'jlpt_kanji_n1', 'joyo'):
        for line in open(os.path.join(assets, f'decks/{name}.txt'), encoding='utf-8'):
            c = line.strip()
            if c and c not in kanji:
                kanji.append(c)
    if a.limit:
        kanji = kanji[:a.limit]
    for c in kanji:
        row = db.execute('select onyomi, kunyomi from kanji where literal = ?', (c,)).fetchone()
        if not row:
            continue
        on = [x for x in (row[0] or '').split('、') if x]
        kun = []
        for x in (row[1] or '').split('、'):
            x = x.replace('.', '').replace('-', '').strip()
            if x and x not in kun:
                kun.append(x)
        parts = (on + kun)[:5]
        if not parts:
            continue
        text = '、'.join(parts)
        fid = file_id('K', c, text)
        index.append((c, '', 'K', 'kanji', fid))
        jobs.append(('kanji', 'kanji', fid, text))

    # every other recording, for the dictionary
    for (w, r), lst in recs.items():
        for kind, path in lst:
            if path in used_recs:
                continue
            fid = file_id(kind, path)
            index.append((w, r, kind, 'extra', fid))
            jobs.append(('rec', 'extra', fid, path))
            used_recs.add(path)

    print(f'jobs: {len(jobs)} ({sum(j[0] == "rec" for j in jobs)} recordings, {sum(j[0] == "word" for j in jobs)} words '
          f'and {sum(j[0] == "kanji" for j in jobs)} kanji to synthesise)', flush=True)

    # ---- render
    si, sn = (int(x) for x in a.shard.split('/'))
    if a.render:
        outdir = a.render
        jobs = [j for j in jobs if int(j[2], 16) % sn == si]
        print(f'shard {si}/{sn}: {len(jobs)} jobs', flush=True)
    else:
        outdir = os.path.join(work, 'files')
    os.makedirs(outdir, exist_ok=True)
    failed = set()
    how = {'text': 0, 'kana': 0}
    voice_name = vv.name if vv else None

    def run(job):
        kind, pack, fid, spec = job
        dst = os.path.join(outdir, fid + '.ogg')
        if os.path.exists(dst):
            return fid, True
        if kind == 'rec':
            ok = transcode(spec, dst)
        else:
            if vv is None:
                return fid, False
            wav = os.path.join(work, fid + '.wav')
            if kind == 'word':
                r = vv.word(spec[0], spec[1], wav)
                if r:
                    how[r] += 1
                ok = bool(r) and transcode(wav, dst)
            else:
                ok = vv.readings(spec, wav) and transcode(wav, dst)
            if os.path.exists(wav):
                os.remove(wav)
        return fid, ok

    if a.merge:
        dirs = [d for d in a.merge.split(',') if d]
        outdir = dirs[0]
        for d in dirs[1:]:
            for fn in os.listdir(d):
                if not os.path.exists(os.path.join(outdir, fn)):
                    shutil.copy(os.path.join(d, fn), os.path.join(outdir, fn))
        vf = os.path.join(outdir, 'voice.txt')
        voice_name = open(vf, encoding='utf-8').read().strip() if os.path.exists(vf) else None
        failed = {j[2] for j in jobs if not os.path.exists(os.path.join(outdir, j[2] + '.ogg'))}
    else:
        done = 0
        t0 = time.time()
        rec_jobs = [j for j in jobs if j[0] == 'rec']
        syn_jobs = [j for j in jobs if j[0] != 'rec']
        with ThreadPoolExecutor(a.jobs) as ex:
            for fid, ok in ex.map(run, rec_jobs):
                done += 1
                if not ok:
                    failed.add(fid)
        print(f'recordings done ({time.time() - t0:.0f}s)', flush=True)
        with ThreadPoolExecutor(2) as ex:
            for fid, ok in ex.map(run, syn_jobs):
                done += 1
                if not ok:
                    failed.add(fid)
                if done % 100 == 0:
                    print(f'  {done}/{len(jobs)} ({time.time() - t0:.0f}s)', flush=True)
        if voice_name:
            with open(os.path.join(outdir, 'voice.txt'), 'w', encoding='utf-8') as f:
                f.write(voice_name)
    print(f'rendered {len(jobs) - len(failed)}/{len(jobs)}, missing {len(failed)}; voicevox from text {how["text"]}, from kana {how["kana"]}', flush=True)
    if a.render:
        shutil.rmtree(work, ignore_errors=True)
        return

    # ---- packs
    index = [row for row in index if row[4] not in failed and os.path.exists(os.path.join(outdir, row[4] + '.ogg'))]
    names = dict(packs + [('kanji', '漢字の読み'), ('extra', 'その他の言葉（辞書）')])
    manifest = {'version': int(time.time()), 'voice': f'VOICEVOX:{voice_name}' if voice_name else None, 'packs': []}
    for pid in [p for p, _ in packs] + ['kanji', 'extra']:
        fids = sorted({row[4] for row in index if row[3] == pid})
        if not fids:
            continue
        zpath = os.path.join(a.out, f'{pid}.zip')
        with zipfile.ZipFile(zpath, 'w', zipfile.ZIP_STORED) as z:
            for fid in fids:
                z.write(os.path.join(outdir, fid + '.ogg'), fid + '.ogg')
        words = {(r[0], r[1]) for r in index if r[3] == pid}
        manifest['packs'].append({'id': pid, 'name': names[pid], 'file': f'{pid}.zip', 'bytes': os.path.getsize(zpath),
                                  'files': len(fids), 'words': len(words)})
        print(f'pack {pid}: {len(fids)} files, {os.path.getsize(zpath) / 1e6:.1f} MB', flush=True)
    with open(os.path.join(a.out, 'index.tsv'), 'w', encoding='utf-8') as f:
        for row in index:
            f.write('\t'.join(row) + '\n')
    with open(os.path.join(a.out, 'manifest.json'), 'w', encoding='utf-8') as f:
        json.dump(manifest, f, ensure_ascii=False, indent=1)
    with open(os.path.join(a.out, 'README.md'), 'w', encoding='utf-8') as f:
        f.write('# Sticky Cards voice packs\n\nBuilt by `tools/audio/build_audio.py`; downloaded by the app (設定 → 音声パック).\n\n'
                '- Kanji alive example audio: CC BY 4.0, https://kanjialive.com\n'
                '- WaniKani / Tofugu vocabulary pronunciation audio: CC BY-SA 4.0, https://www.wanikani.com https://www.tofugu.com\n'
                f'- Synthesised clips: {manifest["voice"]} (https://voicevox.hiroshiba.jp)\n\n'
                'Recordings were trimmed, loudness-normalised and re-encoded as Opus (changes per CC BY / CC BY-SA).\n')
    shutil.rmtree(work, ignore_errors=True)


if __name__ == '__main__':
    main()
