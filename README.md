# FullKeyboard

## Overview

FullKeyboard is an IME for Android devices to input keys on a 87-key keyboard.

We already have [Hacker's Keyboard](https://github.com/klausw/hackerskeyboard) in this area. Why another IME?

Recently, I have bought a OnePlus 7T Pro for its full-screen and root capability. Of course, I want to continue to use [Termux](https://github.com/termux/termux-app) and [Microsoft RDP](https://play.google.com/store/apps/details?id=com.microsoft.rdc.android&hl=en_US) the same way as on my BlackBerry Key2. However, there are problems with its modifiers on Microsoft RDP and it is easy to press a wrong key.

As I have built [BlackBerry Key2 Key Extension](https://github.com/IanusInferus/BBK2KeyExtension) for my Key2, I employ the experience to build this IME.

## Functionality

![FullKeyboard-Landscape.png](FullKeyboard-Landscape.png)

![FullKeyboard-Portrait.png](FullKeyboard-Portrait.png)

![FullKeyboard-Floating.png](FullKeyboard-Floating.png)

![FullKeyboard-RemoteDesktop.png](FullKeyboard-RemoteDesktop.png)

Holding on a key will trigger its keypress multiple times.

Modifiers functions as slow keys, that you can release it and press another normal key to trigger it. Multiple modifiers can be pressed one by one. To trigger a single modifier keypress event, press it twice. You can not trigger a long shortcut.

There are three modes: docked mode, floating mode and shrink mode. In floating mode, the keyboard can be moved to arbitrary position on the screen and it's transparent so you can see thorough, looking at text behind. In shrink mode, the keyboard will be collapsed into a small bar, so that you can see the screen clearly.

When the keyboard is hidden, press Volume Up to show a floating keyboard icon for two seconds. Tap it to restore the keyboard. Pressing Volume Up again restarts the two-second timeout. Volume Up continues through the keyboard's normal key handling.

In docked and floating modes, tap ✈ to switch between them or ▼ to dismiss the keyboard. Tap − to minimize the floating keyboard. The minimized bar has only one button, +, which restores the floating keyboard.
