"""Run with python-chess installed. Source: official lichess puzzle CSV and chess-openings a.tsv through e.tsv, both CC0."""
import csv,random,re,sys,chess
from pathlib import Path
src=Path(sys.argv[1]); out=Path(__file__).resolve().parents[1]/'app/src/main/assets'
random.seed(9015)
def translate(raw):
    names={
     'Ruy Lopez':'Apertura española','Italian Game':'Apertura italiana','English Opening':'Apertura inglesa',
     "King's Indian Defense":'Defensa india de rey',"King's Indian Attack":'Ataque indio de rey',
     "Queen's Indian Defense":'Defensa india de dama',"Queen's Pawn Game":'Peón de dama',"King's Pawn Game":'Peón de rey',
     'Dutch Defense':'Defensa holandesa','Scotch Game':'Apertura escocesa','French Defense':'Defensa francesa',
     'Sicilian Defense':'Defensa siciliana','Nimzo-Indian Defense':'Defensa nimzoindia','Bogo-Indian Defense':'Defensa bogoindia',
     'Four Knights Game':'Apertura de los cuatro caballos','Three Knights Game':'Apertura de los tres caballos',
     "Petrov's Defense":'Defensa Petrov','Scandinavian Defense':'Defensa escandinava','Philidor Defense':'Defensa Philidor',
     "Bishop's Opening":'Apertura del alfil','Vienna Game':'Apertura vienesa','Modern Defense':'Defensa moderna',
     'Catalan Opening':'Apertura catalana','Polish Opening':'Apertura polaca','Hungarian Opening':'Apertura húngara',
     'Old Indian Defense':'Defensa india antigua','Slav Defense':'Defensa eslava','Semi-Slav Defense':'Defensa semieslava',
     'Indian Defense':'Defensa india','London System':'Sistema Londres','Center Game':'Apertura del centro',
     'Latvian Gambit':'Gambito letón','Danish Gambit':'Gambito danés','Vienna Gambit':'Gambito vienés',
     "King's Pawn Opening":'Apertura de peón de rey',"Queen's Pawn Opening":'Apertura de peón de dama',
     'Two Knights Defense':'Defensa de los dos caballos','Exchange Variation':'Variante del cambio',
     'Classical Variation':'Variante clásica','Advance Variation':'Variante del avance',
     'Closed Variation':'Variante cerrada','Open Variation':'Variante abierta','Classical Defense':'Defensa clásica',
     'English Attack':'Ataque inglés','King\'s Gambit':'Gambito de rey','Queen\'s Gambit':'Gambito de dama'
    }
    def element(s):
        for en,es in names.items():
            if s==en:return es
            if s.startswith(en+' '):
                s=es+s[len(en):]
                break
        for w,t in [('Opening','Apertura'),('Defense','Defensa'),('Gambit','Gambito'),('Attack','Ataque'),('Variation','Variante'),('System','Sistema')]:
            if s.endswith(' '+w):s=t+' '+s[:-len(w)-1]
        return s.replace(' Accepted',' aceptado').replace(' Declined',' rehusado').replace('with ','con ')
    return ' · '.join(', '.join(element(s) for s in p.split(', ')) for p in raw.split(': '))

count=0
with open(out/'aperturas.tsv','w') as file:
    for v in 'abcde':
        for line in list(open(src/('open-'+v+'.tsv')))[1:]:
            eco,name,pgn=line.rstrip().split('\t')
            b=chess.Board()
            for t in pgn.split():
                if t.endswith('.'):continue
                b.push_san(t)
            print(b.epd(),eco,translate(name),' '.join(m.uci() for m in b.move_stack),sep='\t',file=file)
            count+=1
print('Openings',count)
groups=[[] for _ in range(8)]
for row in csv.DictReader(open(src/'retos.csv')):
    if not row.get('Themes'):continue
    ts=row['Themes'].split(); rating=int(row['Rating']);moves=row['Moves'].split()
    if int(row['Popularity'])<86 or int(row['NbPlays'])<70 or not 2<=len(moves)<=10 or len(moves)%2:continue
    if 'mateIn1' in ts:stage=0
    elif 'mateIn2' in ts:stage=1
    elif 'mateIn3' in ts:stage=2
    elif 'mate' in ts:continue
    elif rating<1100:stage=3
    elif rating<1450:stage=4
    elif rating<1800:stage=5
    elif rating<2150:stage=6
    else:stage=7
    groups[stage].append((row['PuzzleId'],row['FEN'],moves,rating,row['Themes']))
with open(out/'retos.tsv','w') as file:
    for k,group in enumerate(groups):
        print('Group',k,'available',len(group))
        for pid,fen,moves,rating,tags in random.sample(group,min(500,len(group))):
            b=chess.Board(fen)
            b.push_uci(moves[0])
            initial=b.fen(en_passant='fen')
            for m in moves[1:]:b.push_uci(m)
            if k<3:assert b.is_checkmate()
            print(k,pid,initial,' '.join(moves[1:]),rating,tags,sep='\t',file=file)
