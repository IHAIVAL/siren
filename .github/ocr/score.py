# How well each reader read the known lines: score.py <truth.json> <out.tsv>…
# letters: 1 - edits / letters of the line (spaces left out) against the nearest line read; whole: lines read without a mistake.
import sys, json, collections
truth = json.load(open(sys.argv[1], encoding='utf-8'))
def flat(s): return ''.join(s.split()).lower()
def lev(a, b):
    d = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        p, d[0] = d[0], i
        for j, y in enumerate(b, 1): p, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, p + (x != y))
    return d[-1]
def korean(s):
    h = sum('가' <= c <= '힣' for c in s); o = sum('ぁ' <= c <= 'ヿ' or '一' <= c <= '鿿' for c in s)
    return h >= 2 and h >= o
acc = collections.defaultdict(list); by = collections.defaultdict(list); made = collections.Counter(); ms = collections.defaultdict(list); bad = collections.defaultdict(list)
for path in sys.argv[2:]:
    for row in open(path, encoding='utf-8'):
        key, lang, times, t, text = row.rstrip('\n').split('\t'); who = f'{lang} x{times}'; ms[who].append(int(t))
        lines = [x for x in text.split(' | ') if x.strip()]
        if not truth[key]: made[who] += sum(korean(x) for x in lines); continue
        for l, want in truth[key]:
            w = flat(want); best = max(lines, key=lambda x: 1 - lev(flat(x), w) / len(w), default='')
            a = max(0., 1 - lev(flat(best), w) / len(w)); acc[who, l].append(a); by[who, l, '_'.join(key.split('_')[:2])].append(a)
            if a < 1 and len(bad[who, l]) < 400: bad[who, l].append((key, want, best))
print('reader        line  lines  letters  whole   found(>=60%)')
for (who, l), a in sorted(acc.items()): print(f'{who:12}  {l}    {len(a):4}   {sum(a) / len(a):6.1%}  {sum(x == 1 for x in a) / len(a):6.1%}  {sum(x >= .6 for x in a) / len(a):6.1%}')
print('\nKorean lines read on the 36 frames with nothing written:', {w: made[w] for w in ms})
print('milliseconds a frame:', {w: round(sum(v) / len(v)) for w, v in ms.items()})
print('\nby look (letters):')
for (who, l, st), a in sorted(by.items()): print(f'{who:12} {l} {st:16} {sum(a) / len(a):6.1%}')
print('\nsome mistakes:')
for (who, l), b in sorted(bad.items()):
    for key, want, best in b[::max(1, len(b) // 6)][:6]: print(f'{who} {l} {key}: {want} -> {best}')
