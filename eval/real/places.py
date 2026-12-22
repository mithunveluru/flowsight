"""Real business names from Overture Maps places, labelled with the app's categories.

  places.py fetch NAME WEST EAST SOUTH NORTH --out DIR     # needs duckdb; writes DIR/NAME.parquet
  places.py train DIR/*.parquet --out ml-service/app/categorizer/places.tsv.gz
  places.py cases DIR/*.parquet --exclude places.tsv.gz --out cases.csv     # held-out merchants

File names start with the region (IN-blr, US-dal, ...). Places is published under CDLA-Permissive-2.0,
Apache-2.0 and CC0 (https://docs.overturemaps.org/attribution/). Training and held-out files must come
from different cities; `cases` also drops every merchant whose name is in the training file.
"""
import argparse
import csv
import gzip
import random
import re
from collections import Counter, defaultdict
from pathlib import Path

RELEASE = "2026-12-16.0"
SEED = 20261222
PER_CLASS = 900   # names per region and category in the training file, most branches first for half of them
CASES = 120       # names per region and category in a held-out file

# Overture basic_category -> category, following "Labeling rules" in eval/README.md.
# Kinds of place that say nothing about the category are left out.
KINDS = {
    "FOOD_DINING": "restaurant casual_eatery coffee_shop cafe fast_food_restaurant bar lounge smoothie_juice_bar "
                   "non_alcoholic_beverage_venue food_truck_stand food_court brewery",
    "GROCERIES": "food_and_beverage_store convenience_store farmers_market superstore",
    "SHOPPING": "fashion_and_apparel_store hardware_home_and_garden_store electronics_store flowers_and_gifts_store "
                "personal_care_and_beauty_store sporting_goods_store specialty_store arts_crafts_and_hobby_store "
                "animal_and_pet_store department_store toys_and_games_store office_supply_store discount_store "
                "books_music_and_video_store musical_instrument_and_pro_audio_store",
    "TRANSPORTATION": "gas_station fueling_station parking parking_garage taxi_or_ride_share_service "
                      "public_transit_facility_or_service ev_charging_station",
    "UTILITIES": "telecommunications_service natural_gas_utility_provider electric_utility_provider "
                 "water_utility_provider public_utility",
    "ENTERTAINMENT": "movie_theater music_venue arcade amusement_park theatre_venue performing_arts_venue comedy_club "
                     "gaming_venue museum zoo aquarium stadium_arena",
    "HEALTHCARE": "hospital diagnostics_imaging_or_lab_service dental_clinic specialized_health_care surgery "
                  "pharmacy_and_drug_store outpatient_care_facility vision_or_eye_care_clinic pediatric_clinic "
                  "medical_service primary_care_or_general_clinic reproductive_perinatal_and_womens_care",
    "EDUCATION": "college_university tutoring_service specialty_school preschool elementary_school middle_school "
                 "high_school place_of_learning",
    "TRAVEL": "hotel resort lodging travel_service private_lodging bed_and_breakfast inn",
    "FINANCE": "financial_service",
    "SUBSCRIPTIONS": "gym fitness_studio",
    "OTHER": "personal_or_beauty_service shipping_or_delivery_service laundry_service government_office "
             "social_or_community_service",
}
CATEGORY = {kind: category for category, kinds in KINDS.items() for kind in kinds.split()}
# practices named after a person: kept out of a file that ships with the app
PERSON = re.compile(r"^(dr|doctor|adv|advocate|mr|mrs|ms|prof)\b|\b(md|dds|dmd|do|mbbs|bds|cpa|lcsw|phd)\b", re.I)


def key(name):
    return " ".join(re.findall(r"\w+", name.lower())[:2])


def names(files):
    """(region, category) -> {name: branches}; a name listed under two categories keeps a clear majority."""
    import pyarrow.parquet as pq

    seen, labels = {}, defaultdict(Counter)
    for f in files:
        region = Path(f).stem.replace("ov-", "").replace("HOLD-", "")[:2]
        for r in pq.read_table(f, columns=["name", "cat"]).to_pylist():
            category = CATEGORY.get(r["cat"])
            name = " ".join((r["name"] or "").split())
            if category and 3 <= len(name) <= 40 and not PERSON.search(name):
                labels[region, name.lower()][category] += 1
                seen[region, name.lower()] = name
    out = defaultdict(dict)
    for (region, low), cats in sorted(labels.items()):
        (category, top), total = cats.most_common(1)[0], sum(cats.values())
        if top >= 0.8 * total:
            out[region, category][seen[region, low]] = total
    return out


def fetch(args):
    import duckdb

    c = duckdb.connect()
    c.execute("install httpfs; load httpfs; set s3_region='us-west-2'; set threads=4; set memory_limit='1GB'")
    c.execute(f"""copy (select names.primary as name, basic_category as cat
        from read_parquet('s3://overturemaps-us-west-2/release/{RELEASE}/theme=places/type=place/*')
        where bbox.xmin between {args.west} and {args.east} and bbox.ymin between {args.south} and {args.north}
          and basic_category is not null and confidence > 0.75)
        to '{args.out / args.name}.parquet' (format parquet)""")


def train(args):
    rng = random.Random(SEED)
    rows = []
    for (region, category), group in sorted(names(args.files).items()):
        # chains are what most people's statements hold; the random half keeps one-off local names
        ranked = sorted(group, key=lambda n: (-group[n], n))
        chains, rest = ranked[:PER_CLASS // 2], ranked[PER_CLASS // 2:]
        picked = chains + rng.sample(rest, min(PER_CLASS - len(chains), len(rest)))
        rows += [f"{region}\t{category}\t{name}" for name in sorted(picked)]
    with open(args.out, "wb") as raw, gzip.GzipFile("", "wb", fileobj=raw, mtime=0) as f:
        f.write(("\n".join(rows) + "\n").encode())
    print(len(rows), "names", Counter(r.split("\t")[1] for r in rows))


def cases(args):
    known = {key(line.split("\t")[2]) for line in gzip.open(args.exclude, "rt", encoding="utf-8")}
    rng, rows = random.Random(SEED), []
    for (region, category), group in sorted(names(args.files).items()):
        fresh = sorted({key(n): n for n in group if key(n) not in known}.values())
        rows += [(region, n.upper(), category) for n in rng.sample(fresh, min(CASES, len(fresh)))]
    with open(args.out, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["id", "region", "description", "merchant", "amount", "currency", "category"])
        for i, (region, name, category) in enumerate(rows):
            w.writerow([f"place-{i:05d}", region, name, "", "10.00", "USD", category])
    print(len(rows), "merchants", Counter(r[2] for r in rows), Counter(r[0] for r in rows))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(required=True)
    p = sub.add_parser("fetch")
    p.add_argument("name")
    for side in ("west", "east", "south", "north"):
        p.add_argument(side, type=float)
    p.set_defaults(run=fetch)
    p.add_argument("--out", required=True, type=Path)
    for name, run in (("train", train), ("cases", cases)):
        p = sub.add_parser(name)
        p.add_argument("files", nargs="+")
        p.add_argument("--out", required=True, type=Path)
        p.set_defaults(run=run)
    p.add_argument("--exclude", required=True, type=Path)
    args = ap.parse_args()
    args.run(args)


if __name__ == "__main__":
    main()
