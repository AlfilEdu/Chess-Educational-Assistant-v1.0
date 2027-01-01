#!/usr/bin/env bash
# Requires JDK 17. Use --reference to compare legal moves with python-chess.
set -euo pipefail
cd "$(dirname "$0")/.."
src=app/src/main/java/dev/alfil
dst=build/checks
mkdir -p "$dst"
javac -encoding UTF-8 -d "$dst" "$src/Position.java" "$src/Game.java" tests/RulesTest.java tests/GamesTest.java
args=()
if [[ "$*" = *--reference* ]]; then
  python3 tests/reference.py > "$dst/positions.tsv"
  args=("$dst/positions.tsv")
  shift
fi
java -Xmx384m -cp "$dst" dev.alfil.RulesTest "${args[@]}"
java -Xmx384m -cp "$dst" dev.alfil.GamesTest "$@"
echo "1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2  app/src/main/assets/nn-1a298aa575a0.nnue" | sha256sum -c -
