from classifier import *
import chess
def fixture(fen=chess.STARTING_FEN,n=648,pieces="merida",width=720,height=1500,offset=(36,318),flip=False,theme=0,highlight=[]):
    b=chess.Board(fen)
    pic=np.zeros((height,width,3),np.uint8)
    pic[:]=[54,52,51]
    labels=[]
    root=here.parent/'app/src/main/assets/pieces'/pieces
    colors=[[(221,228,239),(139,126,102)],[(205,223,243),(92,141,183)],[(209,210,210),(131,130,130)],[(208,234,240),(107,165,144)],[(255,255,255),(64,64,64)]][theme]
    for i in range(64):
        sq=63-((i^56)) if flip else (i^56)
        x=i%8; y=i//8
        px=offset[0]+round(n*x/8);py=offset[1]+round(n*y/8)
        w=offset[0]+round(n*(x+1)/8)-px;h=offset[1]+round(n*(y+1)/8)-py
        bg=pic[py:py+h,px:px+w]
        bg[:]=colors[(x+y)%2] if i not in highlight else (124,214,230)
        t=b.piece_at(sq)
        labels.append(t.symbol() if t else '_')
        if not t:continue
        icon=cv2.imread(str(root/(('w' if t.color else 'b')+t.symbol().upper()+'.png')),-1)
        icon=cv2.resize(icon,(w,h),interpolation=cv2.INTER_AREA)
        alpha=icon[:,:,3:4]/255
        bg[:]=(1-alpha)*bg+alpha*icon[:,:,:3]
    return pic,''.join(labels)
if __name__=='__main__':
 for style in sorted((here.parent/'app/src/main/assets/pieces').iterdir()):
  for theme in range(5):
    pic,truth=fixture(pieces=style.name,theme=theme)
    box,data=read(pic)
    if box is None:print('Missing',style.name,theme);continue
    guesses=''.join([order[i] for i in data[:,:13].argmax(1)])
    delta=sum(g!=t for g,t in zip(guesses,truth))
    print(style.name,theme,box[:3],delta,guesses if delta else '')
