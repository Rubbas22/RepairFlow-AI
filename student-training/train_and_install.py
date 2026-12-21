"""Train from the student's own CSV, verify export and replace the four matching assets together."""
from pathlib import Path
import sys,subprocess,json,shutil,hashlib,tempfile,os
from datetime import datetime
root=Path(__file__).resolve().parent
dest=root.parent/'app/src/main/assets/repairflow_ai'
args=[sys.executable,str(root/'model/train_model.py')]
if __name__=='__main__':
    subprocess.run(args+['--check-data'],check=True)
    if '--check-data' in sys.argv:sys.exit(0)
    with tempfile.TemporaryDirectory() as tmp:
        run=Path(tmp)
        for name in ('model','dataset','reports','preprocessing'):(run/name).mkdir()
        for f in ('intents.json','model/train_model.py','dataset/student_examples.csv'):shutil.copy2(root/f,run/f)
        subprocess.run([sys.executable,str(run/'model/train_model.py')],check=True)
        files=[run/'model/repairflow_model.tflite']+[run/'preprocessing'/f for f in ('vocabulary.json','intent_labels.json','preprocessing_config.json')]
        metrics=json.loads((run/'reports/evaluation_metrics.json').read_text())
        if files[0].read_bytes()[4:8]!=b'TFL3' or json.loads(files[2].read_text())!=json.loads((root/'intents.json').read_text()) or metrics['keras_tflite_prediction_agreement']<0.99:
            raise RuntimeError('Export mismatch. Old Android assets kept.')
        if (run/'dataset/student_examples.csv').read_bytes()!=(root/'dataset/student_examples.csv').read_bytes():raise RuntimeError('Dataset changed during training. Retry.')
        (run/'reports/hashes.json').write_text(json.dumps({f.name:hashlib.sha256(f.read_bytes()).hexdigest() for f in files+[run/'dataset/student_examples.csv']},indent=2))
        for folder in ('reports','preprocessing','dataset'):shutil.copytree(run/folder,root/folder,dirs_exist_ok=True)
        for ext in ('keras','tflite'):shutil.copy2(run/('model/repairflow_model.'+ext),root/'model')
        backup=root/'local-backups'/datetime.now().strftime('%Y%m%d_%H%M%S_%f')
        shutil.copytree(dest,backup)
        try:
            for f in files:
                shutil.copy2(f,dest/(f.name+'.new'))
                os.replace(dest/(f.name+'.new'),dest/f.name)
        except Exception:
            shutil.copytree(backup,dest,dirs_exist_ok=True)
            for f in files:(dest/(f.name+'.new')).unlink(missing_ok=True)
            raise
        print('Android assets updated. Rebuild APK. Check reports/evaluation_metrics.json before submission.')
