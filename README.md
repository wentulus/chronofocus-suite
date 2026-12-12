<div align="center">

# 天枢时钟 · ChronoFocus Suite

[![Release](https://img.shields.io/github/v/release/wentulus/chronofocus-suite?label=Release)](https://github.com/wentulus/chronofocus-suite/releases)
[![License](https://img.shields.io/github/license/wentulus/chronofocus-suite)](LICENSE)

一款融合中国传统历法、天文星象与现代时间管理的 Android 多功能时钟套件。

</div>

## 简介

天枢时钟（ChronoFocus Suite）将精准计时、中国农历、天文星象、语音提醒与专注工具集于一身，旨在为日常作息、跨时区协作与高效专注提供一个统一、精致、可信赖的时间管理入口。

## 功能特性

- **看板**：实时精准时分秒与生肖表盘（可在数字时钟与拟真机械表包间轻触切换），支持交互式三维天球日月星空视图、气象与日月升落、状态概览及 RSS 订阅阅读，顶部语音播报可一键朗读净化后的新闻标题。
- **闹钟与日程**：独立闹钟与农历 / 公历日程管理，均属于强提醒类，默认循环唤醒，支持一周点选重复、本地音频库选择与单次时间防呆拦截。
- **专注**：番茄钟与周期性计划任务管理，提供独立的专注 / 休息阶段流转与数据分析报告。
- **工具**：秒表、倒计时、节拍器（实时强弱拍发声，支持系统铃声与本地音频）、国际城市时区、定点报时与间隔提醒，支持图标切换与左右循环滑动，并可在设置中自由编排主 / 子标签页。

## 下载

前往 [Releases](https://github.com/wentulus/chronofocus-suite/releases) 下载最新签名 APK。

## 本地构建

**前置条件**：[Android Studio](https://developer.android.com/studio) 或 Android SDK + JDK 11+

1. 克隆本仓库并用 Android Studio 打开项目目录。
2. （可选）在项目根目录创建 `.env` 并填入 `GEMINI_API_KEY`（参见 `.env.example`）。若不使用 Gemini 相关功能可跳过。
3. 连接模拟器或真机，点击运行；或在项目根目录执行：

   ```bash
   ./gradlew assembleDebug
   ```

4. 生成的 APK 位于 `app/build/outputs/apk/debug/`。

## 支持作者

如果天枢时钟对你有帮助，欢迎在 GitHub 上 ⭐ Star 项目，或扫码请作者喝杯咖啡 ☕，你的支持是持续更新的最大动力。

- **GitHub 仓库**：<https://github.com/wentulus/chronofocus-suite>

<p align="center">
  <img src="app/src/main/res/drawable/about_reward_wechat.png" width="220" alt="微信收款码" />
  &nbsp;&nbsp;
  <img src="app/src/main/res/drawable/about_reward_alipay.png" width="220" alt="支付宝收款码" />
</p>

<p align="center">微信 &nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp; 支付宝</p>

## 许可证

本项目基于原 AI Studio 模板继续开发，欢迎学习与二次创作。
