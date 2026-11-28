
# Hagisk

**Hagisk 是一个基于 Magisk 二次开发的 SU daemon 项目**，聚焦 HUAWEI 设备上的 `suu` 请求处理、Root 授权链路与守护进程能力。项目继承 Magisk 的构建体系与部分架构，但 **Hagisk 是独立衍生项目**。

> **声明**：Hagisk 与 Google、Magisk 原作者及 Magisk 官方项目无隶属、背书或支持关系。Magisk 名称及相关权利归其项目与作者所有。

---

> 如果这个项目对你有帮助，欢迎通过 [爱发电](https://ifdian.net/a/aoimi_developer) 支持持续开发。

---

- **许可证**：GPL-3.0

---

## 目录

- [1. 项目简介](#1-项目简介)
- [2. 安全警告](#2-安全警告)
- [3. 安装与使用](#3-安装与使用)
- [4. 致谢](#4-致谢)
- [5. 免责声明](#5-免责声明)

---

## 1. 项目简介

Hagisk 在 Magisk 的代码与构建体系基础上，围绕 `suu` daemon 进行定制开发，主要涉及：

- `suu` 请求的接收、授权与拒绝流程
- Root 授权状态管理与 App 侧交互
- SUU daemon 生命周期、进程与权限边界
- Native 层与 Android App 层通信

---

## 2. 安全警告

Hagisk 涉及 Android Root 与高权限守护进程，风险远高于普通应用。

- **请勿刷写任何分区**：修改系统文件应使用 mount overlay，而不是直接 `rw`。在未解锁的华为设备上修改分区会导致设备变砖。
- **Root 即高权限**：`suu` daemon 可向应用授予超级用户权限。请默认拒绝、最小授权、按 UID 管理，并保留审计日志。
- **不要用于非法用途**：请在自有设备或获得授权的设备上测试。

---

## 3. 安装与使用

### 3.1 前置条件

- 已备份重要数据
- 已安装 `adb`
- 已确认设备型号与固件版本，并准备好支持 Hagisk 的后端，例如 IonStack-HW

### 3.2 基本流程

1. 构建或下载 Hagisk APK；
2. 安装 Hagisk App；
3. 下载对应机型的 [IonStack](https://github.com/qwe28256/IonStack-HW/releases) ；
4. 通过 `adb shell` 提取权能；
5. 打开 Hagisk App 并点击启动；
6. 应用请求 `suu` 时，在授权弹窗中确认或拒绝。

### 3.3 卸载与回滚

1. 卸载 Hagisk App；
2. 删除位于 `/data/local/tmp/` 的残留文件；
3. 重启设备；
4. 确认设备环境正常。

---

## 4. 致谢

- 感谢 Magisk 原作者 topjohnwu 及 Magisk 贡献者；
- Magisk 名称及相关权利归其项目与作者所有。

---

## 5. 免责声明

Hagisk 是独立二次开发项目，不是 Magisk 官方项目。使用本项目即表示你理解并自行承担 Root、数据丢失、设备损坏、保修失效及合规风险。请仅在自有或获得授权的设备上使用，并遵守当地法律法规与设备厂商条款。

---


