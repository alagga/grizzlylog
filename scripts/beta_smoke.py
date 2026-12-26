"""Run against a fresh English Android 13 emulator with synthetic data only."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET

def shell(*args):
    return subprocess.check_output(["adb", "shell", *args], text=True)

def find(label, tap=True):
    labels = []
    for _ in range(8):
        time.sleep(.6)
        try:
            shell("rm","-f","/sdcard/window.xml")
            shell("uiautomator", "dump", "/sdcard/window.xml")
            root = ET.fromstring(shell("cat", "/sdcard/window.xml"))
        except (subprocess.CalledProcessError, ET.ParseError):
            continue
        labels = []
        matches = []
        for node in root.iter("node"):
            name = node.get("text") or node.get("content-desc")
            if name:
                labels.append(name[:50])
            if name and label in name.split("\n"):
                matches.append(list(map(int, re.findall(r"\d+", node.get("bounds")))))
        if matches:
            print("Found", label, flush=True)
            if tap:
                x,y,r,b = max(matches, key=lambda a:a[1])
                shell("input", "tap", str((x+r)//2), str((y+b)//2))
            return
    print(shell("logcat","-b","crash","-d")[-1500:])
    raise AssertionError((label,labels))

def launch():
    print(shell("am","start","-W","-n","com.grizzlylog.app/.MainActivity"))

launch()
find("Skip",False)
for action in ["Add training plan","Training","Feedback","Stats","Calendar","Done"]:
    find(action)
find("More options")
find("Settings")
find("Help")
find("Frequently asked questions")
find("Why did Google deny access?",False)
find("Search questions and answers")
shell("input","text","conflict")
find("How do I resolve a conflict?",False)
shell("input","keyevent","4")
shell("am","force-stop","com.grizzlylog.app")
shell("cmd","uimode","night","yes")
shell("settings","put","system","font_scale","1.3")
launch()
find("No training plan",False)
find("+  Add training plan",False)
find("More options",False)
