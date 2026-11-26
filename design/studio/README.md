# Rhythm Studio UI 基准

本目录保存本轮设计与 QA 证据。字体为 Noto Sans SC（SIL OFL 1.1）；应用保留 Geom OFL 许可。封面插画为本轮原创生成资产，测试音乐与元数据为合成数据。

可编辑源为 core.haoke-ui.json、settings.haoke-ui.json、surfaces.haoke-ui.json。它们已登记到本地设计工作台，后续修改须使用 session/lease/snapshot/commit，避免直接覆盖协作版本。build_design.py 只用于最初建立稿件，不能覆盖已登记工程。

当前导出目录是 exports/core-reviewed、exports/settings-current、exports/surfaces-current。其他带版本名的导出为早期工作产物，不是当前验收基准。core 原型含音乐库→播放器→歌词与返回；surfaces 原型含弹层打开、关闭、返回以及拖动取消/提交。导出 HTML 可用本地 HTTP 服务打开。交互预览不连接真实账户。

Native 实现使用原 Kotlin/Compose 组件、共享主题与样式。默认标准播放器新增 StudioPlayerSurface，旧经典/灵动及非默认自定义配置保留原渲染器。设置保留完整功能项目和滚动区域。覆盖等级写入 coverage.json；初始状态截图通过不代表每个操作、服务账户或任意配置组合都已验证。

动态规格：反馈约 180ms，主导航 280ms；工作台弹层 320ms 进入/220ms 退出，拖动阈值 35%，支持取消、反向返回和减少动态效果。原生弹层使用 Material 自身手势/弹簧，并非强制逐毫秒对应网页预览。原生实测覆盖队列关闭、播放器短拖动取消、左右切歌、返回及播放控制。

参考图在 references/，可编辑工作台稿保留在本目录。正式版验证结果见发行与构建说明。

工作台地址：http://127.0.0.1:23037/?project=c60b0f62264ca2209bd78144
如需交互预览，可在工作台重新导出原型。
