#!/bin/bash
# اختبار قتل حقيقي: بيفتح محل، بيسجّل فواتير في لوب، بنقتله بـ kill -9 وسط الشغل،
# وبعدها بنفتح الملف تاني ونتأكد إنه سليم وإن الفواتير اللي اتسجلت موجودة.
# الاستخدام: bash scripts/killtest/run.sh [عدد القتلات] [مجلد مؤقت]
set -u
N=${1:-3}
BASE=${2:-/tmp/odyssey-killtest}
CP=${CP:-build/classes/kotlin/main:$(ls build/libs/*.jar 2>/dev/null | tr '\n' ':')}
KTJAR=$(ls ~/.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-compiler-embeddable/*/*/kotlin-compiler-embeddable-*.jar 2>/dev/null | tail -1)
OUT=$BASE/classes
rm -rf "$OUT"; mkdir -p "$OUT"
if [ -n "$KTJAR" ]; then
  java -cp "$KTJAR" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 \
    -classpath "$CP" -d "$OUT" "$(dirname "$0")/KillWriter.kt" "$(dirname "$0")/KillCheck.kt" || exit 1
else
  echo "محتاج kotlin-compiler-embeddable في كاش gradle عشان يبني ملفات الاختبار" >&2; exit 1
fi
fail=0
for i in $(seq 1 "$N"); do
  D=$BASE/shop-$i; rm -rf "$D"; mkdir -p "$D"
  java -Xmx800m -cp "$OUT:$CP" KillWriterKt "$D" > "$BASE/w$i.log" 2>&1 &
  pid=$!
  sleep $((i+2))
  kill -9 $pid 2>/dev/null; wait $pid 2>/dev/null
  wrote=$(grep -c '^wrote' "$BASE/w$i.log")
  echo "== قتلة $i: اتكتب في اللوج $wrote فاتورة"
  java -Xmx800m -cp "$OUT:$CP" KillCheckKt "$D" | tee "$BASE/c$i.txt"
  got=$(sed -n 's/^invoices=\([0-9]*\).*/\1/p' "$BASE/c$i.txt")
  bad=$(sed -n 's/^loadFailed=\([a-z]*\).*/\1/p' "$BASE/c$i.txt")
  if [ "$bad" != "false" ]; then echo "فشل: المحل مفتحش بعد القتل"; fail=1; fi
  if [ "$got" -lt "$wrote" ]; then echo "فشل: ناقص $((wrote-got)) فاتورة"; fail=1; fi
done
[ "$fail" = 0 ] && echo "النتيجة: الملف سليم بعد كل قتلة، ومفيش فاتورة ضاعت" || echo "النتيجة: فيه فشل"
exit $fail
