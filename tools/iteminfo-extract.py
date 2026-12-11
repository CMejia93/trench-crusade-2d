import re,json,sys
U='/mnt/user-data/uploads/'
files=[U+'f393f806-Warbands-of-Trench-Crusade.pdf.txt',U+'407bb63d-Trench-Crusade-Digital-Rulebook.pdf.txt']
d='/home/claude/tcsim/engine/src/main/resources/data/v1.1/'
W=json.load(open(d+'weapons.json'))['items']; R=json.load(open(d+'rules.json'))['items']
NOISE=re.compile(r"^(Warband|Creation|Special|Rules|Armoury|Tables|Battlekit|Elite Warband|Entries|Troops Warband|Starting a|New Antioch|Trench Pilgrims|Iron Sultanate|Heretic Legions|Black Grail|The Court|Mercenaries|Keywords|Campaign|Scenarios|Ranged|Weapons|Melee|Warband Variants|Variants|Goetic Power|List|Choose a|Faction|Recruit your|Digital Rulebook|VP|Equipment|Shields|Armour|Grenades|Melee Weapons|Ranged Weapons)\s*$|Trench Crusade\s*$|^\d+\s*$|^\d+ .*-Trench Crusade")
import unicodedata
def norm(s): return ''.join(c for c in unicodedata.normalize('NFD',s.replace('’',"'").replace('“','"').replace('”','"')) if unicodedata.category(c)!='Mn').strip()
texts=[]
for f in files:
    L=[norm(l.rstrip('\n')) for l in open(f)]
    texts.append(L)
def cands(name):
    n=norm(name); out=[n]
    if ' (' in n: out.append(n.split(' (')[0])
    out.append(re.sub(r'\s*\(\d+ Glory\)','',n))
    if n=='Trench Companion': out.append('Trench Dog')
    if n.startswith('Restraining Muzzle'): out.append('Restraining Muzzle')
    out+= [o+'s' for o in out]
    return list(dict.fromkeys(out))
allnames=set()
for x in W+R: allnames|=set(c.lower() for c in cands(x['name']))
def isHeading(l):
    return re.match(r".{3,45} \| \d",l) is not None or l.lower() in allnames
def find(name):
    for L in texts:
        for i,l in enumerate(L):
            base=l.split(' | ')[0].strip().lstrip('•').strip() if ' | ' in l else l.lstrip('•').strip()
            if base.lower() in [c.lower() for c in cands(name)] and (' | ' in l or True):
                for j in range(i+1,min(i+10,len(L))):
                    if L[j].startswith('Type Range Keywords'): return L,i,j
                    if j>i+1 and isHeading(L[j]): break
    return None
def parse(name):
    r=find(name)
    if not r: return None
    L,i,j=r
    lore=' '.join(l.strip() for l in L[i+1:j] if not NOISE.search(l.strip())).strip()
    # type line + keywords
    k=j+1; typ=L[k] if k<len(L) else ''
    kw=[typ]
    k+=1
    while k<len(L) and not L[k].startswith(('*','•')) and not NOISE.search(L[k].strip()) and not isHeading(L[k]) and len(L[k])<60 and not L[k].endswith('.') and L[k].strip() and re.match(r'^[A-Z0-9 ,\-\(\)"\'/\.+]+$',L[k].strip()):
        kw.append(L[k]); k+=1
    kwtxt=' '.join(x.strip() for x in kw)
    # rules
    rules=[];cur=None;n=0
    while k<len(L) and n<60:
        l=L[k].strip(); n+=1
        if NOISE.search(l) or not l: k+=1; continue
        if isHeading(l) or l.startswith('Type Range'): break
        m=re.match(r'^[\*•]\s*([^:]{2,60}):\s*(.*)',l)
        if m:
            cur=[m.group(1).strip(),m.group(2)]; rules.append(cur)
        elif cur is not None and not re.match(r'^[A-Z][A-Za-z\' \-]{2,40}$',l) or (cur is not None and l.endswith(('.',',',';',')'))) :
            cur[1]+=' '+l
        else: break
        k+=1
    return dict(lore=lore,type=kwtxt,rules=[dict(name=a,text=re.sub(r'\s+',' ',b).strip()) for a,b in rules])
out={}
for x in W+R:
    p=parse(x['name'])
    if p: out[x['id']]=p
print(len(out),'of',len(W)+len(R),file=sys.stderr)
miss=[x['id'] for x in W+R if x['id'] not in out]
print('missing',miss,file=sys.stderr)
json.dump(out,open('/tmp/item-info.json','w'),indent=1,ensure_ascii=False)

# ---- second stage: convert to the resource file (keywords split, stray capitals removed) + manual 1.1 entries
res={}
for k,v in out.items():
    t=re.sub(r"''",'"',v['type'])
    m=re.match(r"^(1-Handed|2-Handed|Equipment|Armour|Shield|Grenade|Special)\s*(\S+/Melee|\d+\"(?:/Melee)?|Melee|-)?\s*(.*)$",t)
    kws=re.sub(r" [A-Z]{1,3}$","",(m.group(3) if m else '').strip())
    kl=[x.strip().title() for x in re.split(r",\s*(?![^()]*\))",kws) if x.strip() and x.strip()!='-']
    res[k]={"keywords":kl,"lore":v['lore'],"rules":[{"name":r['name'],"text":re.sub(r' [A-Z]{1,3}$','',r['text'])} for r in v['rules']]}
if 'trench-companion' in res: res['trench-companion']['rules'].append({"name":"Trench Companion (1.1)","text":"Renamed from Trench Dog. If a Trench Companion forms a Fireteam with a model, the Fireteam cannot be disbanded."})
res['regimental-kasik']={"keywords":["Leader"],"lore":"","rules":[{"name":"Regimental Kaşik","text":"Do not count friendly Janissaries that are Out of Action in the Morale Phase. Counts as a Musical Instrument for the Mehterân ability."}]}
res['altar-of-torment']={"keywords":["Deployable","Impassable Terrain"],"lore":"","rules":[{"name":"Altar of Torment","text":"Must be mounted on a 60mm+ base. At the start of the game you can place a Wretched on the Altar, or have a Wretched use an ACTION to be placed on it. A DEMONIC model within 1\" of the Altar with a Wretched can use a Wrack With Pain ACTION to make an Injury roll with up to +3 INJURY DICE and gain 2 SIN MARKERS for each +1 INJURY DICE added."}]}
import sys
json.dump({"rulesVersion":"v1.1","items":res},open('/home/claude/tcsim/engine/src/main/resources/data/v1.1/item-info.json','w'),indent=1,ensure_ascii=False)
print('wrote',len(res),file=sys.stderr)
