"""Offline catalog maintenance only: Python + duckdb, no Java runtime dependency.
Usage: python tools/import_real_catalog.py part1.parquet part2.parquet part3.parquet
Keeps every existing record/ID, adds explicit locally curated category tags, then
selects up to 1,000 complete source records. Never merges source uploads as reposts.
"""
import ast, collections, json, math, pathlib, re, sys
import duckdb

ROOT = pathlib.Path(__file__).resolve().parents[1]
CATALOG = ROOT / 'catalogs/real-videos.json'
FOOD = 'Food & Cooking'
DESSERT = FOOD + ' / Desserts & Baking'
MEALS = FOOD + ' / Meals & Snacks'

def tags(title):
    t = title.lower()
    found = []
    def has(pattern): return re.search(r'\b(' + pattern + r')\b', t) is not None
    dessert = has(r'cake\w*|cookie\w*|biscuit\w*|bread|baking|bake|dessert\w*|pastry|pastries|brownie\w*|muffin\w*|chocolate|pancake\w*|donut\w*|doughnut\w*|sourdough|croissant\w*')
    meals = has(r'recipe\w*|cook\w*|chicken|rice|pasta|soup|salad|potato\w*|omelette|lentil\w*|noodle\w*|pizza|sandwich\w*|dumpling\w*|breakfast|dinner|lunch|curry|snack\w*|zucchini|cabbage|broccoli|meal\w*|lasagna')
    if dessert or meals:
        found += [FOOD, DESSERT if dessert else MEALS]
    rules = {
        'Travel & Places': r'travel\w*|tour|visit|hiking|camping|walking tour|destination\w*|road trip|hotel|tourism|sightseeing',
        'Technology & Computing': r'python|java|coding|programming|linux|computer\w*|software|cloud|cybersecurity|ai|photoshop|excel|iphone|android|windows|google|samsung|internet|browser|smartphone|chatgpt|javascript|sql|database|network\w*|wifi|wi fi|router|microsoft|macbook|laptop|wordpress|blender|powerpoint',
        'Science & Engineering': r'physics|science|nasa|quantum|astronomy|planet\w*|universe|engineering|engineer\w*|electric\w*|magnet\w*|chemistry|biology|ocean|geology|volcano\w*|solar|spacecraft|telescope|satellite|rocket|stadium|bridge|skyscraper|mechanical|robot\w*',
        'History & Culture': r'history|ancient|roman|medieval|empire|archaeology|civilization\w*|renaissance|historical|museum|heritage|sengoku',
        'Crafts & DIY': r'sew\w*|fabric|crochet|knit\w*|woodworking|diy|garden\w*|drawing|painting|repair|craft\w*|origami|embroidery|carpentry|pottery',
        'Learning & Study': r'math\w*|algebra|guitar|piano|lesson\w*|study|english|learning|language|vocabulary|grammar|calculus',
        'Sports & Fitness': r'cricket|football|soccer|basketball|tennis|cycling|swimming|chess|workout|exercise|fitness|yoga|stretch\w*',
    }
    for name, pattern in rules.items():
        if has(pattern): found.append(name)
    return found

existing = json.loads(CATALOG.read_text(encoding='utf-8'))
for i, record in enumerate(existing):
    record.setdefault('id', 1001 + i)
    record['categories'] = tags(record['title']) or ['Other topics']
# These five original demo subjects were already inspected in full.
for record in existing:
    if record['id'] in {1001,1002,1003,1004,1005}:
        record['categories'] = {1001:['History & Culture'],1002:['Crafts & DIY'],1003:['Science & Engineering'],1004:['Technology & Computing'],1005:['Technology & Computing']}[record['id']]
seen = {r['sourceVideoId'] for r in existing}
seen_titles = {r['title'].lower().strip() for r in existing}
buckets = collections.defaultdict(list)
for part, file in enumerate(sys.argv[1:], 1):
    query = duckdb.connect().execute('select * from read_parquet(?)', [file])
    names = [d[0] for d in query.description]
    for row_index, values in enumerate(query.fetchall()):
        row = dict(zip(names, values)); title = row['title'] or ''
        if row['video_id'] in seen or title.lower().strip() in seen_titles: continue
        if any(ord(c)>127 for c in title if c.isalpha()): continue
        if re.search(r'\b(hfy|sci-fi|aliens|miracle|cure|healing|rebirth|soul|curse|horoscope|zodiac|trump|joker|injustice|roblox|minecraft|song|rhyme|nursery)\b', title, re.I): continue
        if not re.search(r'\b(the|how|to|a|in|for|with|and|your|of|is|my|you|this|from|best|easy)\b', title, re.I): continue
        categories = tags(title)
        if not categories: continue
        try:
            segments = ast.literal_eval(row['transcript'])
            captions = [{'startSeconds':float(s['start']), 'endSeconds':float(s['end']), 'text':s['text']} for s in segments]
            if not captions or any(not math.isfinite(c['startSeconds']) or not math.isfinite(c['endSeconds']) or c['startSeconds']<0 or c['endSeconds']<=c['startSeconds'] or not isinstance(c['text'],str) or not c['text'].strip() for c in captions): continue
            words = re.findall(r'[a-z]+', ' '.join(c['text'] for c in captions).lower())
            common={'the','a','is','and','to','you','of','in','this','it','that','we','for','with'}
            if len(words)<30 or sum(w in common for w in words)/len(words)<.1: continue
        except (ValueError,SyntaxError,TypeError,KeyError): continue
        if row['url']!='https://www.youtube.com/watch?v='+row['video_id']: continue
        bucket = categories[1] if categories[0]==FOOD else categories[0]
        buckets[bucket].append({'id':0,'sourceVideoId':row['video_id'],'sourceUrl':row['url'],'title':title,
            'dataset':'arrmlet/data-universe-youtube-1','datasetRow':(part-1)*10000+row_index,
            'sourceFile':f'transcripts_part_{part}.parquet','channel':row['channel_name'] or '',
            'categories':categories,'captions':captions})
print('Usable candidates by primary category:', {k:len(v) for k,v in buckets.items()})
next_id=max(r['id'] for r in existing)+1
while len(existing)<1000 and any(buckets.values()):
    for bucket in sorted(buckets):
        if len(existing)>=1000: break
        while buckets[bucket]:
            r=buckets[bucket].pop(0)
            if r['sourceVideoId'] in seen or r['title'].lower().strip() in seen_titles: continue
            r['id']=next_id; next_id+=1; existing.append(r)
            seen.add(r['sourceVideoId']); seen_titles.add(r['title'].lower().strip()); break
overrides = json.loads((ROOT / 'catalogs/category-overrides.json').read_text(encoding='utf-8'))
for record in existing:
    if record['sourceVideoId'] in overrides:
        record['categories'] = overrides[record['sourceVideoId']]
CATALOG.write_text(json.dumps(existing,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print('Videos:',len(existing),'Captions:',sum(len(r['captions']) for r in existing))
print('Category counts (overlap allowed):',dict(collections.Counter(t for r in existing for t in r['categories'])))
