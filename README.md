# MeshLink Emergency

离线 Mesh 应急通信工具 —— 灾害/户外场景下无需互联网、无需基站的去中心化多跳通信网络。

## 项目概述

MeshLink Emergency 是一款面向灾害救援和户外探险场景的离线 Mesh 通信工具。通过 BLE + Wi-Fi Direct（Nearby Connections）实现设备间自组网，支持多跳中继、优先级队列、Ed25519 签名验签、NFC 信任建立和语音消息分片传输。

**核心特性：**

- **离线通信**：无需互联网、无需基站，设备间直接 P2P 通信
- **多跳中继**：消息自动经由中间节点转发，扩大覆盖范围
- **SOS 优先**：SOS/SOS 语音始终中继，即使低电量或网络不佳
- **端到端签名**：Ed25519 签名保证消息真实性，签名域排除转发可变字段（ttl/hopCount），跨跳稳定
- **NFC 信任建立**：Trust-on-First-Use 模型，NFC 碰一碰即可加入群组
- **语音消息**：1024 字节分片 + SHA-256 校验，确保传输完整性
- **电量策略**：4 级省电模式（relay/standard/low_battery/extreme），智能控制中继行为

## 技术架构

```
┌─────────────────────────────────────────────────┐
│              Jetpack Compose UI                  │
│  Home │ SOS │ Peers │ Messages │ NFC │ Groups   │
├─────────────────────────────────────────────────┤
│                 MeshEngine                       │
│  ┌──────────┐ ┌──────────┐ ┌────────────────┐  │
│  │  Router   │ │  Dedup   │ │ PriorityQueue  │  │
│  └──────────┘ └──────────┘ └────────────────┘  │
│  ┌──────────┐ ┌──────────┐ ┌────────────────┐  │
│  │  Crypto   │ │ Chunker  │ │  NfcInvite     │  │
│  │ (Ed25519) │ │ (Voice)  │ │  (TOFU)        │  │
│  └──────────┘ └──────────┘ └────────────────┘  │
├─────────────────────────────────────────────────┤
│              Room (9 tables)                     │
├─────────────────────────────────────────────────┤
│  Nearby Connections │ NFC │ Foreground Service  │
└─────────────────────────────────────────────────┘
```

## Android MVP 技术栈

| 组件 | 技术 |
|------|------|
| 语言 | Kotlin 2.0.21 |
| UI | Jetpack Compose + Material 3 |
| 构建 | AGP 8.7.3, Gradle 8.10.2, compileSdk 35 |
| 最低版本 | minSdk 24 (Android 7.0) |
| P2P 传输 | Google Nearby Connections 19.3.0 (Strategy.P2P_CLUSTER) |
| 加密 | Bouncy Castle Ed25519 (bcprov-jdk18on:1.78.1) |
| 数据库 | Room 2.6.1 (9 张表) |
| 序列化 | kotlinx-serialization-json |
| 导航 | Navigation Compose |
| 后台服务 | Foreground Service (connectedDevice + dataSync) |

## 协议设计

### 消息信封（Envelope）

所有消息使用统一外层格式，转发时仅修改 `ttl` / `hopCount`，原始 `payload` 与 `signature` 不变：

```json
{
  "version": "1.0",
  "messageId": "uuid",
  "sourceId": "device-id",
  "destinationId": "broadcast | device-id | group-id",
  "messageType": "text | sos | sos_voice | voice | safe | location | ...",
  "priority": "critical | high | normal | low",
  "createdAt": 1700000000000,
  "expiresAt": 1700000060000,
  "ttl": 6,
  "hopCount": 0,
  "payload": "{...}",
  "signature": "base64-ed25519-signature"
}
```

### 签名域

签名输入排除 `signature`、`ttl`、`hopCount`（转发时会变化的字段），保证签名跨跳稳定：

```
signingInput = serialize(envelope.copy(signature=null, ttl=0, hopCount=0))
```

### 中继规则（文档 §7.3）

- `ttl <= 0` → 不中继
- 已过期 → 不中继
- 电量 < 15% 且非 critical → 不中继
- SOS / SOS Voice → **始终中继**（即使中继关闭或低电量）
- 普通语音 + 网络不佳 → 不中继
- 中继开启 → 中继

### 优先级默认值

| 消息类型 | 优先级 |
|---------|--------|
| sos, sos_voice | critical |
| safe, location, system, key_exchange, nfc_invite | high |
| text, voice | normal |
| ack | low |

## 数据库表（9 张）

| 表 | 用途 |
|----|------|
| device_identity | 本机设备身份与密钥 |
| peers | 已发现设备信息 |
| messages | 收发消息记录 |
| voice_attachments | 语音附件元数据 |
| voice_chunks | 语音分片数据 |
| seen_messages | 去重记录 |
| groups | 群组信息 |
| group_members | 群组成员 |
| relay_logs | 中继转发日志 |

## 项目结构

```
android/
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── kotlin/com/meshlink/emergency/
│   │   ├── MeshLinkApp.kt              # Application 类
│   │   ├── core/
│   │   │   ├── protocol/               # 协议层：Envelope, Constants, Messages
│   │   │   ├── models/                 # 数据模型：Peer, Identity, Group, Voice, Nfc, Location
│   │   │   ├── mesh/                   # Mesh 逻辑：Router, DedupStore, PriorityQueue
│   │   │   ├── identity/               # 加密：Ed25519 sign/verify, 密钥轮换
│   │   │   ├── voice/                  # 语音：Chunker, VoiceRecorder
│   │   │   ├── nfc/                    # NFC：NfcInvite 创建/验证/加入
│   │   │   └── storage/                # Room：Entities, Daos, MeshDatabase
│   │   ├── engine/MeshEngine.kt        # 通信引擎
│   │   ├── service/                    # Foreground Service
│   │   ├── transport/                  # 传输层：Nearby Connections, NFC Handler
│   │   └── ui/                         # Compose UI：6 个页面 + ViewModel + Theme
│   └── res/                            # 资源文件
├── build.gradle.kts
└── settings.gradle.kts

src/                                    # TypeScript 核心库（参考实现）
tests/                                  # 53 个测试
meshlink_emergency_technical_doc_revised.md  # 技术规格文档
```

## 构建与运行

### 环境要求

- Android Studio Hedgehog | 2023.1.1+
- JDK 17
- Android SDK 35
- NDK（如需 native 库）

### 构建 APK

```bash
cd android
./gradlew assembleDebug
```

APK 输出路径：`android/app/build/outputs/apk/debug/app-debug.apk`

### 安装

```bash
adb install app-debug.apk
```

### TypeScript 核心库

```bash
npm install
npm test          # 53 tests
npx tsx src/demo/multi-hop.ts   # A→B→C 三跳演示
```

## 权限说明

| 权限 | 用途 |
|------|------|
| BLUETOOTH_SCAN / ADVERTISE / CONNECT | BLE 设备发现与通信 |
| ACCESS_FINE_LOCATION | BLE 扫描必需 |
| NFC | 碰一碰信任建立 |
| RECORD_AUDIO | 语音消息录制 |
| FOREGROUND_SERVICE | 后台 Mesh 中继保活 |
| POST_NOTIFICATIONS | 前台服务通知 |

## 参考文档

完整技术规格见 [meshlink_emergency_technical_doc_revised.md](meshlink_emergency_technical_doc_revised.md)，涵盖：

- §4 功能模块详述（身份、发现、消息、语音、NFC、中继、省电）
- §6 数据库设计（9 张表完整 Schema）
- §7 协议规范（Envelope、签名域、中继伪代码）
- §8 接口定义
- §9 UI 页面设计
- §12.4 MVP 技术路线

## License

MIT
