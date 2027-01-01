"""Removes the favorites and collections of the demo user, to show the pages without titles."""
import json
import sys
import urllib.request

base = sys.argv[1]
session = json.load(open(sys.argv[2]))
user = session["user"]


def call(method, path):
    auth = f'MediaBrowser Client="Screenshots", Device="CI", DeviceId="screenshots", Version="1.0", Token="{session["token"]}"'
    request = urllib.request.Request(base + path, headers={"Authorization": auth}, method=method)
    with urllib.request.urlopen(request, timeout=30) as response:
        content = response.read()
    return json.loads(content) if content else None


for item in call("GET", f"/Items?userId={user}&recursive=true&filters=IsFavorite")["Items"]:
    call("DELETE", f"/UserFavoriteItems/{item['Id']}?userId={user}")
for item in call("GET", f"/Items?userId={user}&recursive=true&includeItemTypes=BoxSet")["Items"]:
    call("DELETE", f"/Items/{item['Id']}")
