"""Sets up an empty Jellyfin server with the demo library and prints a sign-in for the app."""
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = sys.argv[1]
AUTH = 'MediaBrowser Client="Screenshots", Device="CI", DeviceId="screenshots", Version="1.0"'
token = None


def call(method, path, body=None, **query):
    url = f"{BASE}{path}" + (f"?{urllib.parse.urlencode(query)}" if query else "")
    header = AUTH + (f', Token="{token}"' if token else "")
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(url, data, {"Authorization": header, "Content-Type": "application/json"}, method=method)
    with urllib.request.urlopen(request, timeout=30) as response:
        content = response.read()
    return json.loads(content) if content else None


def wait(description, check, seconds=180):
    end = time.time() + seconds
    while time.time() < end:
        try:
            result = check()
            if result:
                return result
        except (urllib.error.URLError, OSError, ValueError):
            pass
        time.sleep(2)
    sys.exit(f"Timed out: {description}")


wait("server start", lambda: call("GET", "/Startup/User"))
call("POST", "/Startup/Configuration", {"UICulture": "en-US", "MetadataCountryCode": "US", "PreferredMetadataLanguage": "en"})
call("POST", "/Startup/User", {"Name": "demo", "Password": "demo"})
call("POST", "/Startup/RemoteAccess", {"EnableRemoteAccess": True, "EnableAutomaticPortMapping": False})
call("POST", "/Startup/Complete")
login = call("POST", "/Users/AuthenticateByName", {"Username": "demo", "Pw": "demo"})
token, user = login["AccessToken"], login["User"]["Id"]

for name, kind, types in (("Movies", "movies", ["Movie"]), ("Shows", "tvshows", ["Series", "Season", "Episode"])):
    options = {
        "PathInfos": [{"Path": f"/media/{name.lower()}"}],
        "EnableRealtimeMonitor": False,
        "TypeOptions": [{"Type": t, "MetadataFetchers": [], "ImageFetchers": []} for t in types],
    }
    call("POST", "/Library/VirtualFolders", {"LibraryOptions": options}, name=name, collectionType=kind, refreshLibrary="false")
call("POST", "/Library/Refresh")


def items(kind):
    return call("GET", "/Items", userId=user, recursive="true", includeItemTypes=kind, sortBy="SortName")["Items"]


wait("library scan", lambda: len(items("Movie")) == 12 and len(items("Episode")) == 24 and len(items("Series")) == 3)
wait("scan end", lambda: all(t["State"] == "Idle" for t in call("GET", "/ScheduledTasks") if t["Key"] == "RefreshLibrary"))

movies, episodes = items("Movie"), items("Episode")
for item, percent in ((movies[1], 30), (movies[4], 65)):
    call("POST", f"/UserItems/{item['Id']}/UserData", {"PlaybackPositionTicks": item["RunTimeTicks"] * percent // 100}, userId=user)
call("POST", f"/UserPlayedItems/{movies[7]['Id']}", userId=user)
for series in items("Series"):
    first = call("GET", f"/Shows/{series['Id']}/Episodes", userId=user)["Items"][0]
    call("POST", f"/UserPlayedItems/{first['Id']}", userId=user)
# One show has an episode that is not finished, the others continue with the next one
call("POST", f"/UserItems/{episodes[1]['Id']}/UserData", {"PlaybackPositionTicks": episodes[1]["RunTimeTicks"] * 45 // 100}, userId=user)

for item in (movies[3], movies[6]):
    call("POST", f"/UserFavoriteItems/{item['Id']}", userId=user)
for item in (movies[5], movies[8], movies[10]):
    call("POST", f"/UserItems/{item['Id']}/Rating", userId=user, likes="true")



def find_collections(**query):
    return call("GET", "/Items", userId=user, recursive="true", includeItemTypes="BoxSet", **query)["Items"]


def create_collection():
    """The server sometimes loses its first collection, when that is made while it scans. Then it is made again."""
    library = next(v["Id"] for v in call("GET", "/UserViews", userId=user)["Items"] if v["Name"] == "Movies")
    ids = ",".join(m["Id"] for m in movies[:3])
    for attempt in range(1, 6):
        existing = find_collections()
        if existing:
            call("POST", f"/Collections/{existing[0]['Id']}/Items", ids=ids)
        else:
            call("POST", "/Collections", name="Rainy Day Movies", ids=ids)
        # It has to be there after the scan that this starts
        time.sleep(5)
        wait("scan end", lambda: all(t["State"] == "Idle" for t in call("GET", "/ScheduledTasks") if t["Key"] == "RefreshLibrary"))
        time.sleep(3)
        if find_collections(parentId=library):
            return
        print(f"Attempt {attempt}: no collection in the library, {len(find_collections())} in total", file=sys.stderr)
    sys.exit("Unable to create the collection")


create_collection()

info = call("GET", "/System/Info/Public")
print(json.dumps({
    "server": info["Id"], "version": info["Version"], "user": user, "token": token,
    "movie": movies[2]["Id"], "series": items("Series")[0]["Id"],
    "shows": next(v["Id"] for v in call("GET", "/UserViews", userId=user)["Items"] if v["Name"] == "Shows"),
    "library": next(v["Id"] for v in call("GET", "/UserViews", userId=user)["Items"] if v["Name"] == "Movies"),
}))
