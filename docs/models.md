# Models

`ml-service` holds five small models. Each has an on/off flag and a rule-based fallback in the API, so the app works without the service.

| Capability | Flag | What it does | Fallback |
|---|---|---|---|
| `categorizer` | `ML_CATEGORIZER_ENABLED` | Transaction category, probability and alternatives (TF-IDF and logistic regression) | Keyword rules |
| `merchant-embeddings` | `ML_MERCHANT_EMBEDDINGS_ENABLED` | Nearest known merchant by character n-grams | Alias, trigram and cleanup steps |
| `recurring-scorer` | `ML_RECURRING_SCORER_ENABLED` | Which charges repeat, and when the next one is due (logistic regression) | Interval and variance rules |
| `forecaster` | `ML_FORECASTER_ENABLED` | Income, spending and category forecasts with intervals | The API's own forecaster |
| `ocr` | `ML_OCR_ENABLED` | Receipt reading: OpenCV cleanup, up to three Tesseract passes, arithmetic checks | Tesseract inside the API image |

## Trying a model safely

Turn the capability on in ml-service. In the API, set `ML_<NAME>_SHADOW=true` and leave `ML_<NAME>_ENABLED=false`. Users keep getting the rule-based answer, and what the model would have said is logged. Set `ENABLED=true` when you are satisfied.

## Rules the code follows

- A category below 70% confidence is not applied. The transaction stays uncategorized with the best guesses attached.
- A receipt amount must have been read by Tesseract. An amount seen only by a vision model is never returned as fact.
- Corrections affect only the person who made them. Turning personalization off stops their use.
- Identifiers are redacted before any text reaches an outside language model, and an answer is kept only if its numbers appear in the data it was given.
- UPI, IMPS and NEFT payee names are never sent to a language model, because they are often people.

## Measured accuracy

The figures come from the harness in [eval/](../eval/README.md). Most test data is synthetic and was written by the project's author, so read those results as upper bounds. No user data was scored.

**On public real data**

| Task | Data | Result |
|---|---|---|
| Receipt total | 240 scanned Malaysian receipts (SROIE) | 0.658 correct; of 107 accepted without asking, 102 were right |
| Receipt date | same | 0.812 correct |
| Receipt merchant | same | 0.542 correct |
| Receipt currency | same | 0.713 correct |
| Category | 5,396 card merchants not used in training | 0.79 of shown categories correct; shown for about a third |
| Category | 4,785 business names in other cities | 0.91 of shown categories correct; shown for about six in ten |

**On synthetic data**

| Task | Data | Result |
|---|---|---|
| Recurring charges | 120 users | F1 0.998 with the model, 0.780 with rules |
| Forecast error (WAPE) | 160 users | 0.281, against 0.338 for a flat average |
| Month-end budget error (WAPE) | 160 users | 0.210, against 0.876 for a straight-line projection |

## Known weaknesses

- Indian and Gulf bank statements have not been measured on real data.
- Receipts with Arabic-Indic digits are not read.
- With under three months of history, the net cashflow forecast is worse than a flat average.
- The quality of live language model answers has not been measured.

The categorizer was trained on synthetic statement lines and 32,873 business names from [Overture Maps](https://docs.overturemaps.org/attribution/).
