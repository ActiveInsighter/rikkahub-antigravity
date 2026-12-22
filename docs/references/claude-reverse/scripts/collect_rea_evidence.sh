#!/usr/bin/env bash
# Sequential REA evidence collection for key navigation/tab/animation methods & classes.
ROOT=/home/dev/Documents/Project/claude-reverse
APK="$ROOT/apk/claude.apk"
REA="$ROOT/analysis/rea.sh"
OUT="$ROOT/evidence"
mkdir -p "$OUT"
run() {
  name="$1"; shift
  if [ -s "$OUT/$name.json" ]; then echo "skip $name"; return; fi
  echo "== $(date +%T) $name" >> "$OUT/collect.log"
  "$REA" "$@" --format json > "$OUT/$name.stdout.json" 2> "$OUT/$name.stderr.log"
  # canonical evidence bundle is written to --evidence_output; stdout is same record
  echo "$name exit=$? size=$(stat -c%s "$OUT/$name.stdout.json" 2>/dev/null)" >> "$OUT/collect.log"
}
run cls_d48_bb3 inspect-android-class "$APK" d48.bb3 --detail summary --view methods --evidence_output "$OUT/cls_d48_bb3.bundle.json"
run cls_d48_bb2 inspect-android-class "$APK" d48.bb2 --detail summary --view methods --evidence_output "$OUT/cls_d48_bb2.bundle.json"
run cls_f88_l inspect-android-class "$APK" f88.l --detail summary --view methods --evidence_output "$OUT/cls_f88_l.bundle.json"
run cls_f88_k inspect-android-class "$APK" f88.k --detail summary --view methods --evidence_output "$OUT/cls_f88_k.bundle.json"
run cls_k80_j inspect-android-class "$APK" k80.j --detail summary --view methods --evidence_output "$OUT/cls_k80_j.bundle.json"
run cls_k80_p inspect-android-class "$APK" k80.p --detail summary --view methods --evidence_output "$OUT/cls_k80_p.bundle.json"
run cls_k41_ck inspect-android-class "$APK" k41.ck --detail summary --view methods --evidence_output "$OUT/cls_k41_ck.bundle.json"
run m_n30_b2_X inspect-android-method "$APK" n30.b2 X --overload-index 0 --detail complete --evidence_output "$OUT/m_n30_b2_X.bundle.json"
run m_k02_j_C inspect-android-method "$APK" k02.j C --overload-index 0 --detail complete --evidence_output "$OUT/m_k02_j_C.bundle.json"
run m_d48_j0_J inspect-android-method "$APK" d48.j0 J --overload-index 0 --detail complete --evidence_output "$OUT/m_d48_j0_J.bundle.json"
run m_d48_bb8_B inspect-android-method "$APK" d48.bb8 B --overload-index 0 --detail complete --evidence_output "$OUT/m_d48_bb8_B.bundle.json"
run m_d48_b63_B inspect-android-method "$APK" d48.b63 B --overload-index 0 --detail complete --evidence_output "$OUT/m_d48_b63_B.bundle.json"
run m_d48_b94_C inspect-android-method "$APK" d48.b94 C --overload-index 0 --detail complete --evidence_output "$OUT/m_d48_b94_C.bundle.json"
run m_k80_j_F inspect-android-method "$APK" k80.j F --overload-index 0 --detail complete --evidence_output "$OUT/m_k80_j_F.bundle.json"
run m_k80_p_C inspect-android-method "$APK" k80.p C --overload-index 0 --detail complete --evidence_output "$OUT/m_k80_p_C.bundle.json"
run m_f88_f_B inspect-android-method "$APK" f88.f B --overload-index 0 --detail complete --evidence_output "$OUT/m_f88_f_B.bundle.json"
run m_k78_r_G inspect-android-method "$APK" k78.r G --overload-index 0 --detail complete --evidence_output "$OUT/m_k78_r_G.bundle.json"
run m_d48_rc_invoke inspect-android-method "$APK" d48.rc invoke --overload-index 0 --detail complete --evidence_output "$OUT/m_d48_rc_invoke.bundle.json"
run m_d93_bf4_invoke inspect-android-method "$APK" d93.bf4 invoke --overload-index 0 --detail complete --evidence_output "$OUT/m_d93_bf4_invoke.bundle.json"
run m_k41_b5_F inspect-android-method "$APK" k41.b5 F --overload-index 0 --detail complete --evidence_output "$OUT/m_k41_b5_F.bundle.json"
echo "DONE $(date +%T)" >> "$OUT/collect.log"
