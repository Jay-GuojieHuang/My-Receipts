# 有数（My-Receipts）

澳洲收据 / 发票记账 Android 应用，使用 Kotlin + Jetpack Compose 开发。

## 功能

- 拍照 / 相册导入小票，本机 OCR 识别商家、日期、总价、明细
- 总价重点校验（优先提取 TOTAL 后金额，排除 Subtotal/GST/找零）
- 收据照片与账目记录关联，支持大图查看与缩放
- 首页、账目、统计、设置四个模块
- 账目按日期筛选、搜索、按日一键清空（二次确认）
- 主题模式：白色 / 暗黑色 / 自动跟随系统
- 数据本地备份导出（JSON / CSV）

## 构建

项目使用 Gradle 8.7 + Android Gradle Plugin，需 JDK 17。

```bash
./gradlew assembleDebug
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`

> `local.properties` 包含本机 SDK 路径，已加入 `.gitignore`，不会提交。

## 隐私

识别与数据均在本机完成，不上传服务器。
