from pathlib import Path
import sys,ctypes as ct
import numpy as np, cv2, time
here=Path(__file__).resolve().parent
model=np.fromfile(here.parent/'app/src/main/assets/vision.bin',np.float32)
lib=ct.CDLL(str(here.parent/'build/checks/vision.so'))
lib.vision.argtypes=[ct.c_void_p,ct.c_int,ct.c_int,ct.c_void_p,ct.c_void_p,ct.c_int,ct.c_int,ct.c_int]
order='_PNBRQKpnbrqk'
def read(pic,region=(0,0,0)):
 argb=cv2.cvtColor(pic,cv2.COLOR_BGR2BGRA);h,w=argb.shape[:2];out=np.zeros(4+64*272,np.float32)
 ok=lib.vision(argb.ctypes.data,w,h,model.ctypes.data,out.ctypes.data,*region)
 if not ok:return None,None
 return out[:4].astype(int),out[4:].reshape(64,-1)
if __name__=='__main__':
 for item in sys.argv[1:]:
    t=time.time()
    box,data=read(cv2.imread(item))
    if box is None:print(Path(item).name,'-');continue
    labels=data[:,:13].argmax(1)
    conf=np.sort(data[:,:13],axis=1)
    print(Path(item).name,box[:3],int((time.time()-t)*1e3),'ms',"/".join(''.join(order[i] for i in labels[j:j+8]) for j in range(0,64,8)),'low confidence',sum(conf[:,-1]-conf[:,-2]<1.6))
