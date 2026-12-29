"""Navigation-to-content timing for CampusLatencyProbe on a local synthetic campus."""
import json
import os
import re
from pathlib import Path
from urllib.parse import urlsplit

from playwright.sync_api import sync_playwright


def measure():
    origin = os.environ["NS_TEST_URL"]
    assert re.fullmatch(r"http://127\.0\.0\.1:[0-9]+", origin)
    session = os.environ.pop("NS_TEST_SESSION")
    samples = int(os.environ["NS_TEST_SAMPLES"])
    assert 1 <= samples <= 100
    failures = []
    timings = []
    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path=os.environ.get("QA_CHROMIUM"), headless=True)
        context = browser.new_context(viewport={"width": 1440, "height": 900}, locale="zh-CN",
                                      timezone_id="Asia/Shanghai", reduced_motion="reduce")
        context.add_cookies([{"name": "JSESSIONID", "value": session, "url": origin, "httpOnly": True}])
        page = context.new_page()
        page.on("pageerror", lambda err: failures.append(type(err).__name__))
        page.on("response", lambda r: failures.append((urlsplit(r.url).path, r.status)) if r.status >= 400 else None)
        # From navigation start to two animation frames after the actual data is in the DOM.
        page.add_init_script("""
            window.addEventListener("DOMContentLoaded", () => {
              function check() {
                const stats = document.querySelectorAll(".desk-grid .metrics .numeric");
                const tasks = document.querySelectorAll(".work-queue .numeric");
                if (stats.length === 4 && tasks.length === 2 && document.querySelector(".desk-news .bulletins strong")
                    && document.querySelector(".issue-list .desk-line") && document.querySelector(".desk-extra .database")) {
                  requestAnimationFrame(() => requestAnimationFrame(() => {
                    window.homeReady = {
                      ms: performance.now(),
                      counts: [...stats, ...tasks].map(x => Number(x.textContent)),
                      issues: document.querySelectorAll(".issue-list .desk-line").length
                    };
                  }));
                } else requestAnimationFrame(check);
              }
              check();
            });
        """)
        expected = json.loads(os.environ["NS_TEST_METRICS"])
        for index in range(samples + 1):
            if index == 0:
                page.goto(origin + "/#/home", wait_until="domcontentloaded")
            else:
                page.reload(wait_until="domcontentloaded")
            data = page.wait_for_function("() => window.homeReady", timeout=60000).json_value()
            assert data["counts"] == expected["counts"] and data["issues"] == expected["issues"], data
            assert page.get_by_text("教务工作台", exact=True).first.is_visible()
            assert not failures, failures
            timings.append(round(data["ms"], 2))
        version = browser.version
        browser.close()
    Path(os.environ["NS_TEST_OUTPUT"]).write_text(json.dumps({"chromium": version, "ms": timings}), encoding="utf-8")
    print(f"Workspace navigation: {len(timings)} verified runs on Chromium {version}")


if __name__ == "__main__":
    measure()
