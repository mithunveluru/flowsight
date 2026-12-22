"""Convert public real-world datasets into the formats eval/score.py already reads.

  prepare.py --raw DIR --out DIR

DIR/sroie.parquet  ICDAR2019 SROIE test split: scanned Malaysian receipts, CC BY 4.0
DIR/pcard.csv      Oklahoma state purchase-card transactions; labels come from the merchant code (MCC)
DIR/dc.csv         optional: District of Columbia purchase cards, held out: never look at or tune on it
DIR/order.asc, DIR/trans.asc   PKDD'99 "Berka": anonymised Czech bank accounts, 1993-1998
Needs pyarrow for SROIE. Cardholder names in the card file are never read into the output.
"""
import argparse
import calendar
import csv
import json
import random
import re
from collections import Counter, defaultdict
from datetime import date, datetime, timedelta
from pathlib import Path

SEED = 20261222


def write_jsonl(path, rows):
    path.write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in rows), encoding="utf-8")


# ---------------------------------------------------------------- receipts

COMPANY_FORM = re.compile(r"[\s,]*\(?\b(sdn\.?\s*bhd|s/b|sb|bhd|enterprise|plt)\b\.?\)?.*$", re.I)


def receipt_date(text):
    """Malaysian receipts print day first."""
    text = text.strip()
    for fmt in ("%d/%m/%Y", "%d-%m-%Y", "%d.%m.%Y", "%d/%m/%y", "%d-%m-%y", "%d.%m.%y", "%Y-%m-%d", "%Y/%m/%d",
                "%d %b %Y", "%d-%b-%Y", "%d %b %y", "%d-%b-%y", "%d %B %Y", "%d/%b/%Y", "%d%b%Y", "%b %d, %Y",
                "%d%m%Y", "%Y%m%d"):
        try:
            return datetime.strptime(text.title() if "%b" in fmt or "%B" in fmt else text, fmt).date().isoformat()
        except ValueError:
            pass
    return None


def receipts(raw, out, limit):
    import pyarrow.parquet as pq

    (out / "images").mkdir(exist_ok=True)
    truth, skipped = [], Counter()
    for r in pq.read_table(raw / "sroie.parquet", columns=["key", "image", "entities"]).to_pylist():
        e = r["entities"]
        total = re.sub(r"[^\d.]", "", e["total"] or "")
        day = receipt_date(e["date"] or "")
        if not day or not re.fullmatch(r"\d+(\.\d+)?", total) or not e["company"]:
            skipped["unreadable label: " + str((e["date"], e["total"]))] += 1
            continue
        name = f"images/{r['key']}.jpg"
        (out / name).write_bytes(r["image"]["bytes"])
        truth.append({"id": r["key"], "image": name, "merchant_raw": e["company"],
                      "merchant_canonical": COMPANY_FORM.sub("", e["company"]) or e["company"],
                      "total": total, "date": day, "currency": "MYR", "items": [], "source": "real"})
    if limit:
        truth = random.Random(SEED).sample(truth, min(limit, len(truth)))
    write_jsonl(out / "receipts-truth.jsonl", truth)
    print(f"receipts: {len(truth)} kept, skipped {dict(skipped)}")


# ---------------------------------------------------------------- categories

# MCC description -> category, following "Labeling rules" in eval/README.md. First match wins.
# Codes that say nothing about the category (book stores = mostly Amazon, "miscellaneous", business
# services, wholesale and trade supplies, car rental) are left out rather than guessed.
MCC = [(category, re.compile(pattern)) for category, pattern in [
    ("TRAVEL", r"AIRLINES|^DELTA$|BRITSH AIRWAYS|TRAVEL AGENCIES|LODGING|HOTEL|\bINNS?\b|SUITES|^HILTON|^MARRIOTT$"
               r"|^SHERATON$|^WESTIN$|^DOUBLETREE$|^WYNDHAM$|^ALOFT$"),
    ("FOOD_DINING", r"EATING PLACES|FAST FOOD|^CATERERS|^BAKERIES|DRINKING PLACES"),
    ("GROCERIES", r"^GROCERY STORES"),
    ("TRANSPORTATION", r"SERVICE STATIONS|AUTOMATED FUEL|^TOLLS|PARKING LOTS|TAXICABS|^BUS LINES"),
    ("UTILITIES", r"^UTILITIES|^TELECOMMUNICATION SERV|^CABLE  SATELLITE"),
    ("HEALTHCARE", r"^DRUG STORES|^DRUGS DRUG|^DOCTORS|^DENTISTS|^OPTICIANS|^MEDICAL SERVICES|^MEDICAL AND DENTAL LAB"),
    ("ENTERTAINMENT", r"MOTION PICTURE THEATERS|^TOURIST ATTRACTIONS|^AMUSEMENT|^THEATRICAL|^VIDEO RENTAL|GAMES$"),
    ("EDUCATION", r"^SCHOOLS AND EDU|^COLLEGES|^ELEMENTARY|^VOCATIONAL"),
    ("FINANCE", r"^INSURANCE"),
    ("SUBSCRIPTIONS", r"^COMPUTER SOFTWARE|^CONTINUITY/SUBSCRIPTION|^DIGITAL GOODS - APPS|^MEMBERSHIP CLUBS"),
    ("OTHER", r"^POSTAGE|^COURIER|^CHARITABLE|^TAX PAYMENTS|^GOVERNMENT SERVICES"),
    ("SHOPPING", r"^DISCOUNT STORES|^VARIETY STORES|^DEPARTMENT STORES|CLOTHING|^SHOE STORES|^SPORTING GOODS"
                 r"|^HOBBY TOY|^ELECTRONIC SALES|^HARDWARE STORES|^HOME SUPPLY|^FURNITURE|^HOUSEHOLD APPLIANCE"
                 r"|^COSMETIC|^FLORISTS$|CRAFT SHOPS|^PET SHOPS|^GIFT  CARD|^PRECIOUS STONES|^WHOLESALE CLUBS"),
]]


# The District of Columbia spells the same codes differently and gives big chains their own.
MCC_DC = [(category, re.compile(pattern)) for category, pattern in [
    ("TRAVEL", r"AIRLINES|AIRWAYS|^DELTA$|^FRONTIER$|TRAVEL AGENCIES|LODGING|HOTEL|\bINNS?\b|SUITES|^HILTON|MARRIOTT"
               r"|^SHERATON$|^WESTIN$|^DOUBLETREE$|^WYNDHAM$|^HYATT PLACE$|^PASSENGER RAILWAYS$|^AIR CARRIERS"),
    ("FOOD_DINING", r"^EATING PLACES|^FAST FOOD|^CATERERS|^BAKERIES|^DRINKING PLACES|^BARS"),
    ("GROCERIES", r"^GROCERY STORES"),
    ("TRANSPORTATION", r"^SERVICE STATIONS|^FUEL DISPENSER|TOLLS$|PARKING|TAXICABS|^BUS LINES|^TRANSPRTN-SUBRBN"),
    ("UTILITIES", r"^UTLTS|^TELECOM INCL|^CABLE  SATELLITE"),
    ("HEALTHCARE", r"^DRUG STORES|^DOCTORS|^DENTISTS|^OPTICIANS|^HOSPITALS|^HEALTH PRACTITIONERS"),
    ("ENTERTAINMENT", r"^MOTION PICTURE THEAT|^THEATRICAL|^TOURIST ATTRACTIONS|^AMUSEMENT"),
    ("EDUCATION", r"^SCHOOLS|^COLLEGES"),
    ("FINANCE", r"^INSURANCE"),
    ("SUBSCRIPTIONS", r"^COMPUTER SOFTWARE STORES|^DIRECT MARKETING-CONTINUITY|^Applications - Excludes"),
    ("OTHER", r"^POSTAL SERVICES|^COURIER|^ORGANIZATIONS  CHARITABLE|^GOVERNMENT SERVICES|^DRY CLEANERS"),
    ("SHOPPING", r"^DISCOUNT STORES|^VARIETY STORES|^DEPARTMENT STORES|CLOTHING STORES|^SHOE STORES|^SPORTING GOODS"
                 r"|^ELECTRONIC SALES|^HARDWARE STORES|^HOME SUPPLY|CRAFT SHOPS|^GAME  TOY|^PET SHOPS|^GIFT  CARD"
                 r"|^WHOLESALE CLUBS|^EQUIP  FURNITURE|^ACCESSORY AND APPAREL|^FLORISTS"),
]]


def categorization(raw, out):
    card_cases(raw / "pcard.csv", out / "categorization.csv", MCC, "MERCHANT", "AMOUNT")
    if (raw / "dc.csv").exists():
        card_cases(raw / "dc.csv", out / "categorization-heldout-dc.csv", MCC_DC, "VENDOR_NAME", "TRANSACTION_AMOUNT")


def card_cases(source, target, codes, merchant_column, amount_column):
    unique, used = {}, Counter()
    with open(source, encoding="utf-8", errors="replace", newline="") as f:
        for r in csv.DictReader(f):
            code, merchant = (r["MCC_DESCRIPTION"] or "").strip(), (r[merchant_column] or "").strip()
            amount = float(r[amount_column] or 0)
            category = next((c for c, p in codes if p.search(code)), None)
            key = " ".join(re.findall(r"[A-Z]{2,}", merchant.upper())[:2])  # one row per merchant, not per store
            if category and key and amount > 0:
                used[category] += 1
                unique.setdefault(key, (merchant, amount, category))
    with open(target, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["id", "region", "description", "merchant", "amount", "currency", "category"])
        for i, (merchant, amount, category) in enumerate(unique.values()):
            w.writerow([f"card-{i:05d}", "US", merchant, "", f"{amount:.2f}", "USD", category])
    print(f"{target.stem}: {len(unique)} merchants from {sum(used.values())} transactions",
          dict(Counter(v[2] for v in unique.values())))


# ---------------------------------------------------------------- bank accounts

BANK_CATEGORY = {"SIPO": "UTILITIES", "POJISTNE": "FINANCE", "UVER": "FINANCE", "SLUZBY": "FINANCE",
                 "SANKC. UROK": "FINANCE", "": "OTHER"}


def pseudonym(rng):
    """A payee name made of consonants, so no brand alias or category keyword can match it."""
    return "".join(rng.choices("BCDFGHJKLMNPQRSTVWXZ", k=8))


def bank_rows(raw):
    accounts = defaultdict(list)
    with open(raw / "trans.asc", encoding="latin-1", newline="") as f:
        for r in csv.DictReader(f, delimiter=";"):
            d = date(1900 + int(r["date"][:2]), int(r["date"][2:4]), int(r["date"][4:6]))
            accounts[r["account_id"]].append((d, r["type"], r["operation"], r["k_symbol"].strip(),
                                              float(r["amount"]), r["bank"], r["account"].lstrip("0")))
    return {a: sorted(t, key=lambda x: x[0]) for a, t in accounts.items()}


def recurring(accounts, raw, out, users=150):
    """Truth comes from the bank: every outgoing transfer belongs to a standing order, and the
    statement fee is charged monthly. Cash and card withdrawals are the irregular negatives."""
    orders = Counter()
    with open(raw / "order.asc", encoding="latin-1", newline="") as f:
        for r in csv.DictReader(f, delimiter=";"):
            orders[r["account_id"], r["bank_to"], r["account_to"].lstrip("0")] += 1
    rng, names = random.Random(SEED), random.Random(SEED + 2)
    cases = []
    ids = sorted(accounts, key=int)
    rng.shuffle(ids)
    for a in ids:
        tx = accounts[a]
        months = rng.randint(4, 18)
        start = tx[0][0]
        as_of = start + timedelta(days=30 * months + rng.randint(0, 29))
        if as_of + timedelta(days=62) > tx[-1][0]:
            continue
        groups, index, debits, upcoming = [], {}, [], {}
        for d, typ, op, sym, amount, bank, payee in tx:
            if typ == "PRIJEM" or amount <= 0:
                continue
            if op == "PREVOD NA UCET":
                key, kind, rec = (bank, payee), "standing order", (a, bank, payee) in orders
            elif sym == "SLUZBY":
                key, kind, rec = "fee", "statement fee", True
            elif sym in ("", "SANKC. UROK"):
                card = op == "VYBER KARTOU"
                key, kind, rec = ("penalty" if sym else "card" if card else "cash",
                                  "penalty interest" if sym else "card withdrawal" if card else "cash withdrawal", False)
            else:
                continue  # household or insurance paid in cash: no truth about regularity
            if d > as_of:
                upcoming.setdefault(key, d)
                continue
            if key not in index:
                index[key] = len(groups)
                groups.append({"id": len(groups), "merchant": pseudonym(names), "kind": kind,
                               "category": BANK_CATEGORY[sym], "recurring": rec, "period": "MONTHLY" if rec else None,
                               "series": 1, "creep": None, "drain": False, "count": 0})
            g = groups[index[key]]
            g["count"] += 1
            debits.append([d.isoformat(), g["id"], f"{amount:.2f}", g["category"]])
        for key, i in index.items():
            groups[i]["next_date"] = upcoming[key].isoformat() if key in upcoming else None
            groups[i]["frequent_irregular"] = not groups[i]["recurring"] and groups[i]["count"] >= 4
        if len(groups) < 3:
            continue
        assert len({g["merchant"] for g in groups}) == len(groups)
        cases.append({"user": f"acc{a}", "region": "CZ", "currency": "CZK", "as_of": as_of.isoformat(),
                      "months": months, "groups": groups, "tx": debits})
        if len(cases) == users:
            break
    write_jsonl(out / "recurring.jsonl", cases)
    print(f"recurring: {len(cases)} accounts, {sum(len(c['tx']) for c in cases)} debits,",
          dict(Counter(g["kind"] for c in cases for g in c["groups"])))


def forecast(accounts, out, users=160, train_users=300, horizon=3, skip_days=0, suffix=""):
    """Same shape as eval/forecast/generate.py: one origin a month, next three months complete.
    forecast-train.jsonl holds other accounts, for app.forecaster.calibrate --widen.

    These histories begin when the account was opened, before salary and bills settle in. skip_days drops
    that time, which is what someone importing a few months of an established account looks like."""
    rng = random.Random(SEED + 1)
    ids = sorted(accounts, key=int)
    rng.shuffle(ids)
    histories = []
    for a in ids[:users + train_users]:
        tx = accounts[a]
        opened = tx[0][0]
        tx = [t for t in tx if t[0] >= opened + timedelta(days=skip_days)]
        if not tx:
            continue
        start = tx[0][0]
        last = min(tx[-1][0], start + timedelta(days=30 * rng.randint(8, 36)))
        end = last.replace(day=1) - timedelta(days=1)
        kept = [[d.isoformat(), "CREDIT" if typ == "PRIJEM" else "DEBIT",
                 "INCOME" if typ == "PRIJEM" else BANK_CATEGORY[sym], amount]
                for d, typ, _, sym, amount, _, _ in tx if d <= end and amount > 0]
        origins, y, m = [], start.year, start.month
        while (y * 12 + m) + horizon <= end.year * 12 + end.month:
            day = date(y, m, rng.randint(1, calendar.monthrange(y, m)[1]))
            if day >= start:
                origins.append(day.isoformat())
            y, m = (y + 1, 1) if m == 12 else (y, m + 1)
        if origins:
            histories.append({"user": f"acc{a}", "tags": [], "start": start.isoformat(), "end": end.isoformat(),
                              "origins": origins, "tx": kept})
    scored = set(f"acc{a}" for a in ids[:users])
    write_jsonl(out / f"forecast{suffix}-train.jsonl", [h for h in histories if h["user"] not in scored])
    histories = [h for h in histories if h["user"] in scored]
    write_jsonl(out / f"forecast{suffix}.jsonl", histories)
    print(f"forecast{suffix}: {len(histories)} accounts, {sum(len(h['origins']) for h in histories)} origins")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--raw", required=True, type=Path)
    ap.add_argument("--out", required=True, type=Path)
    ap.add_argument("--receipts", type=int, default=0, help="score a seeded random sample of this many (0 = all)")
    args = ap.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    receipts(args.raw, args.out, args.receipts)
    categorization(args.raw, args.out)
    accounts = bank_rows(args.raw)
    recurring(accounts, args.raw, args.out)
    forecast(accounts, args.out)
    forecast(accounts, args.out, skip_days=365, suffix="-established")


if __name__ == "__main__":
    main()
