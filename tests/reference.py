import chess,random
random.seed(129)
for game in range(40):
    p=chess.Board()
    for turn in range(180):
        moves=list(p.legal_moves)
        print(p.fen(en_passant='fen')+'\t'+' '.join(m.uci()+':'+p.san(m) for m in moves))
        if not moves:break
        p.push(random.choice(moves))
