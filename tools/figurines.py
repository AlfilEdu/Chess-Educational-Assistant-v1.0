"""Geometric pieces designed for Alfil. Transparent 100×100 drawings and diagram variations."""
from pathlib import Path
base=Path(__file__).resolve().parents[1]/'third_party'/'pieces'
for style in ['alfil','copa','cima','torneo','taller']:
 folder=base/style
 folder.mkdir(parents=True,exist_ok=True)
 for side in 'wb':
    white=side=='w'
    fancy=style=='alfil'
    edge='#17201f' if fancy else '#161616'
    front='#ffffff' if white else ('#384342' if fancy else '#424242')
    back=('#dce5df' if white else '#182120') if fancy else front
    accent='#152120' if white else '#d5e3da'
    sw=3.55 if fancy else 2.4
    def shape(d,color='url(#tone)',stroke=edge,strokeWidth=sw):
        return f'<path d="{d}" fill="{color}" stroke="{stroke}" stroke-width="{strokeWidth}" stroke-linecap="round" stroke-linejoin="round"/>'
    def line(d,w=2.3,col=accent):
        return shape(d,'none',col,w)
    def dot(x,y,r,col='url(#tone)',border=True):
        return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{col}" stroke="{edge if border else "none"}" stroke-width="{sw}"/>'
    ground=shape('M22 79 Q22 75 28 75 L72 75 Q78 75 78 79 L82 87 Q83 91 79 91 L21 91 Q17 91 18 87 Z')
    for piece in "PNBRQK":
        shapes=''
        if piece=='P':
            shapes=shape('M38 48 C25 37 33 19 49 19 C66 19 74 37 62 48 Q63 53 70 58 H59 Q60 69 72 76 Q76 79 76 89 H24 Q24 79 28 76 Q40 69 41 58 H30 Q37 53 38 48Z')
            if fancy:shapes+=line('M38 58H62 M33 77H67',2.6)
        if piece=='R':
            shapes=shape('M19 15 H32 V26 H42 V15 H58 V26 H68 V15 H81 V36 L70 46 L68 69 L78 78 V90 H22 V78 L32 69 L30 46 L19 36 Z')
            if fancy:shapes+=line('M23 36H77 M32 47H68 M33 69H67 M24 79H76',2.5)
        if piece=='N':
            shapes=shape('M23 90 V81 Q25 74 40 63 L54 46 Q43 45 36 52 L25 59 L14 54 L13 45 L27 26 L32 18 L41 17 L46 8 L52 16 Q82 18 84 55 L82 90 Z')
            shapes+=dot(34,32,3.25,accent,False)
            if fancy:shapes+=line('M58 25 Q77 33 74 67 M26 80H79 M21 50L23 48 M50 51L56 42',2.8)
        if piece=='B':
            shapes=dot(50,13,5.7)+shape('M49 17Q21 38 28 55L34 68L24 79H76L66 68C79 53 73 39 66 32L54 48L49 44L61 26Z')+ground
            if fancy:shapes+=line('M34 65H66 M37 57H63 M50 51V62',2.55)
        if piece=='K':
            shapes=shape('M46 9H54V16H62V24H54V35H46V24H38V16H46Z')
            shapes+=shape('M31 77L17 49 Q14 40 23 36 Q36 29 50 30 Q64 29 77 36 Q86 40 83 49 L69 77 Z')+ground
            if fancy:shapes+=line('M33 67H67 M50 62V34 M38 61 Q27 51 28 45 Q32 40 39 44 L46 51 M62 61 Q73 51 72 45 Q68 40 61 44 L54 51',2.55)
        if piece=='Q':
            if style=='alfil':
                shapes=shape('M29 78L15 33L36 48L50 21L64 48L85 33L71 78Z')
                shapes+=dot(15,30,6.2)+dot(85,30,6.2)+dot(50,16,6.7)+line('M28 65H72 M31 72H69',2.6)+ground
            if style=='copa':
                shapes=shape('M16 42L33 24L50 36L67 24L84 42L72 77H28Z')+dot(33,23,5)+dot(67,23,5)+ground
            if style=='cima':
                shapes=shape('M28 78L14 35Q20 27 28 38Q36 23 49 21Q66 23 72 38Q80 27 86 35L72 78Z')+dot(50,17,6)+ground
            if style=='torneo':
                shapes=shape('M27 76L12 30L30 43L32 22L44 33L50 15L56 33L68 22L70 43L88 30L73 76Z')+dot(50,15,6)+ground
            if style=='taller':
                shapes=shape('M20 38 Q26 42 33 32 Q50 19 67 32 Q74 42 80 38 L69 75 H31 Z')+dot(50,20,6)+ground
        if not fancy and style in ['taller','cima'] and piece in 'QK':
            shapes=shapes.replace('M22 79 Q22 75 28 75 L72 75 Q78 75 78 79 L82 87 Q83 91 79 91 L21 91 Q17 91 18 87 Z','M25 74H75Q83 74 83 83V88H17V83Q17 74 25 74')
        content=f'<svg xmlns="http://www.w3.org/2000/svg" width="100" height="100" viewBox="0 0 100 100"><defs><linearGradient id="tone" x1="0%" y1="0%" x2="62%" y2="100%"><stop stop-color="{front}" offset="30%"/><stop stop-color="{back}" offset="100%"/></linearGradient></defs>{shapes}</svg>'
        (folder/(side+piece+'.svg')).write_text(content)
