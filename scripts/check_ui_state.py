"""Exercise saved task state on the same throwaway emulator as the profile, after measuring startup."""
import re
import subprocess
import time
from xml.etree import ElementTree

PACKAGE = "ua.olex.tools"
ACTIVITY = PACKAGE + "/.MainActivity"


def shell(*args, check=True):
    return subprocess.run(["adb", "shell", *args], capture_output=True, text=True,
                          check=check, timeout=25).stdout.strip()


def node(label, tries=4):
    for _ in range(tries):
        shell("uiautomator", "dump", "/data/local/tmp/tools-window.xml")
        xml = shell("cat", "/data/local/tmp/tools-window.xml")
        for item in ElementTree.fromstring(xml).iter("node"):
            if label in (item.get("text"), item.get("content-desc")):
                return item
        time.sleep(0.25)
    visible = [n.get("text") or n.get("content-desc") for n in ElementTree.fromstring(xml).iter("node")
               if n.get("package") == PACKAGE and (n.get("text") or n.get("content-desc"))]
    raise AssertionError(f"Missing {label!r} in the Tools window: {visible}")


def tap(label):
    bounds = list(map(int, re.findall(r"\d+", node(label).attrib["bounds"])))
    x1, y1, x2, y2 = bounds
    shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def launch_from_home():
    shell("am", "start", "-W", "-f", "0x10200000", "-a", "android.intent.action.MAIN",
          "-c", "android.intent.category.LAUNCHER", "-n", ACTIVITY)


def task_id():
    listing = shell("dumpsys", "activity", "activities")
    for line in listing.splitlines():
        if "Task{" in line and PACKAGE in line:
            match = re.search(r"#(\d+)\b", line)
            if match:
                return match.group(1)
    raise AssertionError("Could not find the Tools task")


def check():
    # Cold start uses an explicit component with no launcher action. Start a real launcher task
    # here so returning through the launcher restores the same task after Android kills its process.
    shell("am", "force-stop", PACKAGE)
    launch_from_home()
    original_task = task_id()
    tap("Angle")
    tap("Hold")
    tap("Set zero")
    node("Release")
    node("Clear zero")
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    shell("settings", "put", "system", "user_rotation", "1")
    time.sleep(1)
    node("Angle")
    shell("settings", "put", "system", "user_rotation", "0")
    time.sleep(1)
    node("Release")
    node("Clear zero")
    shell("input", "keyevent", "KEYCODE_HOME")
    time.sleep(2)
    old_pid = shell("pidof", PACKAGE)
    for _ in range(12):
        shell("am", "kill", PACKAGE)
        time.sleep(0.5)
        if not shell("pidof", PACKAGE, check=False):
            break
    else:
        raise AssertionError("The background process did not die")
    launch_from_home()
    assert shell("pidof", PACKAGE) != old_pid
    assert task_id() == original_task, "The launcher started a different Android task"
    node("Release")
    node("Clear zero")
    shell("input", "keyevent", "KEYCODE_BACK")
    node("Compass")
    print("TOOLS_STATE rotation, killed process, restored held angle and zero, Back to Home: passed")
    shell("am", "force-stop", PACKAGE)
    shell("am", "start", "-W", "-a", "android.service.quicksettings.action.QS_TILE_PREFERENCES", "-n", ACTIVITY)
    node("Torch")
    node("Back")
    print("TOOLS_TILE preferences action opened Torch: passed")


if __name__ == "__main__":
    try:
        check()
    finally:
        shell("settings", "put", "system", "user_rotation", "0")
        shell("settings", "put", "system", "accelerometer_rotation", "1")
