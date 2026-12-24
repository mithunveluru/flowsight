# Eval harness

Measures the receipt OCR path, transaction categorization and merchant normalization with
the real backend code, and fails when a change makes any of them worse than the stored
baseline.

## Run

```
eval/run.sh                    # offline: scorer tests, Tesseract OCR, categorization, merchants, recurring
eval/run.sh --update-baseline  # same, then rewrite eval/baselines/*.json from this run
```

Requires Docker only. Everything runs in the image built from `eval/Dockerfile` (base image
pinned by digest, apt packages pinned to an Ubuntu archive snapshot), so local and CI numbers
are identical. Maven dependencies are cached in `~/.m2` (override with `EVAL_M2`). A run takes
about 1.5 minutes on 8 cores; outputs land in `eval/out/` (ignored by git).

Exit status is non-zero when a metric regresses, when the generated receipts no longer match
`eval/receipts/truth.jsonl`, or when a baseline is missing.

The other modes call a running service and score synthetic receipts only:

```
RECEIPT_OCR_URL=http://127.0.0.1:8001 GROQ_API_KEY=... eval/run.sh --mode llm
ML_SERVICE_URL=http://127.0.0.1:8002 ML_SERVICE_TOKEN=... eval/run.sh --mode ml-service
```

`llm` calls the receipt-ocr vision service exactly as the backend does (its answer is
cross-checked by the Tesseract pipeline). `EVAL_DELAY_MS` (default 2000) spaces out requests
for the provider's rate limit. `ml-service` calls the `ocr` capability (start ml-service with
`ML_OCR_ENABLED=true`).

## What is measured

| Suite | Code under test | Data |
|---|---|---|
| `ocr-tesseract`, `ocr-llm`, `ocr-ml-service` | `CurrentReceiptPipeline`: `ReceiptExtractionService` as `ReceiptService` calls it, without the database (ml-service OCR, else receipt-ocr cross-checked by Tesseract, else the multi-pass `TesseractReceiptPipeline`) | 200 synthetic receipts from `receipts/generate.py`, plus private real receipts if present |
| `categorization` | the ml-service categorizer artifact (`ml-service/app/categorizer/artifact`, numpy only) on the items the backend sends it: normalized description and resolved merchant, no direction | `categorization/cases.csv` (476 rows, India / KSA / UAE / US) |
| `categorization-rules` | `CategorizationService.categorize` (the fallback) with the inputs `TransactionIngestionPipeline.processCsvRow` gives it | same |
| `categorization-personal` | categorizer + `PersonalBlend`; each region is one user split in two halves by resolved merchant, the other half is their reviewed history, so no row sees its own merchant's label | same |
| `categorization-personal-repeat` | as above, split by row id: the user has already corrected other rows of the same merchant | same |
| `merchants` | `MerchantNormalizationService.normalize`, `MerchantText.clean` and `MerchantResolver` (offline) | `merchants/cases.csv` (352 rows) |
| `recurring-rules` | `RecurringDetectionService.detect` and `LeakDetectionService.analyze` (the rules, the fallback) as of each user's date | `recurring/generate.py`: 120 synthetic users (30 each IN/US/AE/SA, 3-18 months, about 55k debits) |
| `recurring-model` | the ml-service recurring-scorer artifact (`ml-service/app/recurring_scorer/artifact`, numpy only, via `recurring/predict_model.py`) on the requests `RecurringDetectionService.scorerRequest` builds, mapped by `fromScores`, then `LeakDetectionService.analyzeWithModel` with each user's personal baseline | same |
| `forecast-current` | the trend forecast as `AnalyticsService` shipped it: mean of the last three trend points (current partial month included), per series | `forecast/generate.py`: 160 seeded synthetic users, rolling origins |
| `budget-pace-current` | the month-end projection as `BudgetService` shipped it: spend so far * days in month / days elapsed | same |
| `forecast` | `CashFlowForecaster`, the in-app forecast the backend serves when ml-service is off | same |
| `forecast-ml` | the ml-service `forecaster` model (`ml-service/app/forecaster/model.py`, loaded by path) | same |
| `budget-pace` | `BudgetPace`: spent so far plus the forecast's share of the month still ahead | same |

To score a new receipt pipeline, change `CurrentReceiptPipeline` only; the runner, data and
scorer stay the same.

Receipt metrics (fraction of receipts unless noted):

- `merchant_exact`: prediction equals the canonical merchant after case, punctuation and `&`
  folding.
- `merchant_fuzzy`: `difflib` similarity of at least 0.85 to the canonical or the printed name,
  after also dropping store numbers and legal words (Pvt, Ltd, LLC, ...).
- `total`: equal to the cent. `date`: same calendar date. `currency`: same ISO code.
- `line_item_f1`: micro F1 over items; a pair matches when names are at least 0.80 similar and
  the price equals the line amount or unit price.
- `ece`: expected calibration error of `confidence` against total correctness, 10 equal-width
  bins, with a reliability table. `n/a` when the pipeline returns no confidence.

Slices: currency, number format (`us` 1,234.50, `eu` 1.234,50, `indian` 1,23,456.00,
`arabic_indic` ١٬٢٣٤٫٥٠), perturbation (`clean`, `background`, `rotation`, `perspective`,
`blur`, `glare`, `crumple`, `low_contrast`) and trap (header above the merchant, merchant
names containing label words, Total Items / Tendered / Cash / Change lines, tip after total).
`clean`, `blur`, `glare`, `crumple` and `low_contrast` are cropped receipts; the other three
are photos with the table visible around the paper.

Categorization: accuracy, macro F1 over the labeled classes, ECE of the returned confidence.
The categorizer is trained on the corpus in `ml-service/app/categorizer/corpus.py` (synthetic
descriptors plus real business names);
this set is never used for training.
Merchants: `alias_exact` (canonical name correct), `alias_wrong` (an alias fired and named the
wrong merchant, lower is better), `fuzzy` (canonical name, or the grouping key when no alias
matched, at least 0.85 similar), `key_match` (raw and expected strings get the same grouping
key), `extract_exact` / `extract_fuzzy` for the descriptor cleaner `MerchantText.clean`, and
`resolved_exact` / `resolved_fuzzy` for the name `MerchantResolver` stores on a transaction
(built-in aliases, in-memory trigram matching, no user rules, ML or LLM steps).

Recurring and leaks: the histories are regenerated on every run and checked against
`recurring/cases.sha256`. Each merchant group has a truth record (recurring obligation or
not, period, parallel charges, the first charge after the as-of date, price step, habit).
A stored pattern is matched to the group that owns most of its key's transactions.
`group_*` count stored patterns against recurring groups with at least two charges;
`period_accuracy` and `next_within_3d` (next expected date within 3 days of the real next
charge) are over matched groups; `irregular_fp_rate` (lower is better) is the share of
frequent irregular merchants (food delivery, coffee, groceries, fuel, rides) stored as
recurring. Leaks: `creep_*` against price steps (2-4 payments after the step), `dup_*`
against one service billed on two accounts, `overlap_*` against the leak's own definition
applied to the truth (recurring subscriptions in the category that has the most of them),
`drain_*` against coffee habits with at least 8 visits in the 3-month window (that last
definition is a judgment, read it as indicative: the model path's personal baseline also
flags frequent food delivery, which this truth does not call a drain). The scorer is trained
only on its own corpus (`ml-service/app/recurring_scorer/corpus.py`), never on these users,
but both generators were written by the same hand, so expect real histories to score lower. Slices: region, history length (<= 6
months is short), recall per recurring kind and false-positive rate per negative kind. The
info table also has the share shown as detected (confidence >= 0.5), next-date MAE and,
where a pattern has one, the coverage and width of its next-date interval.
Forecasts: `ForecastEvalTest` replays each synthetic user's history. At every origin (one seeded
day per month, written by the generator) only transactions up to that day are visible; the
forecast for each of the next three calendar months is scored against what happened, for income,
spend, net and every spending category the user has had. The budget pace suites score the
projected month-end spend of the origin month (overall and per category). Users mix salaried,
freelance and gig income, rent/EMI/subscriptions, festival, summer and school-fee seasonality,
lifestyle drift and shocks (job loss, medical bills, bonuses, one-off purchases); a fifth of them
have under five months of history, so every user also contributes short-history origins.

- `wape`: sum of absolute errors over sum of actuals, for income, spend and categories.
- `mape`: mean absolute percentage error of the income and spend totals (months with a positive actual).
- `net_smae`: absolute error of net cash flow over the month's income plus spend.
- `cov80`, `cov95`: share of actuals inside the 80% / 95% prediction intervals; `cov80_gap` and
  `cov95_gap` are the distance to nominal (gated, lower is better). `n/a` without intervals.

The interval priors are calibrated by `ml-service/app/forecaster/calibrate.py` on histories from the
same generator with a different seed (`--users 400 --seed 7`), so coverage here is measured on
held-out synthetic users, not on real ones. `run.sh` also fails when the backend's copy of the
priors differs from ml-service's.

Slices: history at the origin (`history=0`, `1-3`, `4-11`, `12+` complete months), series kind,
horizon `h`, and user tags (`seasonal`, `shock`, `volatile`, `drift`).

## Regression gate

A run fails when an overall metric drops by more than the baseline's `tolerance.overall`
(0.01 for the deterministic suites, 0.05 for LLM modes), or when any slice loses more than
`tolerance.slice_items` cases (1; LLM modes do not gate slices) or, for the forecast suites,
more than `tolerance.slice` (0.01) on a gated slice metric. ECE and `alias_wrong` fail
when they rise. Real receipts are reported but never gated.

## Updating baselines

`--update-baseline` is the only way to change `eval/baselines/` or `eval/receipts/truth.jsonl`.
Use it when a change is meant to move the numbers, and commit the new files with that change.
The gate also refuses to compare against a baseline recorded on a different eval set.

## Private real receipts

Put images in `eval/fixtures/private/` (ignored by git, never commit them) with a JSON file of
the same name next to each:

```
eval/fixtures/private/lunch-0412.jpg
eval/fixtures/private/lunch-0412.json
{"merchant_canonical": "Ravi Restaurant", "merchant_raw": "RAVI RESTAURANT", "total": "48.50",
 "date": "2025-04-12", "currency": "AED",
 "items": [{"name": "Chicken Biryani", "qty": 1, "unit_price": "28.00", "amount": "28.00"}]}
```

Tesseract mode scores them as a separate `real` row. LLM modes never send them.

## Public real data

`eval/real/` scores the same code on real public data. It only reports; nothing is gated, and no
raw data is committed. `score.py` labels every non-private receipt row "synthetic"; here they are real.

| Data | Truth | Source |
|---|---|---|
| 361 scanned Malaysian receipts (SROIE test split, CC BY 4.0) | merchant, date, total | huggingface.co/datasets/jsdnrs/ICDAR2019-SROIE |
| Oklahoma state card transactions, August 2024 | category from the merchant code | data.ok.gov, "Purchase Card (PCard) Fiscal Year 2025" |
| District of Columbia card transactions (held out) | category from the merchant code | maps2.dcgis.dc.gov, DCGIS_DATA/Public_Service_WebMercator, layer 50 |
| Business names from Overture Maps places (CDLA-Permissive-2.0, Apache-2.0, CC0) | kind of place | docs.overturemaps.org |
| 4,500 anonymised Czech bank accounts (PKDD'99 "Berka") | standing orders, monthly fees, later months | github.com/jlacko/berka-dataset |

Save them as `sroie.parquet`, `pcard.csv`, `order.asc` and `trans.asc` in `eval/out/real-raw/`, then:

```
python3 eval/real/prepare.py --raw eval/out/real-raw --out eval/out/real --receipts 120   # needs pyarrow
eval/real/run.sh text        # categories, recurring payments, forecasts
eval/real/run.sh receipts    # Tesseract fallback
ML_SERVICE_URL=... ML_SERVICE_TOKEN=... eval/real/run.sh ml-service
```

Business names: `eval/real/places.py` fetches a city, builds the training file
`ml-service/app/categorizer/places.tsv.gz` and builds held-out cases. Training cities are Bengaluru,
Mumbai, Delhi, Dallas, Chicago, Denver, Atlanta, Dubai and Riyadh; the held-out ones are Hyderabad,
Seattle, Abu Dhabi and Jeddah.

What may be tuned on: Oklahoma cards, the first 120 receipts, and `forecast-train.jsonl`. DC cards, the
held-out cities, the other 240 receipts and `forecast.jsonl` are for scoring only. Do not read their
rows to improve a model; once someone has, they stop measuring anything.

Results on the held-out sets, December 2026 ("before" is `tfidf-lr-1` and the readers before this work):

| Held out | Measure | Before | After |
|---|---|---|---|
| 5,396 DC card merchants | right, of the categories shown | 0.362 of 100% | 0.794 of 34% |
| 4,785 business names in four other cities | right, of the categories shown | 0.541 of 100% | 0.912 of 61% |
| DC cards / business names | accuracy with every guess shown | 0.362 / 0.541 | 0.437 / 0.709 |
| DC cards / business names | calibration error | 0.200 / 0.120 | 0.122 / 0.025 |
| 240 receipts, ml-service reading alone | total, date | 0.492, 0.792 | 0.658, 0.812 |
| 240 receipts, ml-service reading alone | merchant, currency | 0.471, 0 | 0.542, 0.713 |

"Shown" means a confidence of 0.7 or more (`TransactionCategorizer.MIN_PROBABILITY`), chosen on the
Oklahoma cards as the lowest band where answers are more often right than wrong. The model is still
overconfident on card data: answers at 0.70 to 0.79 were right 0.57 of the time. The held-out sets
were scored for three candidate models; the choice between them used only Oklahoma and `cases.csv`,
and the last one is not the best of the three on DC. Its corpus gained phrases of kinds that
`cases.csv` also tests (Apple billing, wallet loads, bare names), so that score is not independent.
232 of the DC merchants share a name with a training place; without them the DC result is 0.785.

The same held-out data was also sent through the public API of a running backend and ml-service, December
2026 (one run, not gated):

- 5,396 DC card rows imported as CSV: 34% shown a category, 0.784 of those right.
- 60 bank accounts, moved forward 29 years so that today falls inside them: all 77 live standing orders
  found, 4 of 137 patterns were irregular payments, and the 80% range held 0.817 of the income and
  spending totals of the next three months. With under four months of history it held 0.556 (18 totals).
- 60 of the 240 receipts, read by ml-service alone: total 0.683, date 0.867, merchant 0.533, currency
  0.733. Totals accepted without asking were right 26 of 27 times.

Limits: card data is institutional spending and merchant codes are noisy labels; the bank data is
from the 1990s, has no merchant names, and only monthly payments; no set covers Indian receipts or UPI.

## Labeling rules (categorization)

Restaurants, cafes, food delivery: FOOD_DINING. Supermarkets and grocery delivery: GROCERIES.
Retail and marketplaces: SHOPPING. Fuel, rides, transit, tolls, parking: TRANSPORTATION.
Power, water, gas, telecom, internet, TV: UTILITIES. Media streaming, cinema, games, events:
ENTERTAINMENT. Pharmacies, clinics, labs: HEALTHCARE. Insurance, loans, card bills, BNPL,
investing, bank fees: FINANCE. Schools, courses, textbooks: EDUCATION. Flights, hotels,
intercity rail, booking sites: TRAVEL. Software, cloud, news and gym memberships:
SUBSCRIPTIONS. Salary, refunds, interest, cashback, dividends: INCOME. Person-to-person,
own-account and wallet transfers, remittances: TRANSFER. Cash withdrawals, government fees,
fines, donations, salons, postage: OTHER.

## Tests

`cd eval && python3 -m pytest tests` covers the generator and scorer; `run.sh` runs it inside
the image first.
