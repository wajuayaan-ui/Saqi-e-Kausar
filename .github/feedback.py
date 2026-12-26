"""Passes feedback from the Telegram bot to the developer, and the developer's replies back.

The logs of this repository are public, so only counts are printed: never a name, a message or the token.
"""
import json
import os
import sys
import urllib.error
import urllib.request

TOKEN = os.environ.get("TELEGRAM_BOT_TOKEN", "").strip()
OWNER = os.environ.get("TELEGRAM_CHAT_ID", "").strip()
API = os.environ.get("TELEGRAM_API", "https://api.telegram.org")
MAX_PER_PERSON = 10
HELLO = ("Assalamu alaikum! Thank you for using Saqi-e-Kausar.\n\n"
         "Write your feedback here: a mistake in a quote, a problem, or an idea. Screenshots are welcome too.")
THANKS = "Thank you! Your message is with the developer. A reply will come here."


class Refused(Exception):
    pass


def call(method, **data):
    request = urllib.request.Request(f"{API}/bot{TOKEN}/{method}", json.dumps(data).encode(), {"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(request, timeout=40) as r:
            return json.load(r)["result"]
    except urllib.error.HTTPError as e:
        raise Refused(f"{method}: Telegram answered {e.code}") from None
    except (OSError, ValueError, KeyError):
        raise Refused(f"{method}: no connection to Telegram") from None


def person_in(text):
    """The number after #u in the first lines of a message this script wrote."""
    for word in (text or "")[:200].split():
        if word.startswith("#u") and word[2:].isdigit():
            return int(word[2:])
    return None


def from_owner(m):
    to = m.get("reply_to_message") or {}
    person = person_in(to.get("text")) if (to.get("from") or {}).get("is_bot") else None
    if person is None:
        if not (m.get("text") or "").startswith("/start"):
            call("sendMessage", chat_id=OWNER, text="To answer someone, swipe their message and reply to it.")
        return 0
    try:
        call("copyMessage", chat_id=person, from_chat_id=OWNER, message_id=m["message_id"])
    except Refused:
        call("sendMessage", chat_id=OWNER, text="Could not send this reply. The person may have blocked the bot.")
        return 0
    call("sendMessage", chat_id=OWNER, text="Reply sent.")
    return 1


def from_user(m):
    who = m["from"]
    name = " ".join(filter(None, [who.get("first_name"), who.get("last_name")]))[:80]
    if who.get("username"):
        name += " (@" + who["username"] + ")"
    head = f"#u{who['id']}\nFeedback from {name}"
    if m.get("text"):
        call("sendMessage", chat_id=OWNER, text=f"{head}\n\n{m['text']}"[:4096], link_preview_options={"is_disabled": True})
    else:
        note = call("sendMessage", chat_id=OWNER, text=head)
        call("copyMessage", chat_id=OWNER, from_chat_id=m["chat"]["id"], message_id=m["message_id"],
             reply_parameters={"message_id": note["message_id"]})


def main():
    if not TOKEN or not OWNER:
        print("::notice::Feedback is off: TELEGRAM_BOT_TOKEN or TELEGRAM_CHAT_ID is not set.")
        return 0
    if os.environ.get("GITHUB_EVENT_NAME") in ("push", "workflow_dispatch"):
        call("sendMessage", chat_id=OWNER, text="Saqi-e-Kausar feedback is connected. Messages from users will come here.")
    updates = call("getUpdates", limit=100, timeout=0, allowed_updates=["message"])
    done, passed, replies, seen, thank = None, 0, 0, {}, set()
    try:
        for u in updates:
            m = u.get("message") or {}
            who = m.get("from") or {}
            if (m.get("chat") or {}).get("type") == "private" and not who.get("is_bot"):
                if str(who["id"]) == OWNER:
                    replies += from_owner(m)
                elif (m.get("text") or "").startswith("/start"):
                    try:
                        call("sendMessage", chat_id=who["id"], text=HELLO)
                    except Refused:
                        pass
                else:
                    seen[who["id"]] = seen.get(who["id"], 0) + 1
                    if seen[who["id"]] <= MAX_PER_PERSON:
                        from_user(m)
                        passed += 1
                        thank.add(who["id"])
            done = u["update_id"]
    finally:
        # Telegram forgets what was handled. Anything after a failure stays for the next run.
        if done is not None:
            call("getUpdates", offset=done + 1, limit=1, timeout=0, allowed_updates=["message"])
    for person in thank:
        try:
            call("sendMessage", chat_id=person, text=THANKS)
        except Refused:
            pass
    print(f"Feedback passed on: {passed}. Replies sent: {replies}.")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Refused as e:
        print(f"::error::{e}")
        sys.exit(1)
