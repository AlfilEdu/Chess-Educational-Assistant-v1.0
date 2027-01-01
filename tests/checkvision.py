from diagrams import *
import random, collections
random.seed(43)
base=here.parent/'app/src/main/assets'
positions=[l.split('\t')[2] for l in open(base/'retos.tsv')]
styles=sorted(p.name for p in (base/'pieces').iterdir() if p.is_dir())
failures=collections.Counter();err=collections.Counter();bad=[]
loops=int(sys.argv[1]) if len(sys.argv)>1 else 100
for i in range(loops):
 w=random.randint(315,1000);h=random.randint(w,w*5//2)
 n=random.randint(int(w*.65),w);x=(w-n)//2;y=random.randint(0,h-n)
 style=styles[i%len(styles)];theme=random.randrange(5)
 pic,truth=fixture(random.choice(positions),n,style,w,h,(x,y),i%2,theme,random.sample(range(64),2))
 if i%2:pic=cv2.imdecode(cv2.imencode('.jpg',pic,[cv2.IMWRITE_JPEG_QUALITY,81])[1],cv2.IMREAD_COLOR)
 box,data=read(pic)
 if box is None or sum(abs(box[:3]-np.array([x,y,n])))>6:
  failures['locate']+=1; bad.append((x,y,n,'expected',box[:3] if box is not None else 'not found'));continue
 guess=''.join(order[j] for j in data[:,:13].argmax(1))
 if guess!=truth:failures[style]+=1
 for j,(t,g) in enumerate(zip(truth,guess)):
    if t!=g:err[(style,t,g)]+=1
print('Boards',loops,'Failures',failures,'Pieces',sum(err.values()),err.most_common(18),'bad grid',bad[:6])

if failures:raise AssertionError('Incorrect board detections')
