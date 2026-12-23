"""Shows how YouTube Music credits a guest in a song title in each interface language."""
import collections, json, sys
from ytmusicapi import YTMusic

LANGUAGES = """af am ar as az be bg bn bs ca cs da de el en en-GB en-IN es es-419 es-US et eu fa fi fil fr fr-CA gl gu hi hr hu hy id is it iw ja
ka kk km kn ko ky lo lt lv mk ml mn mr ms my no ne nl or pa pl pt pt-PT ro ru si sk sl sq sr sr-Latn sv sw ta te th tr uk ur uz vi zh-CN zh-HK zh-TW zu""".split()
SONGS = {"Dilemma": "Nelly Kelly Rowland", "Empire State Of Mind": "JAY-Z Alicia Keys", "See You Again": "Tyler The Creator Kali Uchis"}


def strings(node):
    if isinstance(node, dict):
        for key, value in node.items():
            if key == "text" and isinstance(value, str): yield value
            else: yield from strings(value)
    elif isinstance(node, list):
        for value in node: yield from strings(value)


yt = YTMusic()
words = collections.defaultdict(list)
for language in LANGUAGES:
    yt.context["context"]["client"]["hl"] = language
    shown = []
    for title, artists in SONGS.items():
        try:
            answer = yt._send_request("search", {"query": f"{title} {artists}", "params": "EgWKAQIIAWoMEA4QChADEAQQCRAF"})
        except Exception as error:
            shown.append(repr(error)[:80]); continue
        shown.append(next((s for s in strings(answer) if s.startswith(title) and len(s) > len(title) + 3 and s[len(title):].strip()[0] in "([（"), "-"))
    print(language, "|", " | ".join(shown), flush=True)
    words[language] = shown
json.dump(words, open(sys.argv[1], "w"), ensure_ascii=False, indent=1)
