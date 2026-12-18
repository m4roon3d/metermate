"""Demo data for the screenshot check: a cycle 12 days in, 6 weeks of readings, 3 bills and some appliances."""
import json, os, sys, time
from xml.sax.saxutils import escape
DAY = 86400000
now = int(time.time() * 1000)
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def s(k, v): return f'    <string name="{k}">{escape(v, {chr(34): "&quot;"})}</string>\n'
def fl(k, v): return f'    <float name="{k}" value="{v}" />\n'
def lg(k, v): return f'    <long name="{k}" value="{v}" />\n'
def it(k, v): return f'    <int name="{k}" value="{v}" />\n'
start = now - 12 * DAY
kwh = 3820.0; readings = []
for d in range(-42, 1, 3):  # every 3 days for six weeks, more at weekends
    t = now + d * DAY
    readings.append({"id": t, "at": t, "kwh": round(kwh, 1), "photo": ""})
    kwh += 3 * (6.8 if (d // 3) % 3 == 0 else 5.6)
start_kwh = [r for r in readings if r["at"] <= start][-1]["kwh"]
bills = [
    {"id": 1, "at": start, "reading": start_kwh, "units": 172, "energy": 1221.2, "fixed": 220, "total": 330, "free": 150},
    {"id": 2, "at": start - 30 * DAY, "reading": start_kwh - 172, "units": 158, "energy": 1121.8, "fixed": 220, "total": 92, "free": 150},
    {"id": 3, "at": start - 60 * DAY, "reading": start_kwh - 330, "units": 141, "energy": 1001.1, "fixed": 220, "total": 0, "free": 150},
]
apps = [
    {"id": 1, "name": "Split AC (1.5 ton)", "watts": 1500, "hours": 1.5, "count": 1, "days": 7},
    {"id": 2, "name": "Geyser", "watts": 2000, "hours": 0.5, "count": 1, "days": 7},
    {"id": 3, "name": "Refrigerator", "watts": 45, "hours": 24, "count": 1, "days": 7},
    {"id": 4, "name": "Ceiling fan", "watts": 70, "hours": 8, "count": 3, "days": 7},
    {"id": 5, "name": "TV", "watts": 100, "hours": 4, "count": 1, "days": 7},
]
body = (fl("startReading", start_kwh) + lg("startMillis", [r for r in readings if r["at"] <= start][-1]["at"]) + it("cycleDays", 30)
        + fl("rate", 7.1) + fl("fixed", 220.0) + fl("other", 60.0) + it("free", 150)
        + s("readings", json.dumps(readings)) + s("bills", json.dumps(bills)) + s("appliances", json.dumps(apps)))
open(os.path.join(out, "meter.xml"), "w").write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" + body + "</map>\n")
print("seeded")
