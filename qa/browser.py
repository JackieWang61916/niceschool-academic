"""End-to-end checks launched by CampusHttpIT against its own ephemeral local database."""
import json
import os
import re
from pathlib import Path
from urllib.parse import urlsplit

from playwright.sync_api import sync_playwright, expect

BASE = os.environ["NS_TEST_URL"]
assert re.fullmatch(r"http://127\.0\.0\.1:[0-9]+", BASE)
OUTPUT = Path(os.environ["NS_TEST_OUTPUT"]) / "screens"
OUTPUT.mkdir(parents=True, exist_ok=True)
SIZES = [(1440, 900), (1280, 800), (1024, 768), (414, 896), (390, 844)]
ROLES = {
    "admin": ("demo-admin", {
        "home": "教务工作台", "programs": "培养方案", "sections": "教学计划", "solver": "智能排课",
        "rounds": "选课轮次与名额", "exam-office": "考务管理", "requests": "学籍与审批",
        "graduation": "毕业审核", "insights": "教学分析", "students": "学生管理",
        "teachers": "教师管理", "courses": "课程管理", "scheduling": "排课管理",
        "grades?mode=all": "成绩汇总", "approvals": "成绩复核", "organization?tab=class": "班级管理",
    }),
    "teacher": ("2025001", {
        "home": "本周授课安排", "timetable":"我的授课表", "grade-entry":"成绩录入",
        "exam-desk":"我的考试", "requests":"学籍与审批", "insights":"教学分析",
    }),
    "student": ("20250001", {
        "home": "本周学习安排", "progress":"我的学业", "timetable":"我的课表", "enroll":"在线选课",
        "grades":"我的成绩", "waitlist":"我的候补", "requests":"学籍与审批",
        "exam-desk":"我的考试", "insights":"教学分析", "evaluations":"教学评价",
    }),
}
errors = []
checked = []


def stable(page):
    page.wait_for_function("""async () => {
      await document.fonts.ready;
      return [...document.images].filter(i=>i.currentSrc).every(i=>i.complete && i.naturalWidth>0)
        && ![...document.querySelectorAll('.el-loading-mask,.el-skeleton,.is-loading')].some(e=>e.offsetHeight>0)
    }""", timeout=20000)
    page.evaluate("""async () => {
      await Promise.all(document.getAnimations().filter(a=>a.effect.getComputedTiming().iterations!==Infinity)
        .map(a=>a.finished.catch(()=>{})));
      await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)))
    }""")


def inspect(page, role, name):
    for width,height in SIZES:
        page.set_viewport_size({"width":width,"height":height})
        stable(page)
        overflow = page.evaluate("() => document.documentElement.scrollWidth-innerWidth")
        if overflow > 1:
            errors.append(f"{role} {name} at {width} overflows by {overflow}px")
        if width==1440 or width==390 and name in ("home","enroll","grade-entry","sections","progress","solver"):
            suffix = "" if width==1440 else "-mobile"
            page.screenshot(path=OUTPUT / (role+"-"+name+suffix+".png"), full_page=False, animations="disabled")
        checked.append([role,name,width,overflow])
    page.set_viewport_size({"width":1440,"height":900})


def check_role(browser, role, username, routes):
    context=browser.new_context(viewport={"width":1440,"height":900}, locale="zh-CN",
                                timezone_id="Asia/Shanghai", color_scheme="light", reduced_motion="reduce")
    page=context.new_page()
    page.set_default_timeout(18000)
    page.on("pageerror",lambda exc: errors.append(f"{role} {page.url.split('#')[-1]} {str(exc)[:170]}"))
    page.on("response",lambda r: errors.append(f"{role} {urlsplit(r.url).path} HTTP {r.status}") if r.status>=400 else None)
    page.goto(BASE+"/#/login",wait_until="networkidle")
    expect(page.locator("h1")).to_have_text("高校教务管理系统")
    if role=="admin":
        inspect(page, "public", "login")
    page.get_by_placeholder("用户名").fill(username)
    page.get_by_placeholder("密码").fill(os.environ["NS_TEST_PASSWORD"])
    page.get_by_placeholder("验证码").fill(os.environ["NS_TEST_CODE"])
    page.get_by_role("button",name="登录",exact=True).click()
    expect(page.get_by_role("heading",level=1)).to_have_text(routes["home"])
    for path,title in routes.items():
        if path!="home":
            page.goto(BASE+"/#/home/"+path,wait_until="domcontentloaded")
        expect(page.get_by_role("heading",level=1)).to_have_text(title)
        page.wait_for_load_state("networkidle")
        if path=="insights":
            page.locator(".trend-plot svg").first.wait_for(state="visible")
        stable(page)
        issue=page.locator(".load-error:visible,.el-message--error:visible,.el-alert--error:visible")
        if issue.count():
            errors.append(f"{role} {path}: visible error: {issue.first.inner_text()[:140]}")
        if path=="solver":
            page.get_by_role("button",name="生成方案",exact=True).click()
            page.get_by_text("课表预览",exact=True).wait_for(state="visible",timeout=35000)
        slug=path.split("?")[0]
        print("Viewport regression:",role,slug,flush=True)
        inspect(page,role,slug)
        if path=="programs":
            page.get_by_role("button",name="查看",exact=True).first.click()
            expect(page.locator(".el-drawer:visible")).to_contain_text("修读要求")
            page.get_by_role("button",name="关闭",exact=True).last.click()
        if path=="graduation":
            page.get_by_role("button",name="学业明细").first.click()
            expect(page.locator(".el-drawer:visible")).to_contain_text("毕业条件核对")
            page.keyboard.press("Escape")
        if path=="progress":
            with page.expect_download() as download:
                page.get_by_role("button",name="导出报告",exact=True).click()
            assert download.value.suggested_filename.endswith(".csv")
            assert "平均绩点" in Path(download.value.path()).read_text(encoding="utf-8-sig")
        if path=="solver":
            page.get_by_role("button",name="放弃预览",exact=True).click()
        if path=="exam-desk" and role=="student":
            page.emulate_media(media="print")
            page.emulate_media(media="screen")
            expect(page.get_by_role("button",name="打印准考证").first).to_be_visible()
    if role=="student":
        page.goto(BASE+"/#/home/sections")
        expect(page.get_by_role("heading",level=1)).to_have_text("本周学习安排")
    context.close()


def main():
    with sync_playwright() as p:
        custom=os.environ.get("QA_CHROMIUM")
        browser=p.chromium.launch(headless=True,**({"executable_path":custom} if custom else {}))
        try:
            for role,(account,routes) in ROLES.items():
                check_role(browser,role,account,routes)
        finally:
            browser.close()
            (OUTPUT.parent/"browser.json").write_text(json.dumps({"checked":checked,"errors":errors},ensure_ascii=False,indent=2),encoding="utf-8")
    if errors:
        raise AssertionError(errors)
    print(f"Validated {len(checked)} role, page and viewport combinations")


if __name__=="__main__":
    main()
