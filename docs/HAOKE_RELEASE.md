# 节拍音乐播放器 · 浩科版 / Rhythm · Haoke

Android 8.0 及以上，支持 arm64-v8a、armeabi-v7a、x86 和 x86_64。独立应用标识为 `org.haoke.rhythm`，可与上游 Rhythm 并存。首次从上游版或 QA 版迁移时，可以先在原应用导出设置或歌单，再在浩科版导入。浩科正式版之间可直接覆盖安装。

Requires Android 8.0 or later. The universal package supports arm64-v8a, armeabi-v7a, x86 and x86_64. The Haoke edition has its own Android application ID. Export settings or playlists from your previous edition before moving to Haoke. Future Haoke releases can be installed over this one.

- [安装与版本信息 / Install and release information](https://www.haoke.org/software/94c5ebb353ca11e3)
- [上游 Rhythm / Upstream Rhythm](https://github.com/cromaguy/Rhythm/tree/6f26f963b82ed592ec28f05824bb7f12b65b82ea)
- [GPL 许可证 / GPL license](../LICENSE)
- [对应依赖源码与重建配方 / Dependency sources and build recipes](../third_party/README.md)

本版采用重新设计的首页、曲库、播放器和桌面小组件，支持简体中文、英语与跟随系统。保留本地离线播放、服务器曲库、队列、同步歌词和歌单。在设置中可手动检查浩科版更新，自动检查仅在首页空闲时运行。更新条目经过签名验证，下载在浏览器中打开。

This edition refreshes Home, Library, Now Playing and widgets. It supports Simplified Chinese, English and system language selection. Local offline playback, server libraries, queues, synchronized lyrics and playlists are retained. Settings provides a manual update check. Automatic checks run while Home is idle and update details open in your browser after signature verification.

## 构建 / Build

Use JDK 21 and Android SDK 37. The Gradle wrapper and version catalog pin the build toolchain and dependencies. Restore the Android SDK via the usual `ANDROID_HOME` or a local `local.properties`. The release entry point is `scripts/haoke/build-formal.ps1` and uses the rebuilt TagLib AAR under `third_party`. Its source revisions, patches and input/output hashes are recorded alongside it. A developer may use a separate local signing key for a private build. The established Haoke release identity enables in-place upgrades and signed update checks for the official edition.

Use `scripts/haoke/build-qa.ps1` or the upstream Gradle debug tasks for development. Release signing inputs come from the four `HAOKE_SIGNING_*` environment variables read by `app/build.gradle.kts`. Signing secrets are local and are outside the repository.

## 归属 / Attribution

Rhythm is by Anjishnu Nandi / cromaguy and upstream contributors. This edition derives from Rhythm `v5.5.499.1302-stable`, retains its authors and license notices, and marks the Haoke changes in Git. The player source is GPL-3.0-or-later where indicated by the upstream file headers. Third-party dependencies retain their own licenses. Noto Sans SC and Geom are licensed under SIL OFL 1.1.

新图标源自内置图像生成工具。设计提示为正视的薄荷绿包耳式耳机，中央五条圆角节拍柱，透明底，居中留白，缩至 32 像素仍可辨认。网站图标合成于深绿色底，Android 发行版使用同一图形及单色层。预览见 [图标 PNG](../assets/rhythm-haoke-icon.png)。
