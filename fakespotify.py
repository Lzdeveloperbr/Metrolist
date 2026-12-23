"""A local stand-in for a Spotify account, reachable only from the emulator of this job."""
import json, ssl, sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse

LIKED = [("Evidências", "Chitãozinho & Xororó"), ("Blinding Lights", "The Weeknd"), ("Shape of You", "Ed Sheeran"),
         ("Someone Like You", "Adele"), ("Viva La Vida", "Coldplay"), ("Ai Se Eu Te Pego", "Michel Teló")]
PLAYLISTS = {
    "spotify:playlist:festa": ("Festa", "Alan", [
        ("Pau Pra Toda Obra", "Mc Jacaré, MC Ryan SP, Mc IG, Mc Lele JP"), ("Ai Bebê", "Zé Felipe, Felipe Amorim, ARIA VEGA"),
        ("Dilemma", "Nelly, Kelly Rowland"), ("Starman - 2012 Remaster", "David Bowie"), ("Umbrella", "Rihanna, JAŸ-Z")]),
    "spotify:playlist:treino": ("Treino", "Alan", [
        ("Eye of the Tiger", "Survivor"), ("Lose Yourself", "Eminem"), ("Believer", "Imagine Dragons"), ("Thunderstruck", "AC/DC"),
        ("Titanium", "David Guetta, Sia"), ("Uma faixa que não existe em lugar nenhum", "Ninguém")]),
    "spotify:playlist:anos2000": ("Anos 2000", "Spotify", [
        [    "Oops!...I Did It Again",     "Britney Spears"],
        [    "Hung Up",     "Madonna"],
        [    "Since U Been Gone",     "Kelly Clarkson"],
        [    "Bring Me To Life",     "Evanescence"],
        [    "The Sweet Escape",     "Gwen Stefani, Akon"],
        [    "Lady Marmalade - From \"Moulin Rouge\" Soundtrack",     "Christina Aguilera, Lil' Kim, Mýa, P!nk"],
        [    "Meet Me Halfway",     "Black Eyed Peas"],
        [    "Stronger",     "Britney Spears"],
        [    "Dilemma",     "Nelly, Kelly Rowland"],
        [    "Sk8er Boi",     "Avril Lavigne"],
        [    "Yellow",     "Coldplay"],
        [    "4 Minutes (feat. Justin Timberlake & Timbaland)",     "Madonna, Justin Timberlake, Timbaland"],
        [    "In the End",     "Linkin Park"],
        [    "Feel Good Inc.",     "Gorillaz, De La Soul"],
        [    "Flashing Lights",     "Kanye West, Dwele"],
        [    "Empire State Of Mind",     "JAŸ-Z, Alicia Keys"],
        [    "Promiscuous",     "Nelly Furtado, Timbaland"],
        [    "Numb",     "Linkin Park"],
        [    "Without Me",     "Eminem"],
        [    "Don't Tell Me",     "Madonna"],
        [    "Viva La Vida",     "Coldplay"],
        [    "How You Remind Me",     "Nickelback"],
        [    "Don't Stop The Music",     "Rihanna"],
        [    "Sex on Fire",     "Kings of Leon"],
        [    "Pumped Up Kicks",     "Foster The People"],
        [    "The Scientist",     "Coldplay"],
        [    "Somewhere Only We Know",     "Keane"],
        [    "Umbrella",     "Rihanna, JAŸ-Z"],
        [    "Toxic",     "Britney Spears"],
        [    "Can't Stop",     "Red Hot Chili Peppers"],
        [    "Bad Romance",     "Lady Gaga"],
        [    "SexyBack (feat. Timbaland)",     "Justin Timberlake, Timbaland"],
        [    "Chasing Cars",     "Snow Patrol"],
        [    "The Way I Are",     "Timbaland, Keri Hilson, D.O.E."],
        [    "Californication",     "Red Hot Chili Peppers"],
        [    "How to Save a Life",     "The Fray"],
        [    "Heartless",     "Kanye West"],
        [    "Hey There Delilah",     "Plain White T's"],
        [    "What I've Done",     "Linkin Park"],
        [    "Low (feat. T-Pain)",     "Flo Rida, T-Pain"],
        [    "Maneater",     "Nelly Furtado"],
        [    "Gimme More",     "Britney Spears"],
        [    "TiK ToK",     "Kesha"],
        [    "Paparazzi",     "Lady Gaga"],
        [    "I Gotta Feeling",     "Black Eyed Peas"]
]),
}
ALBUM = ("spotify:album:thriller", "Thriller", "Michael Jackson",
         ["Baby Be Mine", "Thriller", "Beat It", "Billie Jean", "Human Nature"])


def track(title, artist):
    return {"__typename": "Track", "name": title, "uri": "spotify:track:" + title.replace(" ", ""),
            "artists": {"items": [{"profile": {"name": a.strip()}} for a in artist.split(",")]}, "playability": {"playable": True}}


def page(rows, variables):
    offset, limit = variables["offset"], variables["limit"]
    return rows[offset : offset + limit]


def answer(operation, variables):
    if operation == "libraryV3":
        cover = {"sources": [{"url": "https://i.scdn.co/image/ab67616d00001e029c5a3160cc1a6ef5efdaf80a", "width": 300, "height": 300}]}
        items = [
            {"item": {"__typename": "LibraryPseudoPlaylistResponseWrapper", "_uri": "spotify:collection:tracks", "data": {
                "__typename": "PseudoPlaylist", "name": "Músicas Curtidas", "uri": "spotify:collection:tracks", "count": len(LIKED)}}},
            {"item": {"__typename": "AlbumResponseWrapper", "_uri": ALBUM[0], "data": {
                "__typename": "Album", "name": ALBUM[1], "uri": ALBUM[0], "artists": {"items": [{"profile": {"name": ALBUM[2]}}]}, "coverArt": cover}}},
            {"item": {"__typename": "ArtistResponseWrapper", "_uri": "spotify:artist:one", "data": {
                "__typename": "Artist", "profile": {"name": "Adele"}, "uri": "spotify:artist:one"}}},
        ] + [
            {"item": {"__typename": "PlaylistResponseWrapper", "_uri": uri, "data": {
                "__typename": "Playlist", "name": name, "uri": uri, "description": "", "ownerV2": {"data": {"name": owner}}}}}
            for uri, (name, owner, _) in PLAYLISTS.items()
        ]
        return {"me": {"libraryV3": {"totalCount": len(items), "items": page(items, variables)}}}
    if operation == "fetchLibraryTracks":
        rows = [{"track": {"_uri": "x", "data": track(*t)}} for t in LIKED]
        return {"me": {"library": {"tracks": {"totalCount": len(rows), "items": page(rows, variables)}}}}
    if operation == "fetchPlaylistContents":
        rows = [{"itemV2": {"data": track(*t)}} for t in PLAYLISTS[variables["uri"]][2]]
        return {"playlistV2": {"content": {"totalCount": len(rows), "items": page(rows, variables)}}}
    if operation == "getAlbum":
        rows = [{"uid": str(i), "track": {k: v for k, v in track(t, ALBUM[2]).items() if k != "__typename"}} for i, t in enumerate(ALBUM[3])]
        return {"albumUnion": {"__typename": "Album", "name": ALBUM[1], "tracksV2": {"totalCount": len(rows), "items": page(rows, variables)}}}
    raise KeyError(operation)


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def reply(self, body, kind="application/json", headers=()):
        data = (body if isinstance(body, str) else json.dumps(body)).encode()
        self.send_response(200)
        self.send_header("Content-Type", kind + "; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        for name, value in headers:
            self.send_header(name, value)
        self.end_headers()
        self.wfile.write(data)

    def handle_any(self):
        host = self.headers.get("Host", "").split(":")[0]
        path = urlparse(self.path).path
        body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        what = path
        if host == "accounts.spotify.com":
            self.reply("<h1>Servidor de teste</h1>", "text/html", [("Set-Cookie", "sp_dc=teste; Domain=.spotify.com; Path=/; Secure")])
        elif host == "clienttoken.spotify.com":
            self.reply({"response_type": "RESPONSE_GRANTED_TOKEN_RESPONSE", "granted_token": {"token": "teste"}})
        elif host == "api-partner.spotify.com":
            query = json.loads(body)
            what = query["operationName"] + " " + json.dumps(query["variables"])[:120]
            self.reply({"data": answer(query["operationName"], query["variables"])})
        elif path == "/api/token":
            self.reply({"accessToken": "teste", "accessTokenExpirationTimestampMs": 4102444800000, "isAnonymous": False})
        else:
            self.reply("<h1>Servidor de teste</h1>", "text/html")
        print(host, self.command, what, flush=True)

    do_GET = do_POST = handle_any

    def log_message(self, *args):
        pass


server = ThreadingHTTPServer(("127.0.0.1", 8443), Handler)
context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
context.load_cert_chain("tls/server.pem", "tls/server.key")
server.socket = context.wrap_socket(server.socket, server_side=True)
print("ready", flush=True)
server.serve_forever()
