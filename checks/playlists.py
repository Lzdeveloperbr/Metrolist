"""Shows which playlists the search of YouTube Music offers for New Year's Eve."""
import json, urllib.parse, urllib.request

FILTERS = {"SONG": "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"}
QUERIES = [("pt-BR", "BR", q) for q in ("feliz ano novo", "ano novo", "música de ano novo", "fim de ano", "adeus ano velho", "contagem regressiva ano novo")] + \
          [("en", "US", q) for q in ("happy new year", "new year's eve")]


def search(language, country, query, params):
    body = {"context": {"client": {"clientName": "WEB_REMIX", "clientVersion": "1.20261201.01.00", "hl": language, "gl": country}}, "query": query, "params": urllib.parse.unquote(params)}
    request = urllib.request.Request("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", data=json.dumps(body).encode(),
                                     headers={"Content-Type": "application/json", "Origin": "https://music.youtube.com", "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"})
    return json.loads(urllib.request.urlopen(request, timeout=20).read())


def items(node):
    if isinstance(node, dict):
        if "musicResponsiveListItemRenderer" in node: yield node["musicResponsiveListItemRenderer"]
        for v in node.values(): yield from items(v)
    elif isinstance(node, list):
        for v in node: yield from items(v)


for language, country, query in QUERIES:
    for name, params in FILTERS.items():
        try:
            rows = list(items(search(language, country, query, params)))
        except Exception as error:
            print("##", language, query, name, repr(error)); continue
        print("##", language, query, name, len(rows))
        for row in rows[:14]:
            print("   ", " | ".join("".join(r["text"] for r in c["musicResponsiveListItemFlexColumnRenderer"].get("text", {}).get("runs", [])) for c in row["flexColumns"]))
