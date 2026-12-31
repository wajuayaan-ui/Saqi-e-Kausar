"""Puts the server on Cloudflare and connects the Telegram bot to it.

The logs of this repository are public: no name, message or secret is ever printed.
"""
import hashlib
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request

NEED = ("CLOUDFLARE_API_TOKEN", "DASHBOARD_PASSWORD", "TELEGRAM_BOT_TOKEN", "TELEGRAM_CHAT_ID")
S = {k: os.environ.get(k, "").strip() for k in NEED}
CF = "https://api.cloudflare.com/client/v4"
NAME = "saqi-e-kausar"


def stop(text):
    print(f"::error::{text}")
    sys.exit(1)


def ask(url, data=None, method=None, token=None):
    head = {"Content-Type": "application/json", "User-Agent": NAME}
    if token:
        head["Authorization"] = "Bearer " + token
    r = urllib.request.Request(url, None if data is None else json.dumps(data).encode(), head, method=method)
    try:
        with urllib.request.urlopen(r, timeout=40) as a:
            return a.status, json.load(a)
    except urllib.error.HTTPError as e:
        return e.code, {}
    except (OSError, ValueError):
        return 0, {}


def telegram(method, **data):
    for wait in (0, 5, 15, 30):  # a short network problem is not a reason to fail
        time.sleep(wait)
        code, o = ask(f"https://api.telegram.org/bot{S['TELEGRAM_BOT_TOKEN']}/{method}", data)
        if code not in (0, 429) and code < 500:
            break
    if code != 200:
        stop(f"Telegram answered {code} to {method}")
    return o["result"]


missing = [k for k in NEED if not S[k]]
if missing:
    print("::notice::The server is not set up yet. Missing secrets: " + ", ".join(missing))
    sys.exit(0)
if len(S["DASHBOARD_PASSWORD"]) < 12:
    stop("DASHBOARD_PASSWORD is too short. Use 12 characters or more.")

token = S["CLOUDFLARE_API_TOKEN"]
code, o = ask(f"{CF}/accounts", token=token)
if code != 200 or not o.get("result"):
    stop(f"Cloudflare did not accept CLOUDFLARE_API_TOKEN ({code}). Make it again with the template Edit Cloudflare Workers.")
if len(o["result"]) > 1:
    stop("The Cloudflare token opens more than one account. Make it for one account only.")
account = o["result"][0]["id"]
print("::add-mask::" + account)

code, o = ask(f"{CF}/accounts/{account}/workers/subdomain", token=token)
sub = (o.get("result") or {}).get("subdomain")
if not sub:
    want = "saqi" + hashlib.sha256(account.encode()).hexdigest()[:8]
    code, o = ask(f"{CF}/accounts/{account}/workers/subdomain", {"subdomain": want}, "PUT", token)
    sub = (o.get("result") or {}).get("subdomain") or stop(f"Cloudflare could not make the workers.dev address ({code}).")
url = f"https://{NAME}.{sub}.workers.dev"

env = {k: v for k, v in os.environ.items() if k not in NEED}
env.update(CLOUDFLARE_API_TOKEN=token, CLOUDFLARE_ACCOUNT_ID=account, WRANGLER_SEND_METRICS="false", CI="true")
keep = json.dumps({k: S[k] for k in NEED[1:]})
for args, data in ((["deploy"], None), (["secret", "bulk"], keep)):
    r = subprocess.run(["npx", "wrangler", *args], cwd="server", env=env, input=data, text=True, capture_output=True)
    if r.returncode:
        out = r.stdout + r.stderr
        for v in S.values():
            out = out.replace(v, "***")
        print(out[-3000:])
        stop("wrangler " + args[0] + " failed")

for _ in range(36):
    if ask(url + "/health")[1].get("ok"):
        break
    time.sleep(5)
else:
    stop("The server is up but does not answer yet. Run this again in a few minutes.")

new = telegram("getWebhookInfo").get("url") != url + "/telegram"
telegram("setWebhook", url=url + "/telegram", allowed_updates=["message"], max_connections=10,
         secret_token=hashlib.sha256((S["TELEGRAM_BOT_TOKEN"] + ":webhook").encode()).hexdigest())
if new:
    telegram("sendMessage", chat_id=S["TELEGRAM_CHAT_ID"], text="The Saqi-e-Kausar server is live. Feedback now comes here at once.\n\n"
             f"Your private dashboard, with Announcements, Feedback, Suggestions and Installs:\n{url}/dashboard\n\nOpen it with the password you put in DASHBOARD_PASSWORD.")
# The live server must refuse strangers and nonsense.
checks = [("/api/install", {"id": "x"}, 400), ("/api/feedback", {"text": ""}, 400), ("/api/suggest", {"text": ""}, 400), ("/telegram", {"update_id": 1}, 403)]
if new:
    checks.append(("/api/feedback", {"text": "This is a test. If you can read it, feedback from the app works. You can delete it in the dashboard.",
                                     "contact": "", "version": "test", "phone": "GitHub"}, 200))
for path, data, want in checks:
    got = ask(url + path, data)[0]
    print(path, got)
    if got != want:
        stop(f"{path} answered {got} instead of {want}")
# Cloudflare needs a moment to switch to the new version everywhere.
for _ in range(24):
    code, news = ask(url + "/api/news")
    if code == 200:
        break
    time.sleep(5)
print("/api/news", code)
if code != 200 or "every" not in news:
    stop("/api/news does not work")
hook = telegram("getWebhookInfo")
print("Waiting at Telegram:", hook.get("pending_update_count"), "| last problem:", hook.get("last_error_message", "none"))
print("::notice::Live at " + url)
