import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

target, message_id, x32, x64 = sys.argv[1:5]
api = f"https://api.telegram.org/bot{os.environ['TELEGRAM_BOT_TOKEN']}/"


def call(method, params=None):
    req = urllib.request.Request(api + method, data=urllib.parse.urlencode(params or {}).encode())
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return json.loads(r.read())
    except urllib.error.HTTPError as e:
        return json.loads(e.read() or b"{}")


name = target.lstrip("@")
markup = {"inline_keyboard": [[
    {"text": "Скачать x32", "url": f"https://t.me/{name}/{x32}"},
    {"text": "Скачать x64", "url": f"https://t.me/{name}/{x64}"},
]]}
r = call("editMessageReplyMarkup", {"chat_id": target, "message_id": message_id, "reply_markup": json.dumps(markup, ensure_ascii=False)})
print("edit", r.get("ok"), r.get("description", ""))
if not r.get("ok"):
    sys.exit(1)
