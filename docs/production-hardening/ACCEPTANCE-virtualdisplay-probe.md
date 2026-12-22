VirtualDisplay probe on Xiaomi 12 / Android 13 / targetSdk35, app uid 10359 (ordinary app)
1) createVirtualDisplay with VIRTUAL_DISPLAY_FLAG_PUBLIC -> SecurityException: Requires CAPTURE_VIDEO_OUTPUT or CAPTURE_SECURE_VIDEO_OUTPUT permission, or an appropriate MediaProjection token.
2) createVirtualDisplay(1080x2400,density440,flags 0, ImageReader surface) -> succeeded displayId 11; screenshot via ImageReader 1080x2400.
3) App ActivityOptions.setLaunchDisplayId(11) start Taobao -> SecurityException: Permission Denial ... with launchDisplayId=11 (uid 10359). AOSP restricts launching activities on untrusted virtual displays.
4) Host shell (adb uid 2000 has INTERNAL_SYSTEM_WINDOW) `adb shell am start --display 11 -n com.taobao.taobao/com.taobao.tao.welcome.Welcome` -> success; dumpsys display mForegroundAppPackageName=com.taobao.taobao; app ImageReader capture shows Taobao search page (vprobe-taobao.png).
Conclusion: the virtual display and screenshot path works, but an ordinary app cannot launch third-party apps there. Need Shizuku / wireless-debugging shell / system privilege bridge. Do not claim end-to-end done.

Subagent attempt (round 3): added TaobaoPriceSubagent and ran from Settings. Probe created displayId=13, Shizuku launched Taobao, 淘宝首页 search bar tap opened 淘宝 SearchActivity. Clipboard paste did not replace the existing EditText text; vision answered: 截图为搜索页但搜索框是 诺特兰德液体钙，非洗碗机结果。未拿到价格。
