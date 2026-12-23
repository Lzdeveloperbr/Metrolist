"""Measures how many songs of real public playlists the import rule finds on YouTube Music."""
import concurrent.futures, json, re, sys, urllib.request, uuid
from ytmusicapi import YTMusic

PLAYLISTS = ["37i9dQZEVXbMXbN3EUUhlg", "37i9dQZF1DXdyjMX5o2vCq", "37i9dQZF1DWVLcZxJO5zyf", "37i9dQZF1DWTkIwO2HDifB",
             "37i9dQZF1DX4UtSsGT1Sbe", "37i9dQZF1DWXRqgorJj26U", "37i9dQZF1DX4o1oenSJRJd"]
LIMIT = 60
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
WEB = {"Origin": "https://open.spotify.com", "Referer": "https://open.spotify.com/", "Content-Type": "application/json", "Accept": "application/json"}
CONTENTS = "e4b2953f160e58e38ac025d79b5a9b3aceee5c4c716598e9830bfceb69faff5f"


def call(url, body=None, **headers):
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(url, data=data, headers={"User-Agent": UA, **headers})
    with urllib.request.urlopen(request, timeout=20) as response:
        return response.read().decode()


def load(playlist):
    html = call(f"https://open.spotify.com/embed/playlist/{playlist}", Accept="text/html")
    state = json.loads(re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>', html, re.S)[1])["props"]["pageProps"]["state"]
    access, name = state["settings"]["session"]["accessToken"], state["data"]["entity"]["name"]
    client = json.loads(call("https://clienttoken.spotify.com/v1/clienttoken", {"client_data": {
        "client_version": "1.2.96.390.gd46a85db", "client_id": "d8a5ed958d274c2e8ee717e6a4b0971d", "js_sdk_data": {
            "device_brand": "unknown", "device_model": "unknown", "os": "android", "os_version": "unknown",
            "device_id": str(uuid.uuid4()), "device_type": "computer"}}}, **WEB))["granted_token"]["token"]
    rows = []
    for offset in range(0, LIMIT, 50):
        page = json.loads(call("https://api-partner.spotify.com/pathfinder/v2/query", {
            "variables": {"uri": f"spotify:playlist:{playlist}", "offset": offset, "limit": min(50, LIMIT - offset), "includeEpisodeContentRatingsV2": True},
            "operationName": "fetchPlaylistContents", "extensions": {"persistedQuery": {"version": 1, "sha256Hash": CONTENTS}}},
            **{"Authorization": f"Bearer {access}", "client-token": client, "app-platform": "WebPlayer", "spotify-app-version": "1.2.96.390.gd46a85db"}, **WEB))
        content = page["data"]["playlistV2"]["content"]
        for item in content["items"]:
            t = item["itemV2"].get("data") or {}
            if t.get("__typename") != "Track": continue
            rows.append({"title": t["name"], "artist": ", ".join(a["profile"]["name"] for a in t["artists"]["items"]),
                         "album": t["albumOfTrack"]["name"], "duration": t["trackDuration"]["totalMilliseconds"] // 1000})
        if offset + 50 >= content["totalCount"]: break
    return name, rows


# The same rule as PlaylistImportManager.bestTrackMatch
FEATURE = re.compile(r"\s*[(\[](?:feat\.?|ft\.?|featuring|with)\s[^)\]]*[)\]]|\s+(?:feat\.?|ft\.?|featuring)\s.*$", re.I)
SEPARATOR = re.compile(r"\s*(?:,|&|\+|/|;|\b(?:featuring|feat|ft|with|vs|and|x)\b\.?)\s*", re.I)
norm = lambda v: "".join(c for c in v.lower() if c.isalnum())
title_of = lambda v: norm(FEATURE.sub("", v))
artist_of = lambda v: ",".join(norm(p) for p in SEPARATOR.split(v))


def artist_matches(track, song):
    names = [a["name"] for a in song["artists"]]
    source = f",{artist_of(track['artist'])},"
    return (norm(", ".join(names)) == norm(track["artist"])
            or any(norm(n) == norm(s) for s in track["artist"].split(",") for n in names)
            or any(len(norm(n)) >= 3 and f",{artist_of(n)}," in source for n in names))


def best(track, songs):
    for s in songs:
        if title_of(s["title"]) == title_of(track["title"]) and artist_matches(track, s) \
                and (s.get("duration_seconds") is None or abs(s["duration_seconds"] - track["duration"]) <= 5):
            return s


yt = YTMusic(language="pt", location="BR")


def search(query):
    for _ in range(3):
        try:
            songs = [s for s in yt.search(query, filter="songs", limit=20) if s.get("resultType") == "song"]
            for s in songs: s["artists"] = [a for a in s["artists"] if not a["name"].startswith("Tocou ")]
            return songs
        except Exception as error:
            last = error
    print("search failed", query, repr(last)[:120]); return []


def resolve(track):
    seen = []
    for query in dict.fromkeys((f"{track['title']} {track['artist']} {track['album']}", f"{track['title']} {track['artist']}")):
        songs = search(query); seen += songs
        if (match := best(track, songs)): return track, match, seen
    return track, None, seen


total = found = 0
report = []
for playlist in PLAYLISTS:
    try:
        name, rows = load(playlist)
    except Exception as error:
        print("skipped", playlist, repr(error)[:160]); continue
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        results = list(pool.map(resolve, rows))
    ok = sum(1 for _, m, _ in results if m)
    total += len(rows); found += ok
    print(f"### {name}: {ok}/{len(rows)}")
    for track, match, seen in results:
        report.append({"playlist": name, "track": track, "match": match and {k: match.get(k) for k in ("title", "duration_seconds", "videoId")},
                       "seen": [{"title": s["title"], "artists": [a["name"] for a in s["artists"]], "album": (s.get("album") or {}).get("name"),
                                 "duration": s.get("duration_seconds"), "id": s.get("videoId")} for s in {s["videoId"]: s for s in seen}.values()][:40]})
        if match: continue
        close = [s for s in seen if artist_matches(track, s)]
        shown = list({s["videoId"]: s for s in (close or seen)}.values())[:4]
        print(f"- {track['title']} | {track['artist']} | {track['album']} | {track['duration']}s")
        for s in shown: print(f"      {s['title']} | {', '.join(a['name'] for a in s['artists'])} | {(s.get('album') or {}).get('name')} | {s.get('duration_seconds')}s")
print(f"TOTAL {found}/{total}")
json.dump(report, open(sys.argv[1], "w"), ensure_ascii=False)
