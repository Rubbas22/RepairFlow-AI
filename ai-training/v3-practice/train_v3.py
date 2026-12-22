"""RepairFlow V3: supervised intent classification, trained from random/zero initialization."""
from pathlib import Path
import json,re,csv,collections,hashlib,sys,math
import numpy as np
from sklearn.feature_extraction import DictVectorizer
from sklearn.linear_model import SGDClassifier
from sklearn.metrics import accuracy_score,f1_score,classification_report,confusion_matrix
from scipy.special import softmax
LABELS=json.loads('''[
  "battery_problem",
  "business_hours",
  "charging_problem",
  "estimate_approval_help",
  "goodbye",
  "greeting",
  "out_of_scope",
  "overheating_problem",
  "pickup_status",
  "repair_duration",
  "repair_estimate",
  "repair_history",
  "repair_request",
  "repair_status",
  "required_information",
  "screen_problem",
  "service_information",
  "software_problem",
  "thank_you",
  "warranty_inquiry"
]''')
def norm(x):return ' '.join(re.findall('[a-z0-9]+',x.lower()))
def features(text):
    words=norm(text).split()[:24]
    f={'w:'+w:1 for w in words}
    for w in words:
        t='^'+w+'$'
        for n in (3,4,5):
            for i in range(len(t)-n+1):f['c:'+t[i:i+n]]=1
    for a,b in zip(words,words[1:]):f['b:'+a+' '+b]=1
    return f
SEEDS=['battery drain|battery backup|battery health|swollen cell|battery dies quickly|power drops|charging jaldi khatam|bateri phool gai|battery weak|charge nahi tikta|battery low', 'open today|closing time|business hours|weekend timing|shop kab khulti|dukan band|working days|open on sunday|shop timings|office hours|kitne baje', 'charger|charging port|loose cable|plugged in|adapter|not charging|usb connection|charge nahi ho raha|charging ruk jati|power cable|charge nhi hota', 'approve estimate|accept quote|confirm quotation|decline|reject estimate|approval button|permission|manzoor|ijazat|cost approve|yes to quote|authorize work', 'bye|see you|farewell|good night|later|allah hafiz|khuda hafiz|phir milte|alvida|take care|done for now', 'hi|hello|good morning|hey|salam|assalamualaikum|aoa|how are you|kaise ho|good evening|anyone there', 'weather|movie|football|cricket|recipe|politics|music|joke|poem|game|travel|song|sports|biryani|news', 'overheat|too hot|getting warm|temperature high|garam|garmi|heat issue|burning hot|heats up|heating', 'pickup|pick up|collect|collection|ready|receive device|delivery|pockup|pikup|pickp|le jaun|lene aaun|mil sakta|wapas lene|tayyar', 'duration|how long|time remaining|eta|finish date|completion time|how many days|kitna time|kitni dair|kab tak|waqt|din lagenge|expected date', 'cost|estimate|quote|price|amount|charges|quotation|total bill|kharcha|kitne paise|qeemat|kitna paisa|rate|fees', 'history|past|previous|older tickets|last repair|completed jobs|closed repairs|records|purani|pehle|pichli|pehlay', 'new repair|book|register|create ticket|submit request|appointment|open ticket|start repair|jama karwana|nayi request|darj|theek karwana|booking', 'status|progress|update|current stage|inspection|technician assigned|repair tracking|where is|track|kya bana|kahan tak|haal|kis stage|kya hua|kaam hua', 'required|documents|what to bring|details needed|information|serial number|receipt needed|proof|kya chahiye|zaroori|konsi maloomat|kaghaz', 'screen|display|touch|glass|flickering|lines|crack|blank display|black spot|toot gai|panel|lcd', 'services|do you fix|supported|offer|available|what repairs|types of devices|brands|repair karte|kon se|sahulat|service list', 'software|apps|crash|freeze|hang|slow|boot loop|restart|stuck|lag|system error|virus|atka|chal nahi rahi', 'thanks|thank you|helpful|appreciate|grateful|shukriya|shukria|meherbani|jazakallah|madad mili', 'warranty|guarantee|covered|claim|coverage|warrenty|free replacement|expiry|garanti|zamanat|waranty']
def data(path):
    with open(path,encoding='utf-8-sig') as f: rows=list(csv.DictReader(f))
    practice=all(r["source"]=="ai_assisted_draft" for r in rows)
    seen=set();groups={};parts={'train':[],'validation':[],'test':[]}
    for r in rows:
        q=norm(r['text'])
        assert q and q not in seen and len(q.split())<=24
        seen.add(q)
        assert r['source']==('ai_assisted_draft' if practice else 'student') and r['intent'] in LABELS
        assert r['group'] and groups.setdefault(r['group'],r['split'])==r['split']
        parts[r['split']].append(r)
    for part in parts.values():assert {r['intent'] for r in part}==set(LABELS)
    if practice:
        assert [len(x) for x in parts.values()]==[7000,1480,1520]
        for label,line in zip(LABELS,SEEDS):
            for phrase in line.split('|'):
                if norm(phrase) not in seen:
                    parts['train'].append(dict(text=phrase,intent=label,seed=True))
    return list(parts.values())
    return list(parts.values())
def dump(p,obj):p.write_text(json.dumps(obj,indent=2),encoding='utf-8')
def train(path,out):
    out=Path(out);out.mkdir(exist_ok=True,parents=True)
    tr,va,te=data(path)
    y,v,t=[np.array([LABELS.index(r['intent']) for r in rows]) for rows in [tr,va,te]]
    vec=DictVectorizer(dtype=np.float32)
    X=vec.fit_transform(features(r['text']) for r in tr)
    V=vec.transform(features(r['text']) for r in va)
    names=vec.get_feature_names_out().tolist()
    support=np.array([np.asarray(X[y==i].sum(axis=0)).ravel()>0 for i in range(20)]).sum(axis=0)
    vals=[];best=-1
    for mode,word,bigram,alpha,boost in [('mixed',3,0,.01,8),('char',0,0,.01,8),('mixed',4,0,.003,4),('mixed',2,0,.05,12)]:
        weights=np.array([word if n.startswith('w:') else bigram if n.startswith('b:') else 1 for n in names])/np.sqrt(np.maximum(support,1))
        model=SGDClassifier(loss='log_loss',alpha=alpha,max_iter=100,random_state=42,tol=1e-4,average=True)
        model.fit(X.multiply(weights).tocsr(),y,sample_weight=np.array([boost if r.get("seed") else 1 for r in tr],dtype=X.multiply(weights).dtype))
        W=(model.coef_.T*weights[:,None]).astype('float32');b=model.intercept_.astype('float32')
        scores=V@W+b
        f=float(f1_score(v,scores.argmax(1),average='macro'))
        vals.append(dict(boost=boost,mode=mode,word=word,bigram=bigram,alpha=alpha,val_macro_f1=f))
        print(vals[-1],flush=True)
        if f>best:best=f;selected=(W,b,scores,vals[-1])
    W,b,scores,settings=selected
    temp=min([.5,1,2,3,4,6,8,10,15,20,30],key=lambda k:-np.log(np.maximum(softmax(scores/k,axis=1)[np.arange(len(v)),v],1e-12)).mean())
    W=W/temp;b=b/temp
    unknown=LABELS.index('out_of_scope')
    val=softmax(V@W+b,axis=1)
    def accept(p,th,margin):
        top=np.sort(p,axis=1)
        return (p.argmax(1)!=unknown)&(top[:,-1]>=th)&((top[:,-1]-top[:,-2])>=margin)
    def objective(pair):
        a=accept(val,*pair);correct=val.argmax(1)==v
        return ((a&correct).sum()-4*(a&~correct).sum(),a.sum())
    th,margin=max([(i,j) for i in [.65,.75,.8,.85,.9,.95,.98,.99] for j in [.05,.1,.2,.3]],key=objective)
    T=vec.transform(features(r['text']) for r in te)
    p=softmax(T@W+b,axis=1);pred=p.argmax(1);mask=accept(p,th,margin)
    scores=dict(source='AI-assisted practice only' if any(r.get('seed') for r in tr) else 'student CSV',train_rows=len(tr),sha256=hashlib.sha256(Path(path).read_bytes()).hexdigest(),candidates=vals,selected=settings,temperature=temp,threshold=th,margin=margin,train_accuracy=accuracy_score(y,(X@W+b).argmax(1)),validation_accuracy=accuracy_score(v,val.argmax(1)),test_accuracy=accuracy_score(t,pred),macro_f1=float(f1_score(t,pred,average='macro')),accepted=int(mask.sum()),correct_accepted=int(((pred==t)&mask).sum()),coverage=float(mask.mean()),accepted_accuracy=float((pred[mask]==t[mask]).mean()) if mask.any() else None,repair_status_correct=int(((pred==t)&(t==LABELS.index('repair_status'))).sum()),total=len(t))
    dump(out/'results.json',scores)
    dump(out/'per_intent.json',classification_report(t,pred,target_names=LABELS,output_dict=True,zero_division=0))
    dump(out/'vocabulary.json',{k:i for i,k in enumerate(names)})
    dump(out/'intent_labels.json',LABELS)
    dump(out/'preprocessing_config.json',dict(format='rf_binary_v2',max_length=24,width=len(names),confidence_threshold=th,margin=margin))
    np.savez(out/'weights.npz',W=W,b=b)
    with (out/'predictions.csv').open('w',newline='',encoding='utf-8') as f:
        wr=csv.writer(f);wr.writerow(['text','true','prediction','accepted','score'])
        for r,i,m,pr in zip(te,pred,mask,p):wr.writerow([r['text'],r['intent'],LABELS[i],bool(m),float(pr.max())])
    print(scores)
    return W,b,T,p,t
if __name__=='__main__':train(sys.argv[1],sys.argv[2])
