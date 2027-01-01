"""Entrena el clasificador de casillas con diagramas sintéticos. No usa capturas privadas."""
from pathlib import Path
import numpy as np
import cv2, cairosvg, random, math, time
import torch
import torch.nn as nn
import torch.nn.functional as F

root=Path(__file__).resolve().parents[1]
out=root/'app/src/main/assets'
random.seed(15)
np.random.seed(15)
torch.manual_seed(91)
torch.set_num_threads(4)
cv2.setNumThreads(1)
sets=['cburnett','merida','chessnut','mpchess','spatial','celtic','fantasy','rhosgfx','firi','alfil','copa','cima','torneo','taller']
order='PNBRQKpnbrqk'
def pieces():
    result=[]
    for style in sets:
        styledata=[]
        for p in order:
            name=('w' if p.isupper() else 'b')+p.upper()
            data=cairosvg.svg2png(url=str(root/'third_party/pieces'/style/(name+'.svg')),output_width=144,output_height=144)
            if style in ('merida','chessnut','cburnett','mpchess','alfil'):
                target=out/'pieces'/style
                target.mkdir(parents=True,exist_ok=True)
                (target/(name+'.png')).write_bytes(data)
            rgba=cv2.imdecode(np.frombuffer(data,np.uint8),-1)
            l=cv2.cvtColor(rgba[:,:,:3],cv2.COLOR_BGR2GRAY).astype('float32')/255
            a=rgba[:,:,3].astype('float32')/255
            styledata.append(np.stack([l*a,a],-1))
        result.append(styledata)
    return result

def generate(data,N):
    # Features: luminancia y distancia al fondo. El fondo se estima en los bordes.
    from random import uniform as rnd, random as prob, randrange as integer
    rng=np.random.default_rng(9)
    labels=rng.integers(-1,13,N).clip(0,12)
    X=np.empty((N,2,32,32),np.float32)
    for i,cl in enumerate(labels):
        style=random.choice([0,0,1,1,2,2,3,3,4,5,6,7,8,9,9,10,11,12,13])
        bg=rnd(55,249)
        img=np.full((32,32),bg,np.float32)
        if cl:
            pic=data[style][cl-1]
            # Variaciones de grosor, escala, contraste, brillo y registro
            sc=rnd(.82,1.12) if prob()<.8 else rnd(.70,1.19)
            sx=sc*rnd(.91,1.085)*32/144
            sy=sc*rnd(.92,1.08)*32/144
            tx=15.5-sx*71.5+rnd(-1.2,1.2)
            ty=15.5-sy*71.5+rnd(-1.2,1.2)
            pic=cv2.warpAffine(pic,np.array([[sx,0,tx],[0,sy,ty]],np.float32),(32,32))
            l,a=pic[:,:,0],pic[:,:,1]
            if prob()<.18:
                kernel=cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(3,3))
                l=cv2.erode(l,kernel) if prob()<.5 else np.minimum(a,cv2.dilate(l,kernel))
            dark,light=rnd(0,74),rnd(193,255)
            if prob()<.35:
                img-=rng.uniform(0,55)*np.roll(a,1,axis=0)
            img=img*(1-a)+a*dark+l*(light-dark)
            if prob()<.25: img=np.ascontiguousarray(img[:,::-1])
        elif prob()<.25:
            cv2.circle(img,(16,16),integer(2,6),bg+rnd(-60,42),-1)
        if prob()<.38:
            x,y=random.choice([(0,6),(27,31),(0,31),(26,6)])
            cv2.putText(img,random.choice('abcdefgh12345678'),(x,y),cv2.FONT_HERSHEY_SIMPLEX,.215,rnd(52,235),1)
        if prob()<.18:
            cv2.line(img,(integer(0,32),0),(integer(0,32),31),bg+rnd(-20,20),1)
        if prob()<.45:
            img=cv2.GaussianBlur(img,(5,5),rnd(.2,.83))
        img=np.clip(img+rng.normal(0,rnd(0,3),img.shape),0,255)
        X[i,0]=img/127.5-1
        X[i,1]=np.abs(img-bg-rnd(-3,3))/127.5
    return torch.from_numpy(X),torch.from_numpy(labels)

def create():
    layers=[]
    for a,b in [(2,12),(12,20),(20,32)]:
        layers += [nn.Conv2d(a,b,3,padding=1),nn.ReLU(),nn.MaxPool2d(2)]
    layers += [nn.Flatten(),nn.Linear(512,80),nn.ReLU(),nn.Dropout(.18),nn.Linear(80,13)]
    return nn.Sequential(*layers)
def export(model):
    with open(out/'vision.bin','wb') as f:
        for layer in model:
            if isinstance(layer,(nn.Conv2d,nn.Linear)):
                w=layer.weight.detach().numpy()
                if w.ndim==4: w=w.transpose(2,3,1,0)
                w.astype('<f4').tofile(f)
                layer.bias.detach().numpy().astype('<f4').tofile(f)

if __name__=='__main__':
    t=time.time()
    data=pieces()
    net=create().to(memory_format=torch.channels_last)
    train,y=generate(data,72000)
    print('data',train.shape,time.time()-t, flush=True)
    train=train.contiguous(memory_format=torch.channels_last)
    opt=torch.optim.AdamW(net.parameters(),lr=.002,weight_decay=.008)
    sched=torch.optim.lr_scheduler.CosineAnnealingLR(opt,T_max=24,eta_min=.00008)
    for epoch in range(24):
        net.train()
        ok=0
        for idx in torch.randperm(68000).split(192):
            logits=net(train[idx])
            loss=F.cross_entropy(logits,y[idx],label_smoothing=.007)
            opt.zero_grad()
            loss.backward()
            opt.step()
            ok += (logits.argmax(-1)==y[idx]).sum().item()
        net.eval()
        with torch.no_grad():
            guesses=torch.cat([net(batch).argmax(-1) for batch in train[68000:].split(256)])
            correct=(guesses==y[68000:]).float().mean().item()
        sched.step()
        print('epoch',epoch+1,'train',ok/68000,'val',correct,'elapsed',int(time.time()-t),flush=True)
        export(net)
