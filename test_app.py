import re

import pytest

import app

ORIGIN = {"Origin": "http://localhost"}
FORM = {
    "topic": "Bribery",
    "story": "This synthetic incident must never appear in the public register.",
    "consent": "yes",
}


@pytest.fixture
def client(monkeypatch, tmp_path):
    monkeypatch.setattr(app, "ROOT", tmp_path)
    monkeypatch.setattr(app, "ORIGIN", "")
    runner = app.app.test_cli_runner()
    pub = runner.invoke(args=["keygen", str(tmp_path / "test.key")]).output.strip()
    for _ in range(2):
        assert runner.invoke(args=["init", pub]).exit_code == 0
    return app.app.test_client()


def test_lifecycle(client):
    result = client.post("/report", headers=ORIGIN, data=FORM)
    assert result.status_code == 201
    code = re.search(rb"<code>([a-f0-9]{32})</code>", result.data)[1]
    raw = (app.ROOT / "reports.db").read_bytes()
    assert FORM["story"].encode() not in raw and code not in raw

    def status():
        return client.post("/track", headers=ORIGIN, data={"code": code.decode()}).data

    assert b"Awaiting review" in status()
    assert b"No summaries" in client.get("/register").data
    runner = app.app.test_cli_runner()
    assert (
        FORM["story"]
        in runner.invoke(args=["review", str(app.ROOT / "test.key")]).output
    )
    args = [
        "publish",
        "1",
        "--topic",
        "Other",
        "--title",
        "Test",
        "--summary",
        "<script>test</script>",
        "--yes",
    ]
    assert runner.invoke(args=args).exit_code == 0
    assert runner.invoke(args=args).exit_code != 0
    html = client.get("/register").data
    assert b"&lt;script&gt;" in html and FORM["story"].encode() not in html
    assert b"Published" in status()
    assert runner.invoke(args=["remove", "1", "--yes"]).exit_code == 0
    assert b"No matching" in status()


def test_limits(client):
    for i in range(6):
        assert client.post("/report", data=FORM, headers=ORIGIN).status_code == (
            201 if i < 5 else 429
        )


def test_boundaries(client):
    assert client.post("/report", data=FORM).status_code == 403
    assert (
        client.post(
            "/report", data=FORM, headers={"Origin": "https://example.org"}
        ).status_code
        == 403
    )
    assert client.get("/", base_url="http://evil.example").status_code == 400
    assert client.post("/report", json=FORM, headers=ORIGIN).status_code == 415
    for change in [
        {"topic": "invalid"},
        {"story": "short"},
        {"consent": ""},
        {"area": "a" * 81},
    ]:
        assert (
            client.post("/report", data=FORM | change, headers=ORIGIN).status_code
            == 422
        )
    assert (
        client.post("/track", data={"code": "a" * 33000}, headers=ORIGIN).status_code
        == 413
    )
    headers = client.get("/").headers
    assert "frame-ancestors 'none'" in headers["Content-Security-Policy"]
    assert headers["Cache-Control"] == "no-store"


def test_tls_proxy(client, monkeypatch):
    origin = "https://reports.example"
    monkeypatch.setattr(app, "ORIGIN", origin)

    def send(headers):
        return client.post(
            "/report", base_url=origin, headers={"Origin": origin, **headers}, data=FORM
        )

    assert send({}).status_code == 400
    assert send({"X-Real-IP": "192.0.2.2"}).status_code == 201
    assert client.get("/", base_url=origin).headers["Strict-Transport-Security"]


def test_retries_and_cache(client):
    data = FORM | {"nonce": "a" * 32}
    first = client.post("/report", headers=ORIGIN, data=data)
    retry = client.post("/report", headers=ORIGIN, data=data)
    assert first.status_code == 201 and first.data == retry.data
    with app.database() as db:
        assert db.execute("SELECT count(*) FROM reports").fetchone()[0] == 1
    compressed = client.get("/civic.svg", headers={"Accept-Encoding": "gzip"})
    assert app.gzip.decompress(compressed.data) == app.ART
    assert len(compressed.data) < len(app.ART) // 2
    assert "public" in compressed.headers["Cache-Control"]
    assert first.headers["Cache-Control"] == "no-store"
