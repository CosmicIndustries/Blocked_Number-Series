"""Build the NANP area code -> state/province/country table from libphonenumber's data."""
import json, sys, collections
import phonenumbers as p
from phonenumbers import geocoder
ST = {"Alabama":"AL","Alaska":"AK","Arizona":"AZ","Arkansas":"AR","California":"CA","Colorado":"CO","Connecticut":"CT","Delaware":"DE","Florida":"FL","Georgia":"GA","Hawaii":"HI","Idaho":"ID","Illinois":"IL","Indiana":"IN","Iowa":"IA","Kansas":"KS","Kentucky":"KY","Louisiana":"LA","Maine":"ME","Maryland":"MD","Massachusetts":"MA","Michigan":"MI","Minnesota":"MN","Mississippi":"MS","Missouri":"MO","Montana":"MT","Nebraska":"NE","Nevada":"NV","New Hampshire":"NH","New Jersey":"NJ","New Mexico":"NM","New York":"NY","North Carolina":"NC","North Dakota":"ND","Ohio":"OH","Oklahoma":"OK","Oregon":"OR","Pennsylvania":"PA","Rhode Island":"RI","South Carolina":"SC","South Dakota":"SD","Tennessee":"TN","Texas":"TX","Utah":"UT","Vermont":"VT","Virginia":"VA","Washington":"WA","West Virginia":"WV","Wisconsin":"WI","Wyoming":"WY","Washington D.C.":"DC","Washington DC":"DC","Washington State":"WA","District of Columbia":"DC","Puerto Rico":"PR","Guam":"GU","American Samoa":"AS","Northern Mariana Islands":"MP","U.S. Virgin Islands":"VI","US Virgin Islands":"VI"}
CA = {"Alberta":"AB","British Columbia":"BC","Manitoba":"MB","New Brunswick":"NB","Newfoundland and Labrador":"NL","Newfoundland":"NL","Nova Scotia":"NS","Ontario":"ON","Prince Edward Island":"PE","Quebec":"QC","Saskatchewan":"SK","Northwest Territories":"NT","Nunavut":"NU","Yukon":"YT","British Colombia":"BC","Nova Scotia/Prince Edward Island":"NS"}
ABBR = set(ST.values()) | set(CA.values())
def region_of(desc):
    if not desc: return None
    for name, code in {**ST, **CA}.items():
        if desc == name or desc.endswith(", " + name): return code
    tail = desc.rsplit(", ", 1)[-1].strip()
    if tail in ABBR: return tail
    return None
out = {}
unknown = []
for npa in range(200, 1000):
    votes = collections.Counter(); country = None
    for nxx in ("234", "345", "456", "567", "678", "789", "823", "932", "212", "555"):
        n = p.parse(f"+1{npa}{nxx}1234")
        if not p.is_valid_number(n): continue
        cc = p.region_code_for_number(n)
        country = country or cc
        r = region_of(geocoder.description_for_number(n, "en"))
        if cc in ("US", "CA") and r: votes[r] += 1
    if country is None: continue
    if country in ("US", "CA"):
        if votes:
            out[str(npa)] = {"country": country, "region": votes.most_common(1)[0][0]}
        else:
            out[str(npa)] = {"country": country, "region": None}  # non-geographic (toll-free, 5XX, etc.)
            unknown.append(npa)
    else:
        out[str(npa)] = {"country": country, "region": country}
meta = {"source": f"libphonenumber geocoding data via the phonenumbers Python package {p.__version__}",
        "generated_by": "scripts/gen_area_codes.py",
        "note": "region is a US state/territory or Canadian province code; for other NANP countries it is the ISO country code; null means non-geographic (toll-free, personal, etc.)"}
json.dump({"_meta": meta, "area_codes": out}, open(sys.argv[1], "w"), indent=1, sort_keys=True)
print(len(out), "codes; non-geographic:", unknown, file=sys.stderr)
