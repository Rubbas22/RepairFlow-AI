"""RepairFlow: reproducible, randomly initialized intent classifier. No pretrained weights."""
import argparse, csv, json, re, random, os, difflib
from collections import Counter
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
SEED, LENGTH = 42, 24

def norm(text):
    return ' '.join(re.sub(r'[^a-z0-9]+', ' ', text.lower()).split())

def read_rows(path):
    with path.open(encoding='utf-8-sig', newline='') as f:
        return [(r['text'].strip(), r['intent'].strip(), r.get('source','').strip()) for r in csv.DictReader(f)]

def dump(path,obj):
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False), encoding='utf-8')

def save_rows(path,rows):
    with path.open('w',encoding='utf-8',newline='') as f:
        w=csv.writer(f); w.writerow(['text','intent','source']); w.writerows(rows)

def prepare():
    labels=json.loads((ROOT/'intents.json').read_text(encoding='utf-8-sig'))
    if len(labels)!=20 or len(set(labels))!=20: raise ValueError("Expected 20 unique intent labels")
    for folder in ("reports","preprocessing"): (ROOT/folder).mkdir(exist_ok=True)
    student=read_rows(ROOT/'dataset/student_examples.csv')
    if not student: raise ValueError("Write your own examples in dataset/student_examples.csv first.")
    if any(r[2]!='student' for r in student): raise ValueError("Use only your own examples with source student.")
    seen={}; clean=[]
    for text,label,source in student:
        n=norm(text)
        if not n or label not in labels: raise ValueError(f'Invalid example: {text!r}, {label!r}')
        if n in seen:
            if seen[n]!=label: raise ValueError(f'Conflicting labels: {text!r}')
            continue
        seen[n]=label; clean.append((text,label,source or 'unspecified'))
    # Group close paraphrases within each class before splitting, to reduce template leakage.
    # Similarity is a heuristic; manual review of split files is still needed.
    rng=random.Random(SEED); splits=[[],[],[]]
    for label in labels:
        rows=[r for r in clean if r[1]==label]; groups=[]
        for r in rows:
            n=norm(r[0]); matched=[]
            for i,g in enumerate(groups):
                if any(difflib.SequenceMatcher(None,n,norm(s[0])).ratio()>=.85 for s in g): matched.append(i)
            group=[r]
            for i in reversed(matched): group+=groups.pop(i)
            groups.append(group)
        if len(groups)<3: raise ValueError(f"Need at least three distinct groups for {label}")
        rng.shuffle(groups); groups.sort(key=len,reverse=True)
        target=[len(rows)*.70,len(rows)*.15,len(rows)*.15]; sizes=[0,0,0]
        for group in groups:
            idx=max(range(3),key=lambda i:(target[i]-sizes[i])/target[i])
            splits[idx].extend(group); sizes[idx]+=len(group)
        if min(sizes)==0: raise ValueError(f'Not enough distinct examples for {label}: {sizes}')
    for name,rows in zip(['train','validation','test'],splits):
        rng.shuffle(rows); save_rows(ROOT/f'dataset/{name}.csv',rows)
    print('Clean examples:',len(clean),'| intents:',len(labels),'| student additions:',len(student))
    for name,rows in zip(['train','validation','test'],splits): print(name,len(rows),dict(sorted(Counter(r[1] for r in rows).items())))
    return labels,splits

def main():
    parser=argparse.ArgumentParser(); parser.add_argument('--check-data',action='store_true'); args=parser.parse_args()
    labels,(train,val,test)=prepare()
    if args.check_data: return
    os.environ.setdefault('TF_CPP_MIN_LOG_LEVEL','2')
    import numpy as np
    import tensorflow as tf
    import matplotlib
    matplotlib.use('Agg')
    import matplotlib.pyplot as plt
    from sklearn.metrics import classification_report, confusion_matrix, accuracy_score, precision_recall_fscore_support
    tf.keras.utils.set_random_seed(SEED)
    # Vocabulary is fitted only on training examples. 0=padding, 1=unknown.
    counts=Counter(w for text,_,_ in train for w in norm(text).split())
    vocab={'<PAD>':0,'<UNK>':1}
    for word,_ in sorted(counts.items(),key=lambda pair:(-pair[1],pair[0]))[:3998]: vocab[word]=len(vocab)
    def encode(rows):
        x=np.zeros((len(rows),LENGTH),dtype=np.int32)
        for i,(text,_,_) in enumerate(rows):
            ids=[vocab.get(w,1) for w in norm(text).split()[:LENGTH]]; x[i,:len(ids)]=ids
        return x,np.array([labels.index(r[1]) for r in rows],dtype=np.int32)
    xtr,ytr=encode(train); xv,yv=encode(val); xt,yt=encode(test)
    model=tf.keras.Sequential([tf.keras.Input(shape=(LENGTH,),dtype='int32',name='tokens'),tf.keras.layers.Embedding(len(vocab),48,name='trainable_embedding'),tf.keras.layers.GlobalAveragePooling1D(),tf.keras.layers.Dense(64,activation='relu'),tf.keras.layers.Dropout(.15),tf.keras.layers.Dense(len(labels),activation='softmax',name='intent_probabilities')])
    model.compile(optimizer=tf.keras.optimizers.Adam(.003),loss='sparse_categorical_crossentropy',metrics=['accuracy'])
    model.summary()
    history=model.fit(xtr,ytr,validation_data=(xv,yv),epochs=100,batch_size=16,callbacks=[tf.keras.callbacks.EarlyStopping(monitor='val_loss',patience=12,restore_best_weights=True)],verbose=2).history
    model.save(ROOT/'model/repairflow_model.keras')
    dump(ROOT/'preprocessing/vocabulary.json',vocab); dump(ROOT/'preprocessing/intent_labels.json',labels)
    # Choose rejection threshold on validation only. Unknown class is an explicit label.
    unknown=labels.index('out_of_scope'); pv=model.predict(xv,verbose=0)
    def reject(p,t,x): return np.where((p.max(axis=1)<t)|(~(x>1).any(axis=1)),unknown,p.argmax(axis=1))
    def macro(y,p): return precision_recall_fscore_support(y,p,labels=list(range(len(labels))),average='macro',zero_division=0)[2]
    candidates=[.25,.35,.45,.55,.65,.75,.85]
    threshold=max(candidates,key=lambda t:(macro(yv,reject(pv,t,xv)),t))
    dump(ROOT/'preprocessing/preprocessing_config.json',{'max_length':LENGTH,'padding':'post','truncation':'post','pad_id':0,'unk_id':1,'normalization':'lowercase; replace non-ASCII a-z0-9 with spaces; split whitespace','confidence_threshold':threshold,'input_dtype':'int32','output':'float32 probabilities','seed':SEED})
    # Export built-in TFLite ops. Freeze variables via SavedModel conversion path.
    export_dir=ROOT/'model/saved_model'
    model.export(str(export_dir))
    converter=tf.lite.TFLiteConverter.from_saved_model(str(export_dir)); converter.target_spec.supported_ops=[tf.lite.OpsSet.TFLITE_BUILTINS]
    binary=converter.convert(); (ROOT/'model/repairflow_model.tflite').write_bytes(binary)
    p=model.predict(xt,verbose=0); pred=reject(p,threshold,xt)
    lite=tf.lite.Interpreter(model_content=binary); lite.allocate_tensors(); inp=lite.get_input_details()[0]; out=lite.get_output_details()[0]
    lp=[]
    for x in xt:
        lite.set_tensor(inp['index'],x.reshape(1,LENGTH).astype(inp['dtype'])); lite.invoke(); lp.append(lite.get_tensor(out['index'])[0].copy())
    lp=np.array(lp); lpred=reject(lp,threshold,xt)
    precision,recall,f1,_=precision_recall_fscore_support(yt,pred,labels=list(range(len(labels))),average='macro',zero_division=0)
    metrics={'dataset_provenance':dict(Counter(r[2] for r in train+val+test)),'split_counts':{'train':len(train),'validation':len(val),'test':len(test)},'seed':SEED,'tensorflow_version':tf.__version__,'epochs_completed':len(history['loss']),'training_accuracy':float(model.evaluate(xtr,ytr,verbose=0)[1]),'validation_accuracy':float(model.evaluate(xv,yv,verbose=0)[1]),'test_accuracy_raw':float(accuracy_score(yt,p.argmax(1))),'test_accuracy_with_rejection':float(accuracy_score(yt,pred)),'macro_precision':float(precision),'macro_recall':float(recall),'macro_f1':float(f1),'unknown_intent_recall':float((pred[yt==unknown]==unknown).mean()),'threshold':threshold,'tflite_accuracy_with_rejection':float(accuracy_score(yt,lpred)),'keras_tflite_prediction_agreement':float((pred==lpred).mean()),'tflite_bytes':len(binary)}
    dump(ROOT/'reports/evaluation_metrics.json',metrics); dump(ROOT/'reports/training_history.json',{k:[float(v) for v in vs] for k,vs in history.items()})
    dump(ROOT/'reports/per_intent.json',classification_report(yt,pred,labels=list(range(len(labels))),target_names=labels,output_dict=True,zero_division=0))
    cm=confusion_matrix(yt,pred,labels=list(range(len(labels))))
    fig,ax=plt.subplots(figsize=(13,11)); im=ax.imshow(cm,cmap='Blues'); fig.colorbar(im,ax=ax); ax.set_xticks(range(len(labels)),labels,rotation=70,ha='right'); ax.set_yticks(range(len(labels)),labels); ax.set_xlabel('Predicted intent'); ax.set_ylabel('Actual intent'); ax.set_title('Held-out test confusion matrix (with confidence rejection)');
    for i in range(len(labels)):
        for j in range(len(labels)):
            if cm[i,j]: ax.text(j,i,str(cm[i,j]),ha='center',va='center',fontsize=8)
    fig.tight_layout(); fig.savefig(ROOT/'reports/confusion_matrix.png',dpi=150); plt.close(fig)
    fig,axes=plt.subplots(1,2,figsize=(11,4));
    for ax,metric in zip(axes,['accuracy','loss']):
        ax.plot(history[metric],label='Train'); ax.plot(history['val_'+metric],label='Validation'); ax.set_title(metric.title()); ax.set_xlabel('Epoch'); ax.legend()
    fig.tight_layout(); fig.savefig(ROOT/'reports/training_history.png',dpi=150); plt.close(fig)
    with (ROOT/'reports/test_predictions.csv').open('w',encoding='utf-8',newline='') as f:
        w=csv.writer(f); w.writerow(['text','true_intent','predicted_intent','confidence','tflite_intent','source']); w.writerows([r[0],r[1],labels[int(a)],float(b.max()),labels[int(c)],r[2]] for r,a,b,c in zip(test,pred,p,lpred))
    print(json.dumps(metrics,indent=2)); print('TRAINING AND TFLITE VERIFICATION COMPLETE')
    if not any(r[2].startswith('student') for r in train+val+test): print('WARNING: AI-assisted draft only. Do not claim this dataset was authored by the student.')
if __name__=='__main__': main()
