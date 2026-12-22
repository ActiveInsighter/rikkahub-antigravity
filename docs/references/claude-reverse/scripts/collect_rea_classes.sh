#!/usr/bin/env bash
ROOT=/home/dev/Documents/Project/claude-reverse
APK="$ROOT/apk/claude.apk"
REA="$ROOT/analysis/rea.sh"
OUT="$ROOT/evidence"
mkdir -p "$OUT"
for cls in d48.bb3 d48.bb2 f88.l f88.k k80.j k80.p k41.ck k41.d8 d48.b94 k89.f f88.f; do
  name="cls_${cls//./_}"
  if [ -s "$OUT/$name.bundle.json" ]; then echo "skip $name" >> "$OUT/collect_classes.log"; continue; fi
  echo "== $(date +%T) $name" >> "$OUT/collect_classes.log"
  "$REA" inspect-android-class "$APK" "$cls" --detail complete --evidence_output "$OUT/$name.bundle.json" --format json > "$OUT/$name.stdout.json" 2> "$OUT/$name.stderr.log"
  echo "$name exit=$? bundle=$(stat -c%s "$OUT/$name.bundle.json" 2>/dev/null)" >> "$OUT/collect_classes.log"
done
echo "DONE $(date +%T)" >> "$OUT/collect_classes.log"
