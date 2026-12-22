#!/usr/bin/env bash
# Scores the app on real public data prepared by eval/real/prepare.py. Reports only, no gate.
#
#   python3 eval/real/prepare.py --raw eval/out/real-raw --out eval/out/real
#   eval/real/run.sh text                              # categories, recurring payments, forecasts
#   eval/real/run.sh receipts                          # receipts through the Tesseract fallback
#   ML_SERVICE_URL=... ML_SERVICE_TOKEN=... eval/real/run.sh ml-service   # receipts through ml-service
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
IMAGE="flowsight-eval:$(sha256sum "$ROOT/eval/Dockerfile" | cut -c1-12)"
D=/work/eval/out/real
in_image() {
  docker run --rm --network host -u "$(id -u):$(id -g)" -e HOME=/tmp -e GROQ_API_KEY= -e ML_SERVICE_TOKEN \
    -v "$ROOT":/work -v "${EVAL_M2:-$HOME/.m2}":/m2 -w "$1" "$IMAGE" "${@:2}"
}
backend() { in_image /work/backend mvn -q -B -Dmaven.repo.local=/m2/repository test -Dsurefire.failIfNoSpecifiedTests=false "$@"; }
# --update-baseline writes to out/, which is ignored by git: it only makes score.py report without comparing
score() { in_image /work/eval python3 score.py "$1" --suite "$2" --pred "out/real/$3" "${@:4}" --baseline "out/real/base-$2.json" --update-baseline; }

receipts() { # suite, extra maven args
  backend -Dtest=ReceiptEvalTest -Deval.threads="${EVAL_THREADS:-4}" -Deval.input=$D/receipts-truth.jsonl \
    -Deval.output=$D/pred-$1.jsonl "${@:2}"
  score receipts "$1" "pred-$1.jsonl" --truth out/real/receipts-truth.jsonl
}
case "${1:-}" in
  receipts) receipts ocr-tesseract; exit ;;
  ml-service) receipts ocr-ml-service -Deval.mlServiceUrl="${ML_SERVICE_URL:?}"; exit ;;
  text) ;;
  *) echo "usage: run.sh text|receipts|ml-service" >&2; exit 64 ;;
esac

backend -Dtest=TextEvalTest,RecurringEvalTest#writesRulePredictions,ForecastEvalTest \
  -Deval.categorization.input=$D/categorization.csv -Deval.categorization.output=$D/pred-rules.jsonl \
  -Deval.categorization.modelInput=$D/categorizer-input.jsonl \
  -Deval.recurring.input=$D/recurring.jsonl -Deval.recurring.rulesOutput=$D/pred-recurring-rules.jsonl \
  -Deval.recurring.modelInput=$D/scorer-input.jsonl \
  -Deval.forecast.input=$D/forecast.jsonl -Deval.forecast.outputDir=$D
in_image /work/eval python3 categorization/predict_model.py --artifact /work/ml-service/app/categorizer/artifact \
  --input out/real/categorizer-input.jsonl --out out/real/pred-model.jsonl
in_image /work/eval python3 recurring/predict_model.py --artifact /work/ml-service/app/recurring_scorer/artifact \
  --input out/real/scorer-input.jsonl --out out/real/scorer-output.jsonl
backend -Dtest=RecurringEvalTest#writesModelPredictions -Deval.recurring.input=$D/recurring.jsonl \
  -Deval.recurring.modelPred=$D/scorer-output.jsonl -Deval.recurring.modelOutput=$D/pred-recurring-model.jsonl

score categorization categorization-rules pred-rules.jsonl --cases out/real/categorization.csv
score categorization categorization pred-model.jsonl --cases out/real/categorization.csv
score recurring recurring-rules pred-recurring-rules.jsonl --cases out/real/recurring.jsonl
score recurring recurring-model pred-recurring-model.jsonl --cases out/real/recurring.jsonl
for s in forecast-current forecast budget-pace-current budget-pace; do
  score forecast $s pred-$s.jsonl --histories out/real/forecast.jsonl
done
