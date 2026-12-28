#!/usr/bin/env python3
# Waterfall Launcher
# SPDX-License-Identifier: GPL-3.0-or-later
"""Opens Waterfall's main screens on a phone or emulator and checks that they work.

    tools/screens.py                (all the checks)
    tools/screens.py search_sums    (just the ones named)

Connect a phone with USB debugging on, or start an emulator, and unlock it. This installs the test
version ("Waterfall debug") and clears its settings before each check. Your own Waterfall isn't
touched.

It taps and swipes like a person would, then reads what is on the screen. That catches crashes and
screens that don't open; how things look still needs eyes (docs/wiki/Releasing.md has the list).

To add a check, write a check_something() function below. Needs adb and python3, nothing else.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SDK = os.environ.get('ANDROID_HOME', os.path.expanduser('~/Android/Sdk'))
ADB = os.path.join(SDK, 'platform-tools', 'adb')
APP = 'app.waterfall.launcher.debug'
CLOCK = r'\d{1,2}:\d\d.*'  # "10:25" or "10:25 PM", which only the home screen shows
WAIT = 60  # seconds before giving up; a slow emulator needs it


# ---- the checks -----------------------------------------------------------------------------------

def check_home():
    see(CLOCK)


def check_search_apps():
    open_search()
    type_text('waterfall')
    see('Waterfall.*')


def check_search_sums():
    open_search()
    type_text('12*3')
    see('= 36')


def check_back_leaves_search():
    open_search()
    press('BACK')  # closes the keyboard
    press('BACK')  # closes the app list
    see(CLOCK)


def check_app_list():
    # The letters run along the right edge. Letting go on one leaves the list open.
    swipe(0.99, 0.4, 0.99, 0.6, ms=1500)
    see('Waterfall.*')


def check_home_menu():
    swipe(0.5, 0.32, 0.5, 0.32, ms=1500)  # hold the empty space under the clock
    tap('Waterfall settings')
    see('Setup')


def check_settings():
    open_screen('SettingsActivity')
    for section in ('Setup', 'Look', 'Home screen', 'Search', 'Gestures', 'Apps', 'Backup', 'Reset',
                    'Updates', 'About', 'Credits'):
        scroll_to(section)


def check_changing_a_setting():
    open_screen('SettingsActivity')
    scroll_to('Text size')
    tap('Text size')
    tap('Large')
    see('Text size')  # the list is back, and shows the new choice
    see('Large')


# ---- what the checks are made of --------------------------------------------------------------------

class Failed(Exception):
    pass


def adb(*args):
    done = subprocess.run([ADB, *args], capture_output=True, text=True, timeout=180)
    return done.stdout + done.stderr


def shell(command):
    return adb('shell', command)


def on_screen():
    """Everything Waterfall shows right now, as (text, x, y) with the middle of each item."""
    shell('rm -f /sdcard/screen.xml; uiautomator dump /sdcard/screen.xml')
    xml = adb('exec-out', 'cat', '/sdcard/screen.xml')
    items = []
    try:
        nodes = ET.fromstring(xml[xml.index('<?xml'):]).iter('node')
    except (ValueError, ET.ParseError):
        return items  # the screen was still moving; the caller tries again
    for n in nodes:
        if n.get('package') == APP:
            left, top, right, bottom = map(int, re.findall(r'-?\d+', n.get('bounds')))
            items.append((n.get('text'), (left + right) // 2, (top + bottom) // 2))
    return items


def find(pattern):
    return next((i for i in on_screen() if re.fullmatch(pattern, i[0], re.S)), None)


def see(pattern):
    """Waits until something on screen matches the pattern, and returns it."""
    end = time.time() + WAIT
    while time.time() < end:
        item = find(pattern)
        if item:
            return item
        time.sleep(1)
    raise Failed(f'"{pattern}" is not on the screen. What is: {[i[0] for i in on_screen() if i[0]]}')


def tap(pattern):
    _, x, y = see(pattern)
    shell(f'input tap {x} {y}')


def press(key):
    shell(f'input keyevent {key}')
    time.sleep(1)


def type_text(text):
    shell(f"input text '{text}'")


def swipe(x1, y1, x2, y2, ms):
    """From one point to another, as fractions of the screen's width and height."""
    width, height = map(int, re.findall(r'(\d+)x(\d+)', shell('wm size'))[-1])
    shell(f'input swipe {int(width * x1)} {int(height * y1)} {int(width * x2)} {int(height * y2)} {ms}')


def scroll_to(text):
    for _ in range(25):
        if find(re.escape(text)):
            return
        swipe(0.5, 0.75, 0.5, 0.45, ms=800)
    raise Failed(f'scrolled to the end without finding "{text}"')


def open_screen(activity):
    shell(f'am start -W -n {APP}/app.waterfall.launcher.{activity}')


def open_search():
    swipe(0.5, 0.7, 0.5, 0.3, ms=300)
    see('Search apps')


def start_fresh():
    """The home screen as it is right after installing, with the welcome card closed."""
    press('HOME')  # clearing an app that is open makes Android restart it behind our back
    shell(f'pm clear {APP}')
    shell('logcat -b crash -c')
    open_screen('HomeActivity')
    tap('Got it')
    see(CLOCK)


def main():
    checks = {name[6:]: f for name, f in globals().items() if name.startswith('check_')}
    chosen = sys.argv[1:] or list(checks)
    unknown = [c for c in chosen if c not in checks]
    if unknown:
        sys.exit(f'no such check: {", ".join(unknown)}. There are: {", ".join(checks)}')

    subprocess.run([os.path.join(ROOT, 'build.sh'), 'install'], check=True)
    failed = 0
    for name in chosen:
        try:
            start_fresh()
            checks[name]()
            if APP in shell('logcat -b crash -d'):
                raise Failed('Waterfall crashed')
            print(f'ok      {name}', flush=True)
        except Failed as e:
            failed += 1
            print(f'FAILED  {name}: {e}', flush=True)
            crash = shell('logcat -b crash -d')
            if APP in crash:
                print(crash)
    print(f'{len(chosen) - failed} of {len(chosen)} checks passed')
    sys.exit(1 if failed else 0)


if __name__ == '__main__':
    main()
