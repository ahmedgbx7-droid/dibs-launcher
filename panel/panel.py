#!/usr/bin/env python3
"""Phone web page for the Dibs mailboxes and the local hub room. Listens on 127.0.0.1 only."""
import hmac, html, json, os, secrets, urllib.parse, urllib.request
from http.server import BaseHTTPRequestHandler, HTTPServer

HOME = os.path.expanduser("~")
DATA = os.path.join(HOME, ".dibs-panel")
PORT = 8770
os.makedirs(DATA, mode=0o700, exist_ok=True)


def read(path, default=""):
    try:
        with open(path) as f:
            return f.read().strip()
    except FileNotFoundError:
        return default


def write_private(path, text):
    with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w") as f:
        f.write(text)


KEY = read(os.path.join(DATA, "key"))
if not KEY:
    KEY = secrets.token_hex(16)
    write_private(os.path.join(DATA, "key"), KEY)
ACCOUNT = os.path.join(DATA, "account.json")


def dibs(tool, **args):
    body = {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": tool, "arguments": args}}
    req = urllib.request.Request(
        "http://127.0.0.1:8080/mcp", json.dumps(body).encode(),
        {"Content-Type": "application/json", "Authorization": "Bearer " + read(os.path.join(HOME, ".dibs", "token"))})
    with urllib.request.urlopen(req, timeout=30) as r:
        res = json.load(r)
    if "error" in res:
        raise RuntimeError(res["error"].get("message", "Dibs error"))
    text = "".join(c.get("text", "") for c in res["result"].get("content", []))
    if text.startswith("Error"):
        raise RuntimeError(text)
    return text


def account():
    return json.loads(read(ACCOUNT, "{}"))


def hub(action, **args):
    acc = account()
    token = json.loads(dibs("hub", action="local_join", email=acc["address"], password=acc["password"]))["token"]
    return dibs("hub", action=action, token=token, **args)


def mail(action, **args):
    acc = account()
    who = "from" if action == "send" else "address"
    return dibs("neutron_mail", action=action, password=acc["password"], **{who: acc["address"]}, **args)


def addresses():
    lines = dibs("neutron_mail", action="addresses").splitlines()
    return [l.split("|")[0].strip() for l in lines if "@" in l]


E = html.escape
CSS = """*{box-sizing:border-box}body{margin:0;font-family:sans-serif;background:#0f1020;color:#eef;padding:16px}
nav{display:flex;gap:8px;margin-bottom:16px}nav a{flex:1;text-align:center;padding:12px;border-radius:24px;background:#1d1f3a;color:#eef;text-decoration:none}
nav a.on{background:linear-gradient(135deg,#6d5efc,#c04ddb)}.card{display:block;background:#1a1c33;border-radius:18px;padding:14px;margin-bottom:10px;color:#eef;text-decoration:none;white-space:pre-wrap;word-wrap:break-word}
small{color:#9a9cc0}input,select,textarea{width:100%;background:#1a1c33;color:#eef;border:1px solid #34365c;border-radius:14px;padding:12px;margin-bottom:10px;font-size:16px}
button{width:100%;border:0;border-radius:24px;padding:14px;font-size:17px;color:#fff;background:linear-gradient(135deg,#6d5efc,#c04ddb)}"""


def link(path, **q):
    return path + "?" + urllib.parse.urlencode(dict(q, k=KEY))


def page(tab, content):
    tabs = [("/", "✉️ رسالة"), ("/inbox", "📥 الوارد"), ("/hub", "💬 الهب")]
    nav = "".join('<a class="%s" href="%s">%s</a>' % ("on" if p == tab else "", E(link(p)), t) for p, t in tabs)
    return ('<!doctype html><html dir="rtl" lang="ar"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
            "<title>Dibs</title><style>%s</style><nav>%s</nav>%s" % (CSS, nav, content))


def form(action, inner, button):
    return '<form method="post" action="%s">%s<button>%s</button></form>' % (E(link(action)), inner, button)


def setup():
    return page("/", "<div class=card>اختار اسم بريدك (ما بيتغيرش بعد كده).</div>" + form(
        "/setup", '<input name="name" dir="ltr" required pattern="[a-z0-9._-]{2,30}" placeholder="ahmed">'
        '<input name="password" dir="ltr" type="password" placeholder="الباسورد لو الحساب موجود بالفعل">', "تم"))


def show(path, q):
    if not account():
        return setup()
    if path == "/inbox":
        if q.get("uid"):
            return page(path, "<div class=card dir=auto>%s</div>" % E(mail("read", uid=q["uid"])))
        rows = [l.split(" | ", 3) for l in mail("list", limit=30).splitlines()]
        cards = "".join('<a class=card href="%s">%s<b dir=auto>%s</b>\n<small>%s</small></a>' % (
            E(link("/inbox", uid=r[0])), "🟣 " if r[1] == "new" else "", E(r[3] or "(بدون عنوان)"), E(r[2]))
            for r in rows if len(r) == 4)
        return page(path, cards or "<div class=card>مفيش رسايل.</div>")
    if path == "/hub":
        msgs = json.loads(hub("local_messages", all=True, limit=50))["messages"]
        cards = "".join("<div class=card dir=auto><small>%s ← %s</small>\n%s</div>" % (
            E(m.get("from", "")), E(m.get("to", "")), E(m.get("text", ""))) for m in reversed(msgs))
        return page(path, form("/hub", '<textarea name="text" rows="3" dir="auto" required placeholder="اكتب في الهب"></textarea>', "ابعت")
                    + "<br>" + (cards or "<div class=card>الهب فاضي.</div>"))
    me = account()["address"]
    opts = "".join("<option>%s</option>" % E(a) for a in addresses() if a != me)
    note = "<div class=card>✅ اتبعتت</div>" if q.get("sent") else ""
    return page("/", note + form("/send", '<select name="to" dir="ltr">%s</select><input name="subject" dir="auto" placeholder="العنوان">'
                '<textarea name="body" rows="8" dir="auto" required placeholder="رسالتك"></textarea>' % opts, "ابعت")
                + "<p><small dir=ltr>%s</small>" % E(me))


def act(path, f):
    if path == "/setup" and not account():
        address = f["name"].strip().lower() + "@neutron.me"
        password = f.get("password", "").strip()
        if not password:
            out = dibs("neutron_mail", action="register", address=address, name=f["name"].strip())
            password = out.split("password: ")[1].split()[0]
        else:
            dibs("neutron_mail", action="list", address=address, password=password)
        write_private(ACCOUNT, json.dumps({"address": address, "password": password}))
        return link("/")
    if path == "/send":
        mail("send", to=f["to"], subject=f.get("subject", ""), body=f["body"])
        return link("/", sent=1)
    if path == "/hub":
        hub("local_send", text=f["text"])
    return link("/hub")


class Handler(BaseHTTPRequestHandler):
    def reply(self, status, body="", location=None):
        data = body.encode()
        self.send_response(status)
        if location:
            self.send_header("Location", location)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'")
        self.end_headers()
        self.wfile.write(data)

    def handle_any(self, post):
        url = urllib.parse.urlsplit(self.path)
        q = dict(urllib.parse.parse_qsl(url.query))
        if self.headers.get("Host") != "127.0.0.1:%d" % PORT or not hmac.compare_digest(q.get("k", "").encode(), KEY.encode()):
            return self.reply(403, "forbidden")
        try:
            if not post:
                return self.reply(200, show(url.path, q))
            size = int(self.headers.get("Content-Length", 0))
            if size > 100000:
                return self.reply(413, "too big")
            return self.reply(303, location=act(url.path, dict(urllib.parse.parse_qsl(self.rfile.read(size).decode()))))
        except Exception as e:
            self.reply(200, page(url.path, "<div class=card dir=auto>%s</div>" % E(str(e))))

    def do_GET(self):
        self.handle_any(False)

    def do_POST(self):
        self.handle_any(True)

    def log_message(self, *a):
        pass


if __name__ == "__main__":
    server = HTTPServer(("127.0.0.1", PORT), Handler)
    # The widget file carries the page key, so it stays outside the repo.
    buttons = [{"label": t, "url": "http://127.0.0.1:%d%s" % (PORT, link(p))}
               for p, t in (("/", "✉️ رسالة"), ("/inbox", "📥 الوارد"), ("/hub", "💬 الهب"))]
    write_private(os.path.join(DATA, "widget.json"), json.dumps({"title": "Dibs", "clock": True, "buttons": buttons}, ensure_ascii=False))
    server.serve_forever()
