import gzip
import hashlib
import hmac
import ipaddress
import json
import os
import secrets
import sqlite3
import time
from contextlib import contextmanager
from pathlib import Path

import click
from flask import Flask, Response, abort, render_template, request
from nacl.public import PrivateKey, PublicKey, SealedBox
from werkzeug.exceptions import HTTPException

os.umask(0o077)
app = Flask(__name__)
app.config.update(MAX_CONTENT_LENGTH=32768, MAX_FORM_MEMORY_SIZE=32768)
ROOT = Path(os.environ.get("JAN_DATA", app.instance_path))
ORIGIN = os.getenv("JAN_ORIGIN", "").rstrip("/")
TOPICS = ("Bribery", "Misuse of funds", "Abuse of power", "Procurement", "Other")


@contextmanager
def database():
    db = sqlite3.connect(ROOT / "reports.db")
    db.row_factory = sqlite3.Row
    db.execute("PRAGMA secure_delete=ON")
    try:
        with db:
            yield db
    finally:
        db.close()


@app.cli.command("keygen")
@click.argument("destination", type=click.Path(path_type=Path))
def keygen(destination):
    """Generate on the reviewer's private machine."""
    key = PrivateKey.generate()
    with destination.open("xb") as out:
        out.write(bytes(key))
    click.echo(bytes(key.public_key).hex())


@app.cli.command("init")
@click.argument("public")
def init(public):
    ROOT.mkdir(mode=0o700, parents=True, exist_ok=True)
    raw = bytes(PublicKey(bytes.fromhex(public)))
    if not (ROOT / "salt").exists():
        with (ROOT / "salt").open("xb") as out:
            out.write(secrets.token_bytes(32))
    path = ROOT / "public"
    if path.exists():
        if path.read_bytes() != raw:
            raise click.ClickException("Public key mismatch")
    else:
        with path.open("xb") as out:
            out.write(raw)
    with database() as db:
        db.executescript("""
        CREATE TABLE IF NOT EXISTS reports(
          id INTEGER PRIMARY KEY AUTOINCREMENT, receipt TEXT UNIQUE,
          body BLOB, title TEXT, summary TEXT, published TEXT, topic TEXT);
        CREATE TABLE IF NOT EXISTS limits(bucket TEXT PRIMARY KEY, expires INTEGER, hits INTEGER);
        CREATE INDEX IF NOT EXISTS register_order ON reports(published DESC,id DESC)
          WHERE published IS NOT NULL;
        CREATE INDEX IF NOT EXISTS expiry ON limits(expires);
        """)


@app.cli.command("review")
@click.argument("key", type=click.Path(exists=True, path_type=Path))
def review(key):
    """Run against a consistent database snapshot on a trusted machine."""
    box = SealedBox(PrivateKey(key.read_bytes()))
    with database() as db:
        for row in db.execute("SELECT id,body FROM reports WHERE body IS NOT NULL"):
            click.echo(
                f"{row['id']} {json.dumps(json.loads(box.decrypt(row['body'])))}"
            )


@app.cli.command("publish")
@click.argument("number", type=int)
@click.option("--topic", type=click.Choice(TOPICS), required=True)
@click.option("--title", prompt=True)
@click.option("--summary", prompt=True)
@click.confirmation_option(
    prompt="Verified and checked for identifying details? Publish and erase original?"
)
def publish(number, topic, title, summary):
    if not (1 <= len(title.strip()) <= 120 and 1 <= len(summary.strip()) <= 3000):
        raise click.ClickException("Invalid title or summary length")
    with database() as db:
        if not db.execute(
            """UPDATE reports SET title=?,summary=?,topic=?,published=date('now'),
                          body=NULL WHERE id=? AND body IS NOT NULL""",
            (title, summary, topic, number),
        ).rowcount:
            raise click.ClickException("No pending report")


@app.cli.command("remove")
@click.argument("number", type=int)
@click.confirmation_option(prompt="Permanently remove this report?")
def remove(number):
    with database() as db:
        if not db.execute("DELETE FROM reports WHERE id=?", (number,)).rowcount:
            raise click.ClickException("Unknown report")


@app.before_request
def protect():
    local = request.host.split(":")[0] in ("localhost", "127.0.0.1")
    if ORIGIN:
        if not ORIGIN.startswith("https://") or ORIGIN != "https://" + request.host:
            abort(400)
    elif not local:
        abort(400)
    if request.method == "POST" and request.endpoint in ("report", "track"):
        if request.headers.get("Origin") != (ORIGIN or request.host_url.rstrip("/")):
            abort(403)
        if request.mimetype != "application/x-www-form-urlencoded":
            abort(415)
        # A rotating, keyed address digest is shared across workers via SQLite.
        address = request.remote_addr
        if ORIGIN:
            # Only a loopback TLS proxy that overwrites this header is supported.
            if address != "127.0.0.1" or not request.is_secure:
                abort(403)
            try:
                address = str(
                    ipaddress.ip_address(request.headers.get("X-Real-IP", ""))
                )
            except ValueError:
                abort(400)
        now = int(time.time())
        slot = now // 900
        digest = hashlib.blake2b(
            f"{slot}:{address}".encode(), key=(ROOT / "salt").read_bytes()
        ).hexdigest()
        with database() as db:
            db.execute("DELETE FROM limits WHERE expires<=?", (now,))
            hits = db.execute(
                """INSERT INTO limits VALUES(?,?,1)
                ON CONFLICT(bucket) DO UPDATE SET hits=hits+1 RETURNING hits""",
                (request.path + digest, (slot + 1) * 900),
            ).fetchone()[0]
        if hits > (5 if request.path == "/report" else 30):
            abort(429)


@app.after_request
def harden(response):
    response.headers.update(
        {
            "Content-Security-Policy": "default-src 'none'; style-src 'self'; img-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'",
            "X-Content-Type-Options": "nosniff",
            "Referrer-Policy": "same-origin",
            "Permissions-Policy": "camera=(), microphone=(), geolocation=()",
            "Cache-Control": "no-store",
        }
    )
    if request.endpoint in ("static", "art") and response.status_code in (200, 304):
        response.headers["Cache-Control"] = "public, max-age=3600"
    if ORIGIN:
        response.headers["Strict-Transport-Security"] = "max-age=31536000"
    return response


# Compress the public illustration once per worker. Private responses stay uncompressed.
ART = Path(app.static_folder, "civic.svg").read_bytes()
COMPRESSED_ART = gzip.compress(ART, mtime=0)


@app.get("/civic.svg")
def art():
    compressed = request.accept_encodings["gzip"] > 0
    response = Response(COMPRESSED_ART if compressed else ART, mimetype="image/svg+xml")
    if compressed:
        response.headers["Content-Encoding"] = "gzip"
    response.vary.add("Accept-Encoding")
    response.add_etag()
    return response.make_conditional(request)


@app.errorhandler(sqlite3.Error)
@app.errorhandler(OSError)
@app.errorhandler(HTTPException)
def problem(error):
    status = error.code if isinstance(error, HTTPException) else 503
    message = {
        403: "Open a fresh form on this site. Cross-site submissions are blocked.",
        404: "This page could not be found.",
        413: "Your submission is too long. Shorten the text and try again.",
        429: "Too many attempts from this network. Please wait before trying again.",
        503: "The service is temporarily unavailable. Please try again later.",
    }.get(status, "We could not complete this request.")
    headers = {}
    if status == 429:
        headers["Retry-After"] = str(900 - int(time.time()) % 900)
    return (
        render_template("problem.html", status=status, message=message),
        status,
        headers,
    )


@app.get("/")
def home():
    return render_template("home.html")


@app.get("/register")
def register():
    page = max(1, min(request.args.get("page", 1, type=int), 1000000))
    with database() as db:
        rows = db.execute(
            """SELECT title,summary,topic,published FROM reports
          WHERE published IS NOT NULL ORDER BY published DESC,id DESC LIMIT 11 OFFSET ?""",
            ((page - 1) * 10,),
        ).fetchall()
    return render_template("register.html", rows=rows, page=page)


def fingerprint(code):
    return hashlib.sha256(code.encode()).hexdigest()


@app.route("/report", methods=["GET", "POST"])
def report():
    if request.method == "GET":
        return render_template("form.html", topics=TOPICS, nonce=secrets.token_hex(16))
    topic, area, story, consent = (
        request.form.get(k, "").strip() for k in ("topic", "area", "story", "consent")
    )
    nonce = request.form.get("nonce") or secrets.token_hex(16)
    if len(nonce) != 32 or not nonce.isascii() or not nonce.isalnum():
        abort(400)
    errors = []
    if topic not in TOPICS:
        errors.append("Choose a category.")
    if len(area) > 80:
        errors.append("Shorten the location to 80 characters.")
    if not 40 <= len(story) <= 2000:
        errors.append("Use 40–2,000 characters after trimming blank space.")
    if consent != "yes":
        errors.append("Confirm your consent before submitting.")
    if errors:
        return render_template(
            "form.html", topics=TOPICS, nonce=nonce, errors=errors
        ), 422
    box = SealedBox(PublicKey((ROOT / "public").read_bytes()))
    plaintext = json.dumps([topic, area, story], ensure_ascii=False).encode()
    body = box.encrypt(plaintext)
    # A browser retry of the same form returns the same receipt without a plaintext lookup.
    code = hmac.digest(
        (ROOT / "salt").read_bytes(), b"receipt:" + nonce.encode() + plaintext, "sha256"
    )[:16].hex()
    with database() as db:
        db.execute(
            "INSERT INTO reports(receipt,body) VALUES(?,?) ON CONFLICT(receipt) DO NOTHING",
            (fingerprint(code), body),
        )
    return render_template("status.html", code=code), 201


@app.route("/track", methods=["GET", "POST"])
def track():
    status = None
    if request.method == "POST":
        code = request.form.get("code", "").strip().lower()
        with database() as db:
            row = db.execute(
                "SELECT published FROM reports WHERE receipt=?", (fingerprint(code),)
            ).fetchone()
        status = (
            "No matching report. Check the code. Removed reports no longer appear."
            if not row
            else ("Published" if row[0] else "Awaiting review")
        )
    return render_template("status.html", status=status)
