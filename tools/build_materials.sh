#!/bin/sh
# Compiles the HD-2D table's Filament materials (app/src/main/materials/*.mat) into app/src/main/assets/materials/*.filamat.
# matc must come from the same Filament release as the app's filament-android dependency (1.75.1), from
#   https://github.com/google/filament/releases/download/v1.75.1/filament-v1.75.1-linux.tgz   (filament/bin/matc)
# Usage: tools/build_materials.sh /path/to/matc
set -e
MATC="${1:?usage: tools/build_materials.sh /path/to/matc}"
cd "$(dirname "$0")/.."
mkdir -p app/src/main/assets/materials
for f in app/src/main/materials/*.mat; do
  n=$(basename "$f" .mat)
  "$MATC" -p mobile -a opengl -o "app/src/main/assets/materials/$n.filamat" "$f"
  echo "built $n.filamat"
done
