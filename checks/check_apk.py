"""Static 16 KiB checks of uncompressed 64-bit libraries and ELF LOAD alignment."""
import zipfile,sys,struct
from pathlib import Path
apk=Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).resolve().parents[1]/'app/build/outputs/apk/debug/app-debug.apk'
def verify(data):
    if data[:6]!=b'\x7fELF\x02\x01':return False
    off=struct.unpack_from('<Q',data,32)[0]
    stride,count=struct.unpack_from('<HH',data,54)
    segments=[struct.unpack_from('<IIQQQQQQ',data,off+i*stride) for i in range(count)]
    loads=[r for r in segments if r[0]==1]
    return bool(loads) and all(r[7]>=16384 and (r[2]-r[3])%16384==0 for r in loads)
passed=True
n=0
with zipfile.ZipFile(apk) as z, apk.open('rb') as stream:
    for i in z.infolist():
        if not i.filename.startswith(('lib/arm64-v8a/','lib/x86_64/')) or not i.filename.endswith('.so'):continue
        n+=1
        stream.seek(i.header_offset+26)
        start=i.header_offset+30+sum(struct.unpack('<HH',stream.read(4)))
        ok=verify(z.read(i)) and (i.compress_type!=0 or start%16384==0)
        print('PASS' if ok else 'FAIL',i.filename)
        passed &= ok
if not n:sys.exit('No 64-bit libraries found. Inspect ABI packaging.')
sys.exit(0 if passed else 1)
