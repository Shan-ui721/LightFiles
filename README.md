# LightFiles

轻管理 · 轻量文件管理工具（Android WebView）

## 构建

本项目是一个 Android WebView 应用，使用 aapt2 + javac + d8 + zipalign + apksigner 离线构建，不依赖 Android Studio / Gradle。

```
bash build.sh
```

产物在 `../output/` 目录。

## 结构

- `AndroidManifest.xml` — 应用清单
- `assets/` — 前端页面资源
- `src/` — Java 源码
- `res/` — 图标与字符串资源

## 说明

仅供学习交流。
