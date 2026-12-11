import argparse
import bz2, collections, hashlib, json, pathlib, re, unicodedata

parser = argparse.ArgumentParser(description='Build offline German phrase statistics from a Tatoeba detailed sentence export.')
parser.add_argument('source', type=pathlib.Path)
parser.add_argument('--holdout', type=pathlib.Path)
args = parser.parse_args()
repo = pathlib.Path(__file__).resolve().parent.parent
asset = repo / 'keyboard/app/src/main/assets/sparky/nlp/de.context.json'
old = json.loads(asset.read_text(encoding='utf-8'))
source = args.source
words = re.compile(r"[^\W\d_]+(?:['’][^\W\d_]+)*", re.UNICODE)
def norm(s): return unicodedata.normalize('NFC', s).lower().replace('ß', 'ss').replace('’', "'")
bi, tri, forms = collections.defaultdict(collections.Counter), collections.defaultdict(collections.Counter), collections.defaultdict(collections.Counter)
pair_upper = collections.Counter()
owners, seen, evaluation = set(), set(), []
count = 0
with bz2.open(source, 'rt', encoding='utf-8') as stream:
    for line in stream:
        row = line.rstrip('\n').split('\t')
        if len(row) < 4 or row[1] != 'deu': continue
        sid, text, owner = int(row[0]), row[2], row[3]
        if owner and owner != '\\N': owners.add(owner)
        if text in seen: continue
        seen.add(text)
        tokens = [(m.group(), m.start(), m.end()) for m in words.finditer(text)]
        if not 3 <= len(tokens) <= 35 or any(len(t[0]) > 28 for t in tokens): continue
        # Reserve complete sentences for evaluation, never use them in the new model.
        held = sid % 10 == 0
        if not held: count += 1
        for i in range(1, len(tokens)):
            previous, start, end = tokens[i-1]
            word, next_start, _ = tokens[i]
            if text[end:next_start].strip(): continue
            a, b = norm(previous), norm(word)
            if held:
                if i >= 2 and not text[tokens[i-2][2]:start].strip() and len(evaluation) < 10000:
                    evaluation.append([sid, tokens[i-2][0]+' '+previous+' ', word])
                continue
            bi[a][b] += 1
            if word[0].isupper(): pair_upper[(a,b)] += 1
            forms[b][word] += 1
            if i >= 2 and not text[tokens[i-2][2]:start].strip():
                tri[norm(tokens[i-2][0])+' '+a][b] += 1
def compact(counts, minimum, limit):
    def display(k,w):
        spelling = forms[w].most_common(1)[0][0]
        previous = k.split(' ')[-1]
        if spelling.isupper(): return spelling
        return (spelling[0].upper() if pair_upper[(previous,w)]*2 > bi[previous][w] else spelling[0].lower())+spelling[1:]
    return {k: [[display(k,w),n] for w,n in sorted(v.items(), key=lambda e:(-e[1],e[0]))[:limit] if n >= minimum]
            for k,v in sorted(counts.items()) if max(v.values()) >= minimum}
spellings = {key: counts.most_common(1)[0][0] for key, counts in forms.items() if sum(counts.values()) >= 5}
old.update(format='sparky.context.2', bigrams=compact(bi,3,16), trigrams=compact(tri,3,12), case=spellings,
           sentences=count, contributors=sorted(owners), source_sha256=hashlib.sha256(source.read_bytes()).hexdigest(),
           changes='Deduplicated German sentence statistics. Whole sentences with ID divisible by 10 held out. No cross-punctuation pairs. Minimum count 3, at most 16 bigram and 12 trigram followers. Canonical forms from noninitial words. No sentence text packaged.')
asset.write_text(json.dumps(old,ensure_ascii=False,separators=(',',':'))+'\n',encoding='utf-8')
if args.holdout:
    args.holdout.write_text(json.dumps(evaluation,ensure_ascii=False),encoding='utf-8')
print(json.dumps({'trainingSentences':count,'bigrams':len(old['bigrams']),'trigrams':len(old['trigrams']),'heldOutPredictions':len(evaluation),'bytes':asset.stat().st_size}))
