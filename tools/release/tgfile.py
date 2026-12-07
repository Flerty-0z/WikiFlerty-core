import json
import os
import sys
import time
import urllib.parse
import urllib.request

token = os.environ["TELEGRAM_BOT_TOKEN"]
owner = os.environ["OWNER"]
channel = sys.argv[1]
ids = [int(x) for x in sys.argv[2].split(",") if x.strip()]
out = sys.argv[3]
api = f"https://api.telegram.org/bot{token}/"
os.makedirs(out, exist_ok=True)


def call(method, params):
    req = urllib.request.Request(api + method, data=urllib.parse.urlencode(params).encode())
    for attempt in range(5):
        try:
            with urllib.request.urlopen(req, timeout=120) as r:
                return json.loads(r.read())
        except urllib.error.HTTPError as e:
            return json.loads(e.read() or b"{}")
        except OSError:
            time.sleep(3 + attempt * 3)
    return {}


def fetch(url):
    for attempt in range(5):
        try:
            with urllib.request.urlopen(url, timeout=300) as d:
                return d.read()
        except OSError:
            time.sleep(3 + attempt * 3)
    return None


for mid in ids:
    r = call("forwardMessage", {"chat_id": owner, "from_chat_id": channel, "message_id": mid, "disable_notification": "true"})
    if not r.get("ok"):
        print(mid, "skip", r.get("description", "")[:60])
        continue
    m = r["result"]
    call("deleteMessage", {"chat_id": owner, "message_id": m["message_id"]})
    meta = {"id": mid, "text": m.get("text") or m.get("caption") or ""}
    f = m.get("document") or m.get("video") or m.get("audio") or (m.get("photo") or [None])[-1]
    if f:
        meta["name"] = f.get("file_name") or f"{mid}.bin"
        meta["size"] = f.get("file_size")
        g = call("getFile", {"file_id": f["file_id"]})
        if g.get("ok"):
            data = fetch(f"https://api.telegram.org/file/bot{token}/{g['result']['file_path']}")
            if data is not None:
                open(os.path.join(out, f"{mid}_" + os.path.basename(meta["name"])), "wb").write(data)
            meta["got"] = data is not None
        else:
            meta["got"] = False
    json.dump(meta, open(os.path.join(out, f"{mid}.json"), "w"), ensure_ascii=False)
    print(mid, "file" if f else "text", "ok" if meta.get("got", True) else "too big")
