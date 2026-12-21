import base64
"""RepairFlow customer pickup viewer. Firebase user tokens stay in memory."""
import json,os,queue,re,secrets,struct,threading,time,zlib
from pathlib import Path
from urllib.request import Request,urlopen
from urllib.error import HTTPError
from urllib.parse import urlencode
import tkinter as tk
from tkinter import messagebox
from qrencoder import QRCode,QRErrorCorrectLevel,QR8bitByte

ROOT=Path(__file__).resolve().parent.parent
OUT=ROOT/'.gradle'/'RepairFlowPickup'
def config():
    data=json.loads((ROOT/'app/google-services.json').read_text(encoding='utf-8-sig'))
    client=next(c for c in data['client'] if c['client_info']['android_client_info']['package_name']=='com.rubbas.repairflow')
    project=data['project_info']['project_id']
    if not re.fullmatch('[a-z0-9-]+',project):raise ValueError()
    return project,client['api_key'][0]['current_key']

def png(ticket,code):
    qr=QRCode(None,QRErrorCorrectLevel.M)
    qr.addData(QR8bitByte('RF1:'+ticket+':'+code))
    qr.make()
    n=qr.moduleCount
    scale=360//(n+8)
    size=(n+8)*scale
    rows=[]
    for y in range(-4,n+4):
        row=bytes(0 if 0<=y<n and 0<=x<n and qr.modules[y][x] else 255 for x in range(-4,n+4) for _ in range(scale))
        rows.append((b'\0'+row)*scale)
    def chunk(tag,b):
        return struct.pack('>I',len(b))+tag+b+struct.pack('>I',zlib.crc32(tag+b))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',size,size,8,0,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(rows)))+chunk(b'IEND',b'')

class Problem(Exception):pass
def request(url,data=None,token=None,form=False):
    headers={'Content-Type':'application/x-www-form-urlencoded' if form else 'application/json'}
    if token:headers['Authorization']='Bearer '+token
    body=None if data is None else (urlencode(data) if form else json.dumps(data)).encode()
    with urlopen(Request(url,body,headers),timeout=12) as r:return json.load(r)

def string(v):return {'stringValue':v}
def field(doc,k):return doc.get('fields',{}).get(k,{}).get('stringValue','')
class Customer:
    def __init__(self,project,key,email,password):
        self.key=urlencode({'key':key})
        try:
            result=request('https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?'+self.key,
                         {'email':email,'password':password,'returnSecureToken':True})
        except HTTPError as e:
            raise Problem('Sign-in failed (HTTP %s). Check credentials and Firebase API key restrictions.'%e.code)
        self.uid=result['localId']
        self.token=result['idToken']
        self.refresh=result['refreshToken']
        self.expires=time.monotonic()+int(result['expiresIn'])-120
        self.base='projects/'+project+'/databases/(default)/documents'
        self.url='https://firestore.googleapis.com/v1/'+self.base
        self.cache={}
    def api(self,path,data=None):
        return request(self.url+path,data,self.token)
    def get_pass(self,t):
        path='/pickupPasses/'+t
        try:d=self.api(path)
        except HTTPError as e:
            if e.code!=404:raise
            code=secrets.token_hex(8).upper()
            create={'update':{'name':self.base+path,'fields':{'ticketId':string(t),'customerUid':string(self.uid),'code':string(code)}},
                    'updateTransforms':[{'fieldPath':'createdAt','setToServerValue':'REQUEST_TIME'}],
                    'currentDocument':{'exists':False}}
            try:self.api(':commit',{'writes':[create]})
            except HTTPError as ex:
                if ex.code not in (403,409,400):raise
            d=self.api(path)
        code=field(d,'code')
        if field(d,'customerUid')!=self.uid or field(d,'ticketId')!=t or not re.fullmatch('[0-9A-F]{16}',code):
            raise Problem('Invalid pickup record. Check this ticket in the app.')
        return code
    def sync(self):
        if time.monotonic()>=self.expires:
            r=request('https://securetoken.googleapis.com/v1/token?'+self.key,{'grant_type':'refresh_token','refresh_token':self.refresh},form=True)
            self.token=r['id_token'];self.refresh=r['refresh_token'];self.expires=time.monotonic()+int(r['expires_in'])-120
        profile=self.api('/users/'+self.uid)
        if field(profile,'role')!='customer' or profile['fields'].get('active',{}).get('booleanValue') is False:
            raise Problem('Use the active CUSTOMER account linked to the ticket.')
        query={'from':[{'collectionId':'repairTickets'}],'where':{'fieldFilter':{'field':{'fieldPath':'customerUid'},'op':'EQUAL','value':string(self.uid)}},
               'select':{'fields':[{'fieldPath':x} for x in ('customerUid','status','deviceLabel')]}}
        found={}
        for rec in self.api(':runQuery',{'structuredQuery':query}):
            doc=rec.get('document',{})
            if field(doc,'status')!='ready_for_pickup' or field(doc,'customerUid')!=self.uid:continue
            t=doc['name'].split('/')[-1]
            if not re.fullmatch('[a-zA-Z0-9_-]{1,128}',t):continue
            if t in self.cache:found[t]=self.cache[t];continue
            code=self.get_pass(t)
            found[t]=(field(doc,'deviceLabel') or 'Device',png(t,code))
        self.cache=found
        return found

def save(records):
    OUT.mkdir(parents=True,exist_ok=True)
    for f in OUT.glob('RF1-*.png'):
        if f.stem[4:] not in records:f.unlink()
    for t,(_,data) in records.items():
        p=OUT/('RF1-'+t+'.png')
        if not p.exists() or p.read_bytes()!=data:p.write_bytes(data)

class Desk:
    def __init__(self,window,cfg):
        self.root=window;self.cfg=cfg;self.generation=0;self.events=queue.Queue()
        self.pending=False;self.customer=None;self.records={};self.photo=None;self.timer=None
        window.title('RepairFlow   /   Customer pickup')
        window.geometry('830x600');window.minsize(780,565);window.configure(bg='#eff6f5')
        window.protocol('WM_DELETE_WINDOW',self.close)
        tk.Label(window,text='RepairFlow   /   Pickup passes',anchor='w',font=('Segoe UI',17,'bold'),bg='#075d55',fg='white',padx=24,pady=15).pack(fill='x')
        self.status=tk.StringVar()
        tk.Label(window,textvariable=self.status,wraplength=740,bg='#eff6f5',fg='#075d55',font=('Segoe UI',10),pady=11).pack(side='bottom')
        self.body=tk.Frame(window,bg='#eff6f5');self.body.pack(expand=True,fill='both',padx=24,pady=14)
        self.login();window.after(100,self.receive)
    def label(self,p,text,size=11):
        w=tk.Label(p,text=text,bg=p['bg'],fg='#183836',font=('Segoe UI',size),wraplength=390)
        w.pack(pady=5);return w
    def button(self,p,text,cmd):
        w=tk.Button(p,text=text,command=cmd,bg='#087969',fg='white',relief='flat',font=('Segoe UI',11),padx=18,pady=8)
        w.pack(pady=6);return w
    def clear(self):
        for w in self.body.winfo_children():w.destroy()
    def reset(self):
        self.generation+=1;self.customer=None;self.records={};self.photo=None;self.pending=False
        if self.timer:self.root.after_cancel(self.timer);self.timer=None
        try:save({})
        except OSError:messagebox.showwarning('Cleanup','Close any open PNG and remove old passes from '+str(OUT))
    def close(self):
        self.reset();self.root.destroy()
    def login(self,msg=''):
        self.clear();self.reset()
        self.status.set(msg or 'Use one laptop window. Keep Reception open on your phone.')
        self.label(self.body,'Customer sign-in',20)
        self.label(self.body,'Sign in with the customer email linked to the repair. This window creates pickup passes for ready tickets and saves them locally while open.')
        self.label(self.body,'Email')
        self.email=tk.Entry(self.body,width=36,font=('Segoe UI',13));self.email.pack();self.email.focus_set()
        self.label(self.body,'Password')
        self.pwd=tk.Entry(self.body,width=36,show='*',font=('Segoe UI',13));self.pwd.pack()
        self.pwd.bind('<Return>',lambda e:self.start())
        self.button(self.body,'Sign in and watch tickets',self.start)
        self.label(self.body,'Passwords are not saved. Use a private laptop and test accounts for demonstrations.',10)
    def start(self):
        if self.pending:return
        email=self.email.get().strip();pw=self.pwd.get()
        if not email or not pw:self.status.set('Enter email and password.');return
        self.pwd.delete(0,'end');self.fetch((email,pw))
    def fetch(self,credentials=None):
        if self.pending:return
        if self.timer:self.root.after_cancel(self.timer);self.timer=None
        self.pending=True;self.status.set('Checking Firebase…')
        generation=self.generation;customer=self.customer
        def worker():
            try:
                c=customer or Customer(*self.cfg,*credentials)
                result=(c,c.sync(),None)
            except Problem as e:result=(None,None,str(e))
            except HTTPError as e:result=(None,None,'Firebase HTTP %s. Check published rules, linked customer and API settings.'%e.code)
            except Exception as e:result=(None,None,'Sync failed ('+type(e).__name__+'). Check internet and sign in again.')
            self.events.put((generation,result))
        threading.Thread(target=worker,daemon=True).start()
    def display(self,event=None):
        idx=self.lst.curselection()
        if not idx:return
        t=self.keys[idx[0]]
        self.photo=tk.PhotoImage(data=base64.b64encode(self.records[t][1]).decode("ascii"),format='png')
        self.qr.config(image=self.photo,text='');self.caption.config(text='Ticket   '+t)
    def receive(self):
        self.root.after(100,self.receive)
        try:g,(customer,records,error)=self.events.get_nowait()
        except queue.Empty:return
        if g!=self.generation:return
        self.pending=False
        if error:self.login(error);return
        try:save(records)
        except OSError:self.login('Could not write PNG. Check folder permissions.');return
        if self.customer is None:
            self.clear()
            left=tk.Frame(self.body,bg='#eff6f5');left.pack(side='left',fill='y')
            self.label(left,'Ready for pickup',15)
            self.lst=tk.Listbox(left,width=32,height=9,font=('Segoe UI',11),selectbackground='#087969',exportselection=False)
            self.lst.pack();self.lst.bind('<<ListboxSelect>>',self.display)
            self.button(left,'Refresh now',self.fetch)
            self.button(left,'Open QR folder',lambda:os.startfile(str(OUT)))
            self.button(left,'Sign out',self.login)
            right=tk.Frame(self.body,bg='white');right.pack(side='right',fill='both',expand=True,padx=(16,0))
            self.caption=self.label(right,'',10)
            self.qr=tk.Label(right,bg='white',fg='#075d55',font=('Segoe UI',14));self.qr.pack(expand=True)
            self.label(right,'Scan from Reception on your phone',11)
        self.customer=customer
        if records!=self.records or not records:
            old=self.records;self.records=records;self.keys=sorted(records)
            self.lst.delete(0,'end')
            for t in self.keys:self.lst.insert('end',records[t][0][:20]+'   '+t[-6:])
            if self.keys:
                newest=next((k for k in self.keys if k not in old),self.keys[0])
                self.lst.selection_set(self.keys.index(newest));self.display()
            else:
                self.photo=None;self.qr.config(image='',text='Waiting for a ready ticket…');self.caption.config(text='')
        self.status.set('Updated '+time.strftime('%H:%M:%S')+'   •   Auto-refresh every 15 seconds   •   Keep passes private')
        self.timer=self.root.after(15000,self.fetch)

if __name__=='__main__':
    window=tk.Tk()
    try:cfg=config()
    except Exception:
        window.withdraw();messagebox.showerror('RepairFlow','Copy PickupDesk into your project next to app. Check app/google-services.json.');window.destroy()
    else:
        Desk(window,cfg);window.mainloop()
