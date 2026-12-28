"""Browser smoke test. Runs against a fresh, temporary, loopback-only SQLite server."""
import hashlib, json
import os
import secrets
import shutil
import subprocess
import tempfile
from pathlib import Path
from playwright.sync_api import sync_playwright, expect


def exercise(folder, url, key, agent_key):
    with sync_playwright() as pw:
        browser = pw.chromium.launch_persistent_context(str(Path(folder, "profile")), executable_path=shutil.which("chromium"))
        api = pw.request.new_context(base_url=url)
        user = api.post("/v1/auth/anonymous").json()
        auth = {"Authorization": "Bearer " + user["accessToken"]}
        for city, category, story in [
            ("Bhopal", "Hospital", "A fictional clinic asked for an additional fee for a free appointment."),
            ("Mumbai", "Public works", "In this example, a desk marked <b>office</b> charged a fee for a free service."),
            ("Delhi", "Government office", "At a fictional permit office, a clerk asked for a second payment to process an application and offered no receipt."),
        ]:
            data = dict(city=city, category=category, body=story, whenText="Today")
            if city == "Mumbai":
                photo = Path(folder, "sample.jpg").read_bytes()
                media = api.post("/v1/media", headers=auth, multipart={
                    "file": {"name": "example.jpg", "mimeType": "image/jpeg", "buffer": photo}})
                assert media.ok, media.status
                data["mediaId"] = media.json()["mediaId"]
            if city == "Delhi":
                data.update(office="Permit counter", amount="250")
            res = api.post("/v1/reports", headers=auth, data=data)
            assert res.ok, res.status

        t = browser.new_page()
        t.set_viewport_size({"width":1280, "height":940})
        errors = []
        t.on("pageerror", lambda error: errors.append(str(error)))
        t.set_default_timeout(8_000)
        key_paths = []
        t.on("request", lambda req: key_paths.append(req.url) if "x-admin-key" in req.headers else None)

        def check(name):
            assert not errors, errors
            assert t.evaluate("document.documentElement.scrollWidth<=innerWidth && !sessionStorage.length && !localStorage.length"), name
            if os.getenv("DESK_SCREENSHOTS"):
                t.mouse.move(1, 1)
                t.screenshot(path=Path(os.environ["DESK_SCREENSHOTS"], name + ".png"))
        def login():
            t.fill("#key", key)
            t.click("#open")
            t.wait_for_selector(".entry")
        t.goto(url+"/admin")
        t.wait_for_selector("#open:enabled")
        check("login")
        cdp=t.context.new_cdp_session(t)
        assert not cdp.send("Page.getAppManifest")["errors"]
        assert not cdp.send("Page.getInstallabilityErrors")["installabilityErrors"]
        t.set_viewport_size({"width":390,"height":844})
        check("mobile-login")
        login()
        t.wait_for_selector("#counts strong")
        check("mobile")
        t.click(".entry")
        check("single")
        t.set_viewport_size({"width":1280,"height":940})
        t.evaluate("window.scrollTo(0, 0)")
        check("desktop")
        t.set_viewport_size({"width":320,"height":700})
        t.click("#back")
        check("narrow")
        t.emulate_media(color_scheme="dark")
        t.set_viewport_size({"width":390,"height":844})
        t.click(".entry")
        check("night")
        t.click(".controls .primary")
        check("publish")
        t.click("#decision button[type=button]")
        t.click(".controls button:first-child")
        t.click("#decision button:last-child")
        assert t.locator("#decision select").evaluate("s=>!s.validity.valid")
        t.select_option("#decision select", "privacy")
        t.click("#decision button:last-child")
        expect(t.locator("#message")).to_contain_text("#3 updated")
        expect(t.locator(".entry")).to_have_count(2)
        history = api.get("/v1/me/reports", headers=auth).json()
        assert history[0]["reason"] == "privacy"
        appeal = api.post("/v1/me/reports/3/appeal", headers=auth, data={"revision": history[0]["revision"]})
        assert appeal.ok
        t.click("#counts button:nth-child(2)")
        t.click(".entry[data-id='3']")
        expect(t.locator("article .notice")).to_contain_text("independently")
        t.click(".editor summary")
        t.select_option(".editor select", "1")
        t.fill("textarea", "Fictional review complete.")
        t.click(".controls .primary")
        t.click("#decision button:last-child")
        assert t.locator("#decision input").evaluate("s=>!s.validity.valid")
        t.check("#decision input")
        t.click("#decision button:last-child")
        expect(t.locator(".empty")).to_be_visible()
        expect(t.locator("#counts button:nth-child(4) strong")).to_have_text("1")
        assert api.get("/v1/reports/3", headers=auth).json()["officialResponse"] == "Fictional review complete."

        t.fill("#number", "2")
        t.click("#lookup button")
        t.click(".entry[data-id='2']")
        expect(t.locator(".story b")).to_have_count(0)
        expect(t.locator(".story")).to_contain_text("<b>office</b>")
        expect(t.locator(".controls .primary")).to_be_disabled()
        t.click(".evidence button")
        t.wait_for_selector(".evidence img")
        expect(t.locator(".controls .primary")).to_be_disabled()
        t.check(".evidence input")
        expect(t.locator(".controls .primary")).to_be_enabled()
        t.click("article details:last-of-type summary")
        t.click("article .danger")
        t.fill("#decision input", "3")
        t.click("#decision .danger")
        assert t.locator("#decision input").evaluate("s=>!s.validity.valid")
        t.click("#decision button[type=button]")
        assert api.post("/admin/reports/2", headers={"x-admin-key":key},
                        data=dict(revision=0, status=1)).ok
        t.click(".controls .primary")
        t.check("#decision input")
        t.click("#decision button:last-child")
        expect(t.locator("#message")).to_contain_text("report changed")
        assert api.get("/v1/reports/2", headers=auth).status==404
        t.click("#back")
        t.click("#clear")
        t.click("#healthButton")
        expect(t.locator("#checks li")).to_have_count(7)
        t.click("#healthDialog button")
        t.click(".entry[data-id='1']")
        t.click(".editor summary")
        t.fill("textarea", "Test changes")
        t.once("dialog", lambda dialog: dialog.dismiss())
        t.click("#back")
        expect(t.locator("textarea")).to_have_value("Test changes")
        t.click(".changes button")
        t.click("#decision button:last-child")
        t.wait_for_selector("#message:text('#1 updated')")
        assert api.get("/v1/reports/1", headers=auth).status==404
        t.set_viewport_size({"width":1200,"height":900})
        t.wait_for_selector("article")
        t.evaluate("""() => {
            window.hideForTest = value => {
              Object.defineProperty(document, 'hidden', {configurable:true, value});
              document.dispatchEvent(new Event('visibilitychange'));
            };
            hideForTest(true);
        }""")
        expect(t.locator("#desk")).to_be_hidden()
        expect(t.locator("#shield")).to_be_visible()
        t.evaluate("hideForTest(false)")
        t.click("#resume")
        browser.set_offline(True)
        expect(t.locator("#offline")).to_be_visible()
        t.click(".controls button:first-child")
        expect(t.locator("#decision")).to_be_hidden()
        browser.set_offline(False)
        expect(t.locator("#offline")).to_be_hidden()
        case = api.post("/v1/private-reports", headers=auth, data=data)
        assert case.ok
        t.select_option("#show", "restricted")
        t.click(".entry[data-id='4']")
        expect(t.locator("article .editor")).to_have_count(0)
        expect(t.locator(".controls button")).to_have_count(1)
        t.click(".controls button:text('Record outcome')")
        t.select_option("#decision select", "recorded")
        t.click("#decision button:last-child")
        expect(t.locator("#message")).to_contain_text("#4 updated")
        assert api.get("/v1/reports/4", headers=auth).status == 404
        sample = json.loads(Path(__file__).with_name("examples").joinpath("fictional-lead.json").read_text())
        assert api.post("/v1/agent-leads", headers={"x-agent-key": agent_key}, data=sample).ok
        t.click("#leads")
        t.click("#leadList summary")
        expect(t.locator("#leadList a")).to_have_count(0)
        expect(t.locator("#leadList")).to_contain_text(sample["observation"])
        check("lead")
        t.click("#leadList button")
        expect(t.locator("#leadMessage")).to_contain_text("Moved to Checking")
        t.set_viewport_size({"width":390,"height":844})
        t.select_option("#leadStage", "checking")
        t.click("#leadList summary")
        t.select_option("#leadList select", "unconfirmed")
        t.check("#leadList input")
        check("mobile-lead")
        t.click("#leadList button")
        expect(t.locator("#leadMessage")).to_contain_text("Closed privately")
        t.select_option("#leadStage", "closed")
        t.click("#leadList summary")
        expect(t.locator("#leadList")).to_contain_text("Could not confirm")
        t.click("#leadDesk form[method=dialog] button")
        expect(t.locator("#leadList")).to_be_empty()
        t.set_viewport_size({"width":1200,"height":900})
        t.click("#lock")
        expect(t.locator("#welcome")).to_be_visible()
        expect(t.locator("article")).to_have_count(0)
        expect(t.locator("#list")).to_be_empty()
        expect(t.locator("#key")).to_have_value("")
        login()
        t.evaluate("""() => {
           hideForTest(true);
           const now=Date.now();
           Date.now=()=>now+61000;
           hideForTest(false);
        }""")
        expect(t.locator("#welcome")).to_be_visible()
        assert not errors, errors
        assert key_paths == [url + "/admin/session"] * 2
        assert not t.evaluate("localStorage.length || sessionStorage.length")
        print("Browser checks passed")
        browser.close()


if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as folder:
        key = secrets.token_hex(32)
        agent_key = secrets.token_hex(32)
        sources = [dict(name="civic-demo", digest=hashlib.sha256(agent_key.encode()).hexdigest(), hosts=["example.org"])]
        env = dict(PATH=os.environ["PATH"], DB_FILE=folder+"/test.db", UPLOAD_DIR=folder+"/photos",
                   AGENT_SOURCES=json.dumps(sources), ADMIN_KEY=key, JWT_SECRET=secrets.token_hex(32), RENDER_TEST="1")
        proc = subprocess.Popen(["node", "--input-type=module", "-e", """
            import sharp from "sharp";
            import {join} from "node:path";
            await sharp({create:{ width:200,height:100,channels:3,background:"seagreen" }}).jpeg().toFile(join(process.env.UPLOAD_DIR, "..", "sample.jpg"));
            import {build} from './server.js';
            const app = await build();
            console.log(await app.listen({port:0, host:'127.0.0.1'}));
        """], env=env, cwd=Path(__file__).resolve().parent, stdout=subprocess.PIPE, text=True)
        try:
            url = next(line.strip() for line in proc.stdout if line.startswith("http://127.0.0.1:"))
            exercise(folder, url, key, agent_key)
        finally:
            proc.terminate()
            proc.wait()
