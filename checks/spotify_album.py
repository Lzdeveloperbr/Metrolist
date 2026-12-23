"""Asks Spotify for a public album the way the app does, with the anonymous session of the embed page."""
import json, re, sys, urllib.request, uuid

ALBUM = "1El3k8dU3sKyoGUeuyrolH"
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
source = open(sys.argv[1], encoding="utf-8").read()
HASH = re.search(r'ALBUM_HASH = "([0-9a-f]{64})"', source)[1]


def call(url, body=None, **headers):
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(url, data=data, headers={"User-Agent": UA, **{k.replace("_", "-"): v for k, v in headers.items()}})
    with urllib.request.urlopen(request, timeout=20) as response:
        return response.read().decode()


html = call(f"https://open.spotify.com/embed/album/{ALBUM}", Accept="text/html")
state = json.loads(re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>', html, re.S)[1])["props"]["pageProps"]["state"]
entity = state["data"]["entity"]
print("embed:", entity.get("name"), len(entity["trackList"]), "tracks, keys", sorted(entity["trackList"][0]))
access = state["settings"]["session"]["accessToken"]
web = {"Origin": "https://open.spotify.com", "Referer": "https://open.spotify.com/", "Content_Type": "application/json", "Accept": "application/json"}
client = json.loads(
    call(
        "https://clienttoken.spotify.com/v1/clienttoken",
        {"client_data": {"client_version": "1.2.96.390.gd46a85db", "client_id": "d8a5ed958d274c2e8ee717e6a4b0971d", "js_sdk_data": {
            "device_brand": "unknown", "device_model": "unknown", "os": "android", "os_version": "unknown",
            "device_id": str(uuid.uuid4()), "device_type": "computer"}}},
        **web,
    )
)["granted_token"]["token"]
for offset in (0, 5):
    page = json.loads(
        call(
            "https://api-partner.spotify.com/pathfinder/v2/query",
            {"variables": {"uri": f"spotify:album:{ALBUM}", "locale": "", "offset": offset, "limit": 5}, "operationName": "getAlbum",
             "extensions": {"persistedQuery": {"version": 1, "sha256Hash": HASH}}},
            Authorization=f"Bearer {access}", client_token=client, app_platform="WebPlayer", spotify_app_version="1.2.96.390.gd46a85db",
            **web,
        )
    )
    if page.get("errors"):
        sys.exit(f"errors: {page['errors']}")
    album = page["data"]["albumUnion"]
    tracks = album["tracksV2"]
    print("getAlbum offset", offset, album["name"], "total", tracks["totalCount"])
    for item in tracks["items"]:
        track = item["track"]
        artists = [a["profile"]["name"] for a in track["artists"]["items"]]
        print("  ", track["name"], artists, track["duration"]["totalMilliseconds"], track.get("__typename"))
