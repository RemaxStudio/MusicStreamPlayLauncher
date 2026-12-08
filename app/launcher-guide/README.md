# Music Stream Play Launcher 自定义引导资源

供 GoogleRelease、LocalDebug 共用。输入协议：Launcher Guide `0.1.1-debug01`。

- Figma：[Music Stream Play Launcher](https://www.figma.com/design/lkBu5TkmjDKM97E5K0yX4j/?node-id=190-3034)。`originals/figma` 为此页面八个图层的 3× 原图；节点、原图 SHA-256、尺寸、加工记录见 `asset-manifest.json`。
- 旧版九张图及九语言文案来自用户附件 `Music Stream Play Launcher-5.1.4`。`originals/legacy` 保留原图，按钮仅去掉外圈 1px nine-patch 标记。
- `guide_strings.json` 原样保留产品文案；`guide_colors.json` 将附件扁平对象包装到 `colors`，未更换品牌色。
- 图层导出经等比缩放、透明补边或背景居中裁切。背景透明区域按 Figma 设桌画板底色 `#FFFFFF` 合成。标题、手势、插画保留透明。
- `launcher_onboarding_config_default.json`：paid 五项开启、organic 五项关闭；线上配置缺失/无效时 SDK 回退 organic 旧版，即使归因为 paid。
- 重建图片：在项目根目录运行 `python3 scripts/prepare-launcher-guide.py`（需要 Pillow）。插件的 LocalDebug 资源生成任务还会验证完整协议。

布局覆盖只处理长产品名换行，保留 SDK 控件 ID 与交互契约。GoogleRelease 已配置独立的 streamrelease Glass 交付，静态核对与待验证状态见 `docs/custom-launcher-guide-integration.md`。
