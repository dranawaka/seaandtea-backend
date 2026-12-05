"""Build the Ceylon My Dream catalog seed from ceylonmydream.xlsx."""

import json
import re
from collections import Counter
from pathlib import Path

import openpyxl

SOURCE = Path(r"c:\Users\dilan\Downloads\ceylonmydream.xlsx")
OUTPUT = Path(__file__).resolve().parents[1] / "seaandtea-application" / "src" / "main" / "resources" / "seed" / "ceylon-my-dream.json"

MEETING_POINT = "No 626 Negombo Main Rd, Ja-Ela 11350, Sri Lanka"
CANCELLATION = "Message Ceylon My Dream to confirm the date and price. The day-by-day plan can be adjusted before travel."
BIO = (
    "Kamal Deshappriya is the founder and CEO of Ceylon My Dream (Pvt) Limited. "
    "The Ja-Ela team arranges private Sri Lanka holidays and day trips, from ancient cities "
    "and the hill country to wildlife parks and the coast. Dates and prices are confirmed directly with the company."
)

PHOTOS = [
    ("sigiriya", "https://images.unsplash.com/photo-1588598198321-9735fd52455b?auto=format&fit=crop&w=1200&q=80"),
    ("anuradhapura", "https://images.unsplash.com/photo-1588598198321-9735fd52455b?auto=format&fit=crop&w=1200&q=80"),
    ("polonnaruwa", "https://images.unsplash.com/photo-1588598198321-9735fd52455b?auto=format&fit=crop&w=1200&q=80"),
    ("dambulla", "https://images.unsplash.com/photo-1588598198321-9735fd52455b?auto=format&fit=crop&w=1200&q=80"),
    ("kandy", "https://images.unsplash.com/photo-1546708973-b339540b5162?auto=format&fit=crop&w=1200&q=80"),
    ("nuwara eliya", "https://images.unsplash.com/photo-1564890369478-c89ca6d9cde9?auto=format&fit=crop&w=1200&q=80"),
    ("horton", "https://images.unsplash.com/photo-1564890369478-c89ca6d9cde9?auto=format&fit=crop&w=1200&q=80"),
    ("ella", "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?auto=format&fit=crop&w=1200&q=80"),
    ("yala", "https://images.unsplash.com/photo-1549366021-9f761d450615?auto=format&fit=crop&w=1200&q=80"),
    ("udawalawa", "https://images.unsplash.com/photo-1549366021-9f761d450615?auto=format&fit=crop&w=1200&q=80"),
    ("udawalawe", "https://images.unsplash.com/photo-1549366021-9f761d450615?auto=format&fit=crop&w=1200&q=80"),
    ("wilpattu", "https://images.unsplash.com/photo-1516426122078-c23e76319801?auto=format&fit=crop&w=1200&q=80"),
    ("minneriya", "https://images.unsplash.com/photo-1549366021-9f761d450615?auto=format&fit=crop&w=1200&q=80"),
    ("sinharaja", "https://images.unsplash.com/photo-1448375240586-882707db888b?auto=format&fit=crop&w=1200&q=80"),
    ("galle", "https://images.unsplash.com/photo-1544551763-46a013bb70d5?auto=format&fit=crop&w=1200&q=80"),
    ("unawatuna", "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=1200&q=80"),
    ("hikkaduwa", "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=1200&q=80"),
    ("bentota", "https://images.unsplash.com/photo-1519046904884-53103b34b206?auto=format&fit=crop&w=1200&q=80"),
    ("mirissa", "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=1200&q=80"),
    ("negombo", "https://images.unsplash.com/photo-1500375592092-40eb2168fd21?auto=format&fit=crop&w=1200&q=80"),
    ("trincomalee", "https://images.unsplash.com/photo-1559827260-dc66d52bef19?auto=format&fit=crop&w=1200&q=80"),
    ("colombo", "https://images.pexels.com/photos/20711999/pexels-photo-20711999.jpeg?auto=compress&cs=tinysrgb&fit=crop&w=1200&q=80"),
]

CATEGORY_PHOTO = {
    "WILDLIFE_TOURS": "https://images.unsplash.com/photo-1549366021-9f761d450615?auto=format&fit=crop&w=1200&q=80",
    "TEA_TOURS": "https://images.unsplash.com/photo-1564890369478-c89ca6d9cde9?auto=format&fit=crop&w=1200&q=80",
    "SCENIC_TOURS": "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?auto=format&fit=crop&w=1200&q=80",
    "BEACH_TOURS": "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&w=1200&q=80",
    "ADVENTURE_TOURS": "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?auto=format&fit=crop&w=1200&q=80",
    "FAMILY_TOURS": "https://images.unsplash.com/photo-1546708973-b339540b5162?auto=format&fit=crop&w=1200&q=80",
    "CULTURAL_TOURS": "https://images.unsplash.com/photo-1588598198321-9735fd52455b?auto=format&fit=crop&w=1200&q=80",
    "FOOD_TOURS": "https://images.unsplash.com/photo-1504674900247-0877df9cc836?auto=format&fit=crop&w=1200&q=80",
}


def contains_place(text, place):
    return re.search(r"(?<![A-Za-z])" + re.escape(place) + r"(?![A-Za-z])", text or "", re.I) is not None


def route_cities(destinations):
    return [part.strip() for part in (destinations or "").split(">") if part and part.strip()]


def destination_label(cities):
    if not cities:
        return "Sri Lanka"
    label = ", ".join(cities)
    if len(label) <= 250:
        return label
    return f"{cities[0]} to {cities[-1]}"[:250]


def choose_category(raw_categories, title, destinations):
    cats = {part.strip().lower() for part in (raw_categories or "").split(";") if part.strip()}
    text = f"{title} {destinations}".lower()
    title_l = title.lower()

    def has(*words):
        return any(word in text for word in words)

    def titled(*words):
        return any(word in title_l for word in words)

    if "day excursions" in cats or title_l.strip() in {"1 day", "day excursion"} or "day excursion" in title_l or re.search(r"\b1 day\b", title_l):
        if has("safari", "yala", "wildlife", "leopard", "elephant", "wilpattu"):
            return "WILDLIFE_TOURS"
        if has("beach", "whale", "coast", "snorkel", "bentota", "hikkaduwa", "unawatuna", "mirissa", "negombo"):
            return "BEACH_TOURS"
        if has("tea", "ella", "nuwara", "hike", "horton"):
            return "SCENIC_TOURS"
        return "CULTURAL_TOURS"
    if titled("safari", "wildlife", "leopard", "yala", "wilpattu", "elephant"):
        return "WILDLIFE_TOURS"
    if titled("tea"):
        return "TEA_TOURS"
    if titled("heritage", "cultural", "ancient", "ramayana", "temple", "pilgrimage", "kingdom") and not titled("beach", "whale"):
        return "CULTURAL_TOURS"
    if titled("beach", "coast", "whale", "hikkaduwa", "bentota", "unawatuna", "mirissa"):
        return "BEACH_TOURS"
    if titled("wellness", "yoga", "ayurveda") or "ayurveda & wellness" in cats:
        return "SCENIC_TOURS"
    if titled("ramayana", "heritage", "cultural", "ancient", "temple", "kingdom"):
        return "CULTURAL_TOURS"
    if titled("family"):
        return "FAMILY_TOURS"
    if titled("adventure", "hike", "trek"):
        return "ADVENTURE_TOURS"
    if titled("ella", "nuwara", "horton", "hill country", "train"):
        return "SCENIC_TOURS"
    if "hill country tours" in cats and titled("hill", "ella", "nuwara", "train", "horton", "kandy"):
        return "SCENIC_TOURS"
    if "wildlife safaris" in cats and has("safari", "yala", "wildlife", "leopard", "udawalawe", "udawalawa", "wilpattu"):
        return "WILDLIFE_TOURS"
    if has("beach", "bentota", "hikkaduwa", "unawatuna", "mirissa", "coast"):
        return "BEACH_TOURS"
    if "hill country tours" in cats:
        return "SCENIC_TOURS"
    if "ramayana tours" in cats or "cultural tours" in cats:
        return "CULTURAL_TOURS"
    if "adventure tours" in cats:
        return "ADVENTURE_TOURS"
    if "family holidays" in cats:
        return "FAMILY_TOURS"
    return "CULTURAL_TOURS"


def photo_for(category, cities, title):
    blob = " ".join(cities + [title]).lower()
    for key, url in PHOTOS:
        if contains_place(blob, key):
            return url
    return CATEGORY_PHOTO.get(category, CATEGORY_PHOTO["CULTURAL_TOURS"])


def places_in(text, known):
    found = []
    for place in known:
        if contains_place(text, place) and place not in found:
            found.append(place)
    return found[:6]


def main():
    workbook = openpyxl.load_workbook(SOURCE, data_only=True)
    contacts = {row[0]: row[1] for row in workbook["contacts"].iter_rows(min_row=2, values_only=True) if row[0]}
    phones = [row[1] for row in workbook["contacts"].iter_rows(min_row=2, values_only=True) if row[0] == "phone" and row[1]]

    known = []
    tour_rows = []
    for row in workbook["tours"].iter_rows(min_row=2, values_only=True):
        if not row[0]:
            continue
        tour_rows.append(row)
        for place in (row[14] or "").split(";"):
            place = place.strip()
            if place and place not in known and "airport" not in place.lower():
                known.append(place)
    known.sort(key=len, reverse=True)

    days_by_title = {}
    for row in workbook["tour_days"].iter_rows(min_row=2, values_only=True):
        if not row[0]:
            continue
        title, _url, day, day_title, description, notes = row[:6]
        days_by_title.setdefault(title, []).append({
            "day": int(day) if isinstance(day, (int, float)) else len(days_by_title[title]) + 1,
            "title": (day_title or "").strip() or f"Day {day}",
            "description": (description or "").strip(),
            "notes": (notes or "").strip(),
        })

    tours = []
    counts = Counter()
    for row in tour_rows:
        title = row[0].strip()
        cities = route_cities(row[8])
        category = choose_category(row[2], title, row[8] or "")
        counts[category] += 1
        day_plans = days_by_title.get(title, [])
        stated_days = int(row[4]) if isinstance(row[4], (int, float)) and row[4] > 0 else None
        duration_days = stated_days or len(day_plans) or 1
        itinerary = []
        for plan in day_plans:
            blob = f"{plan['title']} {plan['notes']}"
            plan["places"] = places_in(blob, known)
            itinerary.append(plan)
        overview = (row[9] or "").strip()
        if len(overview) > 4000:
            overview = overview[:3997].rstrip() + "..."
        tours.append({
            "title": title,
            "description": overview,
            "category": category,
            "destination": destination_label(cities),
            "durationHours": duration_days * 24,
            "meetingPoint": MEETING_POINT,
            "cancellationPolicy": CANCELLATION,
            "imageUrl": photo_for(category, cities, title),
            "imageAlt": title[:180],
            "itinerary": itinerary,
        })
        print(f"{category:16} {duration_days:2}d  {title}")

    payload = {
        "guide": {
            "email": contacts.get("email") or "info@ceylonmydream.com",
            "firstName": "Kamal",
            "lastName": "Deshappriya",
            "phone": phones[0] if phones else "+94 11 224 7633",
            "companyName": contacts.get("company_name") or "Ceylon My Dream",
            "legalName": contacts.get("legal_name") or "Ceylon My Dream (Pvt) Limited",
            "publicEmail": contacts.get("email") or "info@ceylonmydream.com",
            "publicPhone": phones[0] if phones else "+94 11 224 7633",
            "publicPhoneSecondary": phones[1] if len(phones) > 1 else "+94 77 465 2922",
            "address": contacts.get("address") or MEETING_POINT,
            "website": contacts.get("website") or "https://ceylonmydream.com/",
            "bio": BIO,
            "specialties": [
                "Cultural Tours",
                "Wildlife Safaris",
                "Hill Country",
                "Family Holidays",
                "Beach Holidays",
                "Day Excursions",
            ],
            "languages": [{"language": "English", "proficiency": "FLUENT"}],
        },
        "tours": tours,
    }

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
    day_rows = sum(len(tour["itinerary"]) for tour in tours)
    day_trips = sum(1 for tour in tours if tour["durationHours"] == 24)
    print("---")
    print("tours", len(tours), "day rows", day_rows, "day trips", day_trips)
    print("categories", dict(counts))
    print("wrote", OUTPUT, "bytes", OUTPUT.stat().st_size)


if __name__ == "__main__":
    main()
