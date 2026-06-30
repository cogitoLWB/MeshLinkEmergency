# 离线应急通信工具：详细技术文档（修订版）

> 产品暂名：**MeshLink Emergency**  
> 定位：在断网、灾害、户外、地下空间、大型活动等场景下，让手机之间通过蓝牙、Wi-Fi Direct、局域网、NFC 辅助配对等方式建立点对点通信网络，实现**无互联网文字消息、低码率语音、求助广播、附近设备发现、临时群组通信和应急状态共享**。  
> 核心目标：即使没有蜂窝网络和互联网，也能让用户在一定范围内完成基础通信。  
> 修订重点：加入**语音通信能力**、加入**NFC 入群/配对能力**、移除商业化章节，定位为公益/开源/非商业化应急工具。

---

## 1. 项目概述

### 1.1 背景

在以下场景中，传统通信方式可能失效：

- 地震、洪水、台风等自然灾害
- 大面积停电
- 基站故障
- 地下停车场、地下商场、地铁、隧道
- 山区徒步、露营、越野
- 大型演唱会、展会、体育赛事导致网络拥堵
- 出境旅行无网络
- 战乱、封控、极端应急环境

用户真正需要的是：

```text
没有互联网，也能给附近的人发消息；
没有信号，也能让家人知道我还安全；
没有服务器，也能让手机之间自动组成临时通信网络；
文字不方便时，也能发出一句简短语音。
```

目前硬件层面已有能力：

- 蓝牙 BLE
- Wi-Fi Direct
- 局域网 Wi-Fi
- Nearby Connections
- Multipeer Connectivity
- 局域广播
- NFC 近场配对
- P2P Mesh 路由

但问题是：普通用户缺少一个**消费级、低门槛、跨平台、好理解、能真正应急使用**的软件。

---

### 1.2 产品目标

建立一个手机端离线应急通信系统。

核心闭环：

```text
打开 App
→ 自动发现附近设备
→ 建立点对点连接
→ 加入临时网状网络
→ 发送文字 / 语音 / 求助 / 安全状态
→ 消息通过附近设备多跳转发
→ 无互联网情况下完成局部通信
```

---

### 1.3 产品原则

1. **离线优先**
   - 无互联网、无基站也能工作。
   - 网络可用时只是增强，不是依赖。

2. **一键可用**
   - 应急场景下不能复杂配置。
   - 用户打开 App 后自动进入“附近通信模式”。

3. **低功耗**
   - 灾害场景电量宝贵。
   - 支持省电模式、低频广播、手动刷新。

4. **隐私保护**
   - 不上传位置和聊天内容。
   - 默认匿名或临时身份。
   - 本地加密存储。

5. **抗单点故障**
   - 不依赖中心服务器。
   - 支持设备之间多跳转发。

6. **可信但不过度复杂**
   - 应急产品要简单。
   - 不做复杂社交，不做内容平台。

7. **非商业化优先**
   - 产品定位为公益、开源、社区共建型工具。
   - 不做广告、不卖会员、不做数据变现。
   - 尽量降低使用门槛，让更多人提前安装和传播。

---

## 2. 目标用户

| 用户类型 | 典型场景 | 核心需求 |
|---|---|---|
| 灾害地区普通居民 | 地震、洪水、停电 | 发出求助、确认家人安全 |
| 户外徒步/露营用户 | 山区无信号 | 队伍内通信、位置共享、短语音沟通 |
| 大型活动参与者 | 演唱会、展会网络拥堵 | 近距离找人、发送消息 |
| 地下空间用户 | 地铁、停车场、商场 | 临时通信、求助 |
| 救援志愿者 | 灾区、断网区域 | 局部信息广播、人员协同 |
| 校园/园区用户 | 网络故障、演练 | 应急通知、临时通信 |

非目标用户：

- 日常社交聊天用户
- 替代微信、Telegram 的通用即时通讯
- 高保密军事通信
- 大规模公网通信
- 长时间高清视频/直播通信场景

---

## 3. 核心场景

### 3.1 场景一：灾害断网后的求助广播

用户打开 App，点击：

```text
我需要帮助
```

选择求助类型：

- 受伤
- 被困
- 缺水
- 缺药
- 需要食物
- 需要救援
- 家人失联

系统生成求助消息：

```json
{
  "type": "sos",
  "message": "我被困，需要帮助",
  "location": {
    "lat": 31.2304,
    "lng": 121.4737,
    "accuracy": 30
  },
  "timestamp": 1782797469000,
  "ttl": 8
}
```

消息通过附近设备多跳转发。

关键点：

- 允许无网络发送
- 可携带粗略定位
- 附近设备可自动转发
- 消息有过期时间，避免无限传播

---

### 3.2 场景二：家人之间离线报平安

家人提前建立一个家庭应急组。

断网后，每个人可以点击：

```text
我安全
```

其他家人如果在多跳范围内，能收到：

```text
妈妈 10:42 报平安，距离约 300 米，电量 42%
```

关键点：

- 可提前绑定家庭组
- 离线环境下使用预共享密钥加密
- 只共享必要信息

---

### 3.3 场景三：户外队伍通信

徒步队伍在无信号山区使用 App。

功能：

- 队伍文字消息
- 短语音消息
- 队员距离提示
- 离线地图标记
- 掉队提醒
- 电量共享
- 最后可见位置

关键点：

- 更强调队伍内可靠通信
- 可支持手动中继
- 消息优先级低于 SOS
- 语音应限制时长和码率，避免挤占通道

---

### 3.4 场景四：大型活动现场找人

演唱会、展会网络拥堵，微信消息发不出去。

用户打开 App，进入“附近找人模式”：

```text
我在 3 号门附近
```

朋友在附近范围内收到。

关键点：

- 不一定需要 GPS
- 可通过蓝牙近场发现
- 可通过 NFC 快速加入临时活动组
- 更偏短距离点对点通信

---

### 3.5 场景五：无法打字时发送短语音

应急环境中，用户可能出现以下情况：

- 手受伤，无法打字
- 环境混乱，打字效率低
- 老人不会快速输入文字
- 户外行进中不方便输入
- 需要快速说明位置或情况

此时用户可以长按录音：

```text
“我在地下二层 B 区，旁边有三个人，需要水和药。”
```

系统将语音压缩为低码率音频并通过 Mesh 网络转发。

设计原则：

- 语音是补充能力，不是主通信方式
- 默认短语音，建议 5-15 秒
- SOS 语音优先级高于普通语音
- 普通语音可设置为只在直连或强连接下发送
- 弱连接场景下自动转写为文字摘要，可选

---

## 4. 核心功能模块

### 4.1 设备发现模块

目标：在没有互联网的情况下发现附近同样安装 App 的设备。

| 技术 | 平台 | 作用 |
|---|---|---|
| BLE Advertising | iOS / Android | 低功耗广播设备存在 |
| BLE Scanning | iOS / Android | 扫描附近设备 |
| Wi-Fi Direct | Android | 建立高速 P2P 连接 |
| Nearby Connections | Android | 设备发现和连接 |
| Multipeer Connectivity | iOS | iOS 设备之间 P2P 通信 |
| Local Network Bonjour | iOS / Android | 同一 Wi-Fi 下设备发现 |
| NFC | iOS / Android | 近场加入群组、交换群组密钥或配对信息 |
| QR Code | 全平台 | 手动加入群组或交换密钥 |

设备广播内容：

```json
{
  "protocol": "meshlink-v1",
  "device_ephemeral_id": "a8f7c2e1",
  "capability": ["ble", "wifi", "relay", "voice", "nfc"],
  "battery_level": 62,
  "public_key_hash": "f3a9c1"
}
```

说明：

- `device_ephemeral_id` 定期轮换
- 不包含手机号、昵称、真实 ID
- 只广播必要连接信息

---

### 4.2 点对点连接模块

连接方式优先级：

```text
同一局域网 TCP/UDP
> Wi-Fi Direct
> Nearby Connections
> Multipeer Connectivity
> BLE GATT
```

原因：

- 局域网速度最快
- Wi-Fi Direct 适合 Android 高吞吐
- Multipeer 适合 iOS 生态
- BLE 低功耗但带宽低，适合短消息和发现

连接状态机：

```text
idle
  ↓
scanning
  ↓
peer_found
  ↓
handshaking
  ↓
connected
  ↓
syncing_messages
  ↓
relay_ready
```

异常状态：

```text
connection_failed
peer_lost
battery_saving
permission_missing
```

---

### 4.3 网状网络 Mesh 模块

目标：让消息不只发给直接连接的设备，还能通过中间设备转发。

例如：

```text
A 无法直接连接 C
A → B → C
```

消息转发字段：

```json
{
  "message_id": "uuid",
  "source_id": "device_a",
  "destination_id": "broadcast",
  "created_at": 1782797469000,
  "ttl": 6,
  "hop_count": 1,
  "priority": "normal",
  "payload": {}
}
```

TTL 机制：

```text
ttl = 0 时停止转发
```

去重机制：

```text
seen_message_ids
```

缓存时间建议：

```text
普通消息：30 分钟
SOS 消息：6 小时
系统广播：1 小时
语音消息：普通语音 30 分钟，SOS 语音 6 小时
```

---

### 4.4 消息类型模块

| 类型 | 描述 | 优先级 |
|---|---|---|
| text | 普通文字消息 | normal |
| voice | 短语音消息 | normal / high |
| sos | 求助消息 | critical |
| sos_voice | 求助语音消息 | critical |
| safe | 报平安消息 | high |
| location | 位置共享 | high |
| system | 系统广播 | high |
| group | 群组消息 | normal |
| ack | 消息确认 | low |
| key_exchange | 密钥交换 | high |
| nfc_invite | NFC 入群信息 | high |

普通文字消息：

```json
{
  "type": "text",
  "content": "我在3号门附近",
  "sender_name": "临时用户8321",
  "timestamp": 1782797469000
}
```

短语音消息：

```json
{
  "type": "voice",
  "audio_codec": "opus",
  "duration_ms": 8000,
  "size_bytes": 6400,
  "audio_payload": "base64_encoded_audio_chunk_or_reference",
  "transcript": "可选的本地语音转文字结果",
  "timestamp": 1782797469000
}
```

SOS 消息：

```json
{
  "type": "sos",
  "sos_type": "injured",
  "content": "有人受伤，需要帮助",
  "location": {
    "lat": 31.2304,
    "lng": 121.4737,
    "accuracy": 50
  },
  "battery_level": 34,
  "timestamp": 1782797469000
}
```

SOS 语音消息：

```json
{
  "type": "sos_voice",
  "sos_type": "trapped",
  "audio_codec": "opus",
  "duration_ms": 10000,
  "size_bytes": 8000,
  "audio_payload": "base64_encoded_audio",
  "location": {
    "lat": 31.2304,
    "lng": 121.4737,
    "accuracy": 80
  },
  "battery_level": 21,
  "timestamp": 1782797469000
}
```

报平安消息：

```json
{
  "type": "safe",
  "content": "我安全",
  "location_sharing": "approximate",
  "battery_level": 56,
  "timestamp": 1782797469000
}
```

---

### 4.5 语音通信模块

语音不是替代文字，而是应急场景下的重要补充能力。

#### 4.5.1 语音类型

| 类型 | 场景 | 建议 |
|---|---|---|
| 普通短语音 | 队伍沟通、附近找人 | 5-15 秒 |
| SOS 语音 | 求助、受伤、被困 | 5-20 秒 |
| 家庭语音 | 家人报平安 | 5-10 秒 |
| 救援广播语音 | 志愿者或管理员广播 | 10-30 秒，需权限控制 |

#### 4.5.2 编码方案

推荐音频编码：

```text
Opus
```

原因：

- 低码率下语音清晰
- 延迟低
- 抗丢包能力较好
- 适合弱网络和 P2P 场景

推荐参数：

```text
采样率：8kHz / 16kHz
码率：6-12 kbps
声道：Mono
格式：Opus in Ogg 或裸 Opus frame
```

粗略大小估算：

```text
8 kbps ≈ 1 KB/s
10 秒语音 ≈ 10 KB 左右
```

这比图片、视频轻很多，在 Wi-Fi Direct / Nearby / Multipeer 下可行；在 BLE 下则需要谨慎分片传输。

#### 4.5.3 传输策略

根据连接质量自动选择策略：

| 连接情况 | 策略 |
|---|---|
| Wi-Fi Direct / Nearby 高速连接 | 可直接发送语音 |
| iOS Multipeer | 可直接发送短语音 |
| 同一局域网 | 可直接发送语音 |
| BLE 低速连接 | 限制语音，仅允许 SOS 短语音或语音转文字 |
| 多跳 Mesh 拥堵 | 优先文字，语音延迟发送 |
| 电量低于 15% | 默认不发普通语音，只允许 SOS 语音 |

#### 4.5.4 分片传输

语音消息需要分片：

```json
{
  "message_id": "uuid",
  "chunk_index": 0,
  "chunk_count": 8,
  "chunk_size": 1024,
  "payload": "base64_chunk",
  "checksum": "sha256"
}
```

接收端在所有分片收到后合成音频。

超时策略：

```text
普通语音：30 秒未收齐则标记不完整
SOS 语音：可重复请求缺失分片，或显示已收到部分
```

#### 4.5.5 语音转文字，可选

如果设备支持本地语音识别，可在发送端本地生成文字摘要：

```text
语音 + 文字摘要一起发送
```

优点：

- 弱连接下可以只转发文字摘要
- 接收方即使无法播放，也能看懂大意
- SOS 场景更可靠

注意：

- 尽量使用本地语音识别
- 无网环境不能依赖云端 ASR
- 语音识别失败不影响原始语音发送

#### 4.5.6 语音优先级

```text
SOS 语音 > SOS 文字 > 报平安 > 家庭文字 > 普通文字 > 普通语音
```

普通语音不应阻塞 SOS 和报平安消息。

---

### 4.6 群组模块

群组类型：

| 类型 | 场景 |
|---|---|
| 家庭应急组 | 家人之间报平安 |
| 户外队伍组 | 徒步、露营 |
| 临时活动组 | 展会、演唱会 |
| 救援协作组 | 志愿者、救援人员 |
| 匿名附近频道 | 灾害附近广播 |

加入群组方式：

1. 扫码加入
2. 输入短码加入
3. 近距离碰一碰加入
4. 提前邀请
5. 离线导入群组密钥
6. **NFC 贴一贴加入**

---

### 4.7 NFC 入群与近场配对模块

NFC 很适合“近距离可信加入群组”，尤其适合家庭、户外队伍、临时救援小组和线下活动。

#### 4.7.1 NFC 能做什么

NFC 不适合传大量消息，但很适合传递：

- 群组邀请信息
- 群组 ID
- 临时入群 token
- 公钥摘要
- 配对握手信息
- 离线应急组配置
- 加密密钥的封装信息

典型流程：

```text
A 创建家庭应急组
→ A 打开“用 NFC 邀请”
→ B 手机贴近 A 手机
→ B 收到群组邀请
→ B 确认加入
→ 双方完成密钥交换
```

#### 4.7.2 NFC 入群数据结构

```json
{
  "type": "meshlink_nfc_invite",
  "version": "1.0",
  "group_id": "uuid",
  "group_name": "家庭应急组",
  "group_type": "family",
  "invite_token": "short_lived_token",
  "creator_public_key": "base64",
  "key_exchange_hint": "x25519",
  "expires_at": 1782801069000
}
```

#### 4.7.3 NFC 安全策略

NFC 的优势是距离极短，但仍需要安全设计：

- 入群 token 短期有效
- 用户必须手动确认加入
- 不通过 NFC 明文传长期群组密钥
- NFC 只传邀请和密钥交换材料
- 真正群组密钥通过 ECDH 派生或加密下发
- 入群后显示成员身份供确认

#### 4.7.4 NFC 适用场景

| 场景 | 用法 |
|---|---|
| 家庭准备 | 家人手机贴一贴加入家庭应急组 |
| 户外出发前 | 队长手机作为邀请端，队员依次贴一贴加入 |
| 活动现场 | 主办方设置 NFC 标签，参与者贴一贴加入临时频道 |
| 救援小队 | 队员现场快速加入协作组 |
| 老人使用 | 子女帮老人手机贴一贴完成配置 |

#### 4.7.5 NFC 标签支持

除了手机对手机，也可以支持 NFC 标签：

```text
NFC 标签中写入群组邀请 URL / NDEF payload
用户贴近标签 → App 打开 → 加入指定离线组
```

适合：

- 学校应急演练点
- 景区游客中心
- 户外营地
- 社区公告栏
- 避难所入口

#### 4.7.6 平台限制

iOS：

- 支持读取 NFC 标签
- 后台 NFC 能力有限
- 手机对手机 NFC 能力受系统限制，实际体验需要验证

Android：

- NFC 能力更灵活
- 支持 Reader Mode、NDEF、Host Card Emulation，具体依设备而定
- 手机贴一贴体验更可控

建议：

```text
NFC 入群作为便捷增强能力；
二维码入群作为所有平台的兜底方案。
```

---

### 4.8 群组数据结构

```json
{
  "group_id": "uuid",
  "group_name": "家庭应急组",
  "group_type": "family",
  "created_at": 1782797469000,
  "encryption": "shared_key",
  "join_methods": ["qr", "nfc", "short_code"],
  "members": [
    {
      "member_id": "uuid",
      "display_name": "妈妈",
      "public_key": "base64",
      "role": "member"
    }
  ]
}
```

---

### 4.9 加密与身份模块

安全目标：

- 防止陌生人读取家庭组消息
- 防止消息被随意伪造
- 保持匿名频道的低门槛
- 应急场景下不过度复杂

身份类型：

| 身份 | 描述 |
|---|---|
| 匿名临时身份 | 默认模式，适合附近广播 |
| 可信联系人身份 | 家人、朋友、队友 |
| 群组身份 | 加入特定应急组 |
| 救援身份 | 可选认证，后期版本 |

密钥设计：

```text
Ed25519 / X25519
```

用途：

- Ed25519：消息签名
- X25519：密钥交换

每次会话生成临时密钥：

```text
ephemeral session key
```

加密方案：

| 场景 | 方案 |
|---|---|
| 匿名附近广播 | 默认不加密或只签名 |
| 家庭组消息 | 群组共享密钥加密 |
| 点对点私聊 | ECDH 建立会话密钥 |
| SOS 消息 | 可公开转发，签名防伪 |
| 位置消息 | 默认加密，仅组内可见 |
| NFC 入群 | NFC 传邀请材料，密钥通过握手建立 |
| 语音消息 | 与对应文字消息采用同级加密策略 |

---

### 4.10 位置共享模块

定位来源：

- GPS
- 基站定位，若可用
- Wi-Fi 定位，若可用
- 用户手动标记
- 地图离线缓存
- 蓝牙近场距离估计

位置精度模式：

| 模式 | 描述 |
|---|---|
| 不共享 | 默认隐私模式 |
| 模糊位置 | 约 100-500 米范围 |
| 精确位置 | 仅可信组可见 |
| 手动位置 | 用户手动选择位置 |
| 最后已知位置 | 无 GPS 时使用历史位置 |

位置消息示例：

```json
{
  "type": "location",
  "sharing_mode": "approximate",
  "lat": 31.2304,
  "lng": 121.4737,
  "accuracy": 300,
  "source": "gps",
  "timestamp": 1782797469000
}
```

---

### 4.11 电量与省电模块

应急场景省电策略：

| 模式 | 行为 |
|---|---|
| 标准模式 | 持续扫描 + 自动连接 |
| 省电模式 | 间歇扫描，每 30-60 秒一次 |
| 极限省电 | 手动刷新，关闭后台扫描 |
| 中继模式 | 电量充足设备承担更多转发 |
| 低电量模式 | 只接收 SOS 和家庭消息 |

电量策略：

```text
电量 > 60%：可作为中继节点，可发送普通语音
电量 30%-60%：正常通信，限制长语音
电量 15%-30%：降低扫描频率，普通语音延后
电量 < 15%：建议极限省电，只保留求助、报平安和 SOS 语音能力
```

---

### 4.12 权限管理模块

必需权限：

| 权限 | 用途 |
|---|---|
| 蓝牙 | 设备发现与近距离通信 |
| 局域网 | 同 Wi-Fi 下通信 |
| Wi-Fi 状态 | 判断网络与 P2P 能力 |
| 位置 | BLE 扫描、GPS 定位 |
| 通知 | 收到求助或消息提醒 |
| 麦克风 | 录制短语音 |
| NFC | 贴一贴入群、读取 NFC 标签 |

可选权限：

| 权限 | 用途 |
|---|---|
| 后台定位 | 持续共享位置 |
| 后台蓝牙 | 后台接收消息 |
| 相机 | 扫码加入群组 |
| 文件 | 离线地图包导入 |

---

## 5. 技术架构

### 5.1 总体架构

```text
移动端 App
  ├── UI 层
  ├── 权限管理
  ├── 设备发现
  ├── NFC 入群/配对
  ├── P2P 连接管理
  ├── Mesh 路由
  ├── 消息收发
  ├── 语音录制/编码/播放
  ├── 加密签名
  ├── 本地数据库
  ├── 离线地图
  └── 省电策略

可选云服务
  ├── 公钥备份，可选
  ├── 群组配置备份，可选
  ├── 离线地图下载，可选
  ├── 灾害公告同步，可选
  └── 版本更新与安全公告

本地数据层
  ├── SQLite
  ├── 消息队列
  ├── 语音分片缓存
  ├── 密钥存储
  ├── 群组配置
  └── 设备缓存
```

---

### 5.2 推荐技术栈

移动端推荐：

```text
Flutter
```

原因：

- iOS / Android 双端开发效率高
- UI 一致性好
- 适合快速 MVP
- 可通过原生插件接入 BLE / Nearby / Multipeer / NFC / 音频能力

核心通信层需要原生实现：

```text
Android：Kotlin
iOS：Swift
Flutter：通过 MethodChannel 调用原生通信能力
```

Android 通信技术：

```text
Kotlin
Nearby Connections API
Bluetooth LE
Wi-Fi Direct
NFC / NDEF / Reader Mode
AudioRecord / Opus Codec
Foreground Service
Room / SQLCipher
```

iOS 通信技术：

```text
Swift
MultipeerConnectivity
CoreBluetooth
Network.framework
Bonjour
Core NFC
AVAudioRecorder / AVAudioEngine
Keychain
Background Modes
```

后端：MVP 可以无后端。如果后期需要公益组织分发地图包、灾害公告或开源更新，可使用轻量后端。

---

## 6. 核心数据模型

### 6.1 DeviceIdentity 设备身份表

```sql
CREATE TABLE device_identity (
    id TEXT PRIMARY KEY,
    device_name TEXT,
    long_term_public_key TEXT NOT NULL,
    long_term_private_key_encrypted TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);
```

### 6.2 Peer 发现设备表

```sql
CREATE TABLE peers (
    id TEXT PRIMARY KEY,
    ephemeral_id TEXT,
    public_key TEXT,
    display_name TEXT,
    last_seen_at INTEGER,
    connection_type TEXT,
    signal_strength INTEGER,
    battery_level INTEGER,
    capabilities TEXT,
    trust_level TEXT DEFAULT 'unknown'
);
```

### 6.3 Message 消息表

```sql
CREATE TABLE messages (
    id TEXT PRIMARY KEY,
    source_id TEXT NOT NULL,
    destination_id TEXT,
    group_id TEXT,
    message_type TEXT NOT NULL,
    priority TEXT DEFAULT 'normal',
    payload_encrypted TEXT,
    payload_plain TEXT,
    signature TEXT,
    ttl INTEGER DEFAULT 6,
    hop_count INTEGER DEFAULT 0,
    status TEXT DEFAULT 'pending',
    created_at INTEGER NOT NULL,
    received_at INTEGER,
    expires_at INTEGER
);
```

### 6.4 VoiceAttachment 语音附件表

```sql
CREATE TABLE voice_attachments (
    id TEXT PRIMARY KEY,
    message_id TEXT NOT NULL,
    codec TEXT DEFAULT 'opus',
    duration_ms INTEGER,
    size_bytes INTEGER,
    local_path TEXT,
    transcript TEXT,
    checksum TEXT,
    created_at INTEGER NOT NULL
);
```

### 6.5 VoiceChunk 语音分片表

```sql
CREATE TABLE voice_chunks (
    id TEXT PRIMARY KEY,
    message_id TEXT NOT NULL,
    chunk_index INTEGER NOT NULL,
    chunk_count INTEGER NOT NULL,
    payload_path TEXT,
    checksum TEXT,
    received BOOLEAN DEFAULT FALSE,
    created_at INTEGER NOT NULL
);
```

### 6.6 SeenMessage 去重表

```sql
CREATE TABLE seen_messages (
    message_id TEXT PRIMARY KEY,
    first_seen_at INTEGER NOT NULL,
    source_id TEXT,
    expires_at INTEGER NOT NULL
);
```

### 6.7 Group 群组表

```sql
CREATE TABLE groups (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    group_type TEXT,
    shared_key_encrypted TEXT,
    join_methods TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);
```

### 6.8 GroupMember 群成员表

```sql
CREATE TABLE group_members (
    id TEXT PRIMARY KEY,
    group_id TEXT NOT NULL,
    member_public_key TEXT NOT NULL,
    display_name TEXT,
    role TEXT DEFAULT 'member',
    trusted BOOLEAN DEFAULT FALSE,
    created_at INTEGER NOT NULL
);
```

### 6.9 RelayLog 转发日志表

```sql
CREATE TABLE relay_logs (
    id TEXT PRIMARY KEY,
    message_id TEXT NOT NULL,
    from_peer_id TEXT,
    to_peer_id TEXT,
    relay_status TEXT,
    relay_at INTEGER NOT NULL
);
```

---

## 7. 消息协议设计

### 7.1 消息 Envelope

所有消息外层统一格式：

```json
{
  "version": "1.0",
  "message_id": "uuid",
  "source_id": "source_device_id",
  "destination_id": "broadcast_or_device_or_group",
  "group_id": "optional_group_id",
  "message_type": "text",
  "priority": "normal",
  "created_at": 1782797469000,
  "expires_at": 1782801069000,
  "ttl": 6,
  "hop_count": 0,
  "encryption": {
    "type": "none/group/e2e",
    "key_id": "optional"
  },
  "payload": "base64_or_json",
  "signature": "base64_signature"
}
```

### 7.2 消息优先级

| 优先级 | 处理方式 |
|---|---|
| critical | 立即发送、优先转发、重复广播 |
| high | 优先发送 |
| normal | 正常排队 |
| low | 网络空闲时发送 |

建议优先级：

```text
critical：SOS、SOS 语音
high：报平安、家庭位置、系统应急广播
normal：普通文字、群组文字
low：普通语音、非紧急附件
```

### 7.3 消息转发规则

伪代码：

```python
def handle_incoming_message(message, from_peer):
    if message.message_id in seen_messages:
        return

    save_to_seen_messages(message.message_id)

    if not verify_signature(message):
        mark_as_untrusted(message)

    if is_for_me(message):
        deliver_to_user(message)

    if should_relay(message):
        relay_message(message, exclude_peer=from_peer)
```

should_relay 规则：

```python
def should_relay(message):
    if message.ttl <= 0:
        return False

    if message.expires_at < now():
        return False

    if battery_level < 15 and message.priority != "critical":
        return False

    if message.message_type in ["sos", "sos_voice"]:
        return True

    if message.message_type == "voice" and network_quality_is_poor():
        return False

    if user_settings.relay_enabled:
        return True

    return False
```

转发时修改字段：

```json
{
  "ttl": "ttl - 1",
  "hop_count": "hop_count + 1"
}
```

注意：

- 原始 payload 不变
- 原始签名不变
- 中继节点可追加 relay metadata，但不能修改消息正文

---

## 8. API 与本地接口设计

由于产品离线优先，核心接口主要是客户端内部接口。

### 8.1 创建消息

```typescript
interface CreateMessageInput {
  type: "text" | "voice" | "sos" | "sos_voice" | "safe" | "location";
  content?: string;
  voiceFilePath?: string;
  transcript?: string;
  groupId?: string;
  destinationId?: string;
  priority?: "critical" | "high" | "normal" | "low";
  location?: LocationPayload;
}
```

### 8.2 发送消息

```typescript
interface SendMessageResult {
  messageId: string;
  status: "queued" | "sent" | "partially_sent" | "failed";
  sentPeers: string[];
}
```

### 8.3 发现设备

```typescript
interface PeerInfo {
  peerId: string;
  ephemeralId: string;
  displayName?: string;
  connectionType: "ble" | "wifi_direct" | "nearby" | "multipeer" | "lan";
  signalStrength?: number;
  batteryLevel?: number;
  capabilities?: string[];
  lastSeenAt: number;
}
```

### 8.4 通信引擎接口

```typescript
interface MeshEngine {
  startScanning(): Promise<void>;
  stopScanning(): Promise<void>;
  connect(peerId: string): Promise<void>;
  disconnect(peerId: string): Promise<void>;
  sendMessage(message: MeshMessage): Promise<SendMessageResult>;
  onMessage(callback: (message: MeshMessage) => void): void;
  onPeerFound(callback: (peer: PeerInfo) => void): void;
  onPeerLost(callback: (peerId: string) => void): void;
}
```

### 8.5 NFC 入群接口

```typescript
interface NfcInvitePayload {
  type: "meshlink_nfc_invite";
  version: string;
  groupId: string;
  groupName: string;
  groupType: "family" | "outdoor" | "event" | "rescue";
  inviteToken: string;
  creatorPublicKey: string;
  expiresAt: number;
}

interface NfcJoinResult {
  groupId: string;
  status: "joined" | "pending_confirmation" | "expired" | "failed";
}
```

### 8.6 语音接口

```typescript
interface VoiceRecorder {
  startRecording(maxDurationSeconds: number): Promise<void>;
  stopRecording(): Promise<VoiceRecordingResult>;
  cancelRecording(): Promise<void>;
}

interface VoiceRecordingResult {
  filePath: string;
  codec: "opus";
  durationMs: number;
  sizeBytes: number;
  transcript?: string;
}
```

---

## 9. 客户端页面设计

### 9.1 首页：应急通信面板

核心信息：

```text
当前状态：离线通信已开启
附近设备：7 个
已连接设备：3 个
可中继：是
电量：56%
```

主要按钮：

- 我安全
- 我需要帮助
- 发送消息
- 按住说话
- 附近的人
- 家庭组
- NFC 加入群组
- 省电模式

---

### 9.2 SOS 页面

展示大按钮：

```text
我需要帮助
```

选择类型：

- 受伤
- 被困
- 缺水
- 缺药
- 需要食物
- 需要联系家人
- 其他

支持两种发送方式：

```text
发送文字求助
按住录制语音求助
```

发送前确认：

```text
这条求助会通过附近设备转发。
是否附带当前位置？
```

选项：

- 附带精确位置
- 附带模糊位置
- 不附带位置

---

### 9.3 附近设备页面

展示：

```text
附近发现 7 台设备
已连接 3 台
可作为中继 2 台
```

设备列表：

```text
临时用户 A82F   信号强   电量 74%   支持语音
临时用户 C91D   信号中   电量未知
家庭成员：妈妈   最近可见 2 分钟前
```

---

### 9.4 消息页面

分频道：

- 附近广播
- 家庭组
- 徒步队伍
- SOS 消息
- 系统公告

消息输入区：

```text
[输入文字] [按住说话] [发送位置] [我安全]
```

消息标识：

```text
已发送给 3 个附近设备
已被转发 2 跳
尚未确认送达
```

---

### 9.5 NFC 入群页面

流程：

```text
创建/选择群组
→ 点击“用 NFC 邀请”
→ 让对方手机贴近
→ 对方确认加入
→ 显示加入成功
```

页面文案：

```text
把两台手机靠近，即可离线加入这个应急组。
如果 NFC 不可用，也可以使用二维码加入。
```

---

### 9.6 地图页面

功能：

- 离线地图
- 自己位置
- 家人最后位置
- SOS 来源位置
- 手动标记避难点
- 手动标记危险区域

MVP 可先不做完整地图，只显示经纬度和距离。

---

## 10. 权限与平台限制

### 10.1 iOS 限制

iOS 后台蓝牙和 P2P 能力限制较多。

可行方案：

- 前台使用 MultipeerConnectivity
- BLE 做轻量发现
- Core NFC 读取 NFC 标签
- 手机对手机 NFC 入群体验需单独验证
- 后台能力有限，需要合理告知用户
- 使用 Background Modes，但审核需谨慎
- 不能承诺 App 被杀死后仍可持续中继

### 10.2 Android 限制

Android 更开放，但权限复杂：

- Android 12+ 蓝牙权限拆分
- 扫描 BLE 可能需要位置权限
- 后台服务需要 Foreground Service
- 不同厂商后台策略不一致
- Wi-Fi Direct 体验可能因机型差异不稳定
- NFC 支持情况取决于机型

### 10.3 跨平台现实问题

iOS 和 Android 之间直接 P2P 并不总是稳定。

建议策略：

```text
Android ↔ Android：Nearby Connections / Wi-Fi Direct / NFC 辅助入群
iOS ↔ iOS：MultipeerConnectivity / Core NFC 标签辅助入群
iOS ↔ Android：BLE + 局域网 + QR/NFC 标签/手动桥接
```

跨平台 Mesh 是难点，MVP 不应承诺完全无缝。

---

## 11. 安全与滥用防护

### 11.1 潜在风险

| 风险 | 描述 |
|---|---|
| 虚假 SOS | 恶意发送假求助 |
| 垃圾广播 | 附近频道被刷屏 |
| 位置泄露 | 用户精确位置被陌生人看到 |
| 身份伪造 | 冒充救援人员或家人 |
| 消息重放 | 旧消息被重复传播 |
| 电量消耗 | 恶意消息导致设备频繁转发 |
| 语音滥用 | 发送大量语音占用带宽或骚扰用户 |
| NFC 误加入 | 用户误触 NFC 标签加入陌生群组 |

### 11.2 防护措施

虚假 SOS：SOS 消息带签名、允许标记可信来源、限制单设备发送频率、显示“未验证来源”。

垃圾广播：匿名广播限频、本地屏蔽设备、优先显示可信组消息、低优先级消息延迟转发。

位置泄露：默认不共享精确位置、SOS 时明确询问、家庭组内加密共享、位置消息自动过期。

消息重放：`message_id` 去重、`created_at` 和 `expires_at`、签名验证、TTL 限制。

电量消耗：低电量限制中继、限制同一来源消息速率、批量转发、省电扫描。

语音滥用：限制普通语音时长、限制普通语音频率、优先传 SOS 和文字、允许用户关闭陌生人语音。

NFC 误加入：用户必须确认加入、显示群组来源、邀请 token 短期有效、默认不自动加入陌生群组。

---

## 12. MVP 版本规划

### 12.1 MVP 目标

验证核心假设：

1. 手机无互联网时能发现附近设备。
2. 附近设备之间能发送文字消息。
3. SOS 消息能被附近设备接收并转发。
4. 用户能理解并愿意开启离线通信模式。
5. 短语音在直连或强连接环境下可用。
6. NFC 或二维码能显著降低入群门槛。

### 12.2 MVP 必做功能

- 本地匿名身份
- 附近设备发现
- 点对点文字消息
- 附近广播频道
- SOS 求助消息
- 报平安按钮
- 短语音录制与发送，优先直连场景
- NFC 入群原型，二维码兜底
- 消息 TTL
- 消息去重
- 本地消息存储
- 基础省电模式
- 权限引导

### 12.3 MVP 暂不做

- 复杂账号系统
- 大规模云同步
- 完整离线地图
- 视频通信
- 长语音频道
- 复杂救援组织认证
- 多平台完全无缝 Mesh
- 强安全端到端协议全套实现

### 12.4 MVP 推荐技术路线

Android 优先版本：

```text
Kotlin
Nearby Connections API
Bluetooth LE
NFC / NDEF
Opus Codec
Room / SQLite
Foreground Service
Jetpack Compose
```

优点：

- 快速验证 P2P 连接
- Nearby Connections 封装度高
- Android 用户设备间通信更容易
- NFC 能力更灵活

iOS 第二阶段：

```text
Swift
MultipeerConnectivity
CoreBluetooth
Core NFC
AVAudioRecorder / AVAudioEngine
CoreLocation
Keychain
SwiftUI
```

Flutter 跨平台 UI：

```text
Flutter UI
Android 原生通信插件
iOS 原生通信插件
MethodChannel 桥接
```

---

## 13. 开发排期

### 第 1-2 周：技术验证

目标：验证设备发现、消息发送、NFC 入群、短语音传输。

任务：

- Android Nearby Connections Demo
- BLE 广播和扫描 Demo
- NFC NDEF 入群 Demo
- Opus 录音压缩 Demo
- 本地匿名身份生成
- 两台手机之间发送文字
- 两台手机之间发送 5-10 秒短语音
- 权限流程验证

产出：

```text
P2P 通信 + NFC 入群 + 短语音技术可行性报告
```

### 第 3-4 周：MVP 通信核心

任务：

- 设备发现模块
- 连接管理模块
- 消息协议 Envelope
- 消息发送和接收
- 消息本地存储
- 附近广播频道

### 第 5 周：SOS、报平安与语音

任务：

- SOS 页面
- 报平安按钮
- 语音录制和播放
- 语音压缩和分片
- 消息优先级
- 位置权限和位置附带
- 消息过期机制

### 第 6 周：基础 Mesh 转发

任务：

- TTL
- hop_count
- seen_message_ids 去重
- 转发队列
- 中继开关
- 电量策略
- 普通语音转发限制
- SOS 语音优先转发

### 第 7 周：NFC 入群与省电稳定性

任务：

- NFC 邀请生成
- NFC 标签读取
- 入群确认页面
- 二维码兜底
- 前台服务
- 扫描频率控制
- 连接断开重连
- 异常处理
- 日志系统

### 第 8 周：内测

任务：

- 多设备测试
- 地下空间测试
- 无网环境测试
- 大型空间距离测试
- NFC 入群测试
- 短语音传输测试
- 功耗测试
- UI 优化

---

## 14. 测试方案

### 14.1 功能测试

| 测试项 | 目标 |
|---|---|
| 无网络设备发现 | 飞行模式下能发现附近设备 |
| 点对点消息 | A 能给 B 发消息 |
| 广播消息 | A 的消息能被多个设备收到 |
| Mesh 转发 | A 通过 B 把消息发给 C |
| SOS 优先级 | SOS 优先于普通消息转发 |
| 短语音发送 | 5-10 秒语音可在直连下送达 |
| SOS 语音 | SOS 语音可优先发送和转发 |
| NFC 入群 | 两台设备或 NFC 标签可完成入群 |
| 去重 | 同一消息不会反复显示 |
| TTL | 超过跳数后不再转发 |
| 断线重连 | 设备离开后回来能重新连接 |

### 14.2 场景测试

| 场景 | 测试内容 |
|---|---|
| 地下停车场 | 无网络发现和通信 |
| 山区户外 | 远距离、多设备中继、短语音 |
| 大型活动 | 设备密集情况下稳定性 |
| 低电量 | 省电策略是否生效 |
| 家庭准备 | NFC/二维码加入家庭应急组 |
| 灾害演练 | SOS 流程是否足够简单 |

### 14.3 性能指标

| 指标 | MVP 目标 |
|---|---|
| 附近设备发现时间 | 5-15 秒 |
| 点对点消息延迟 | < 3 秒 |
| 一跳广播延迟 | < 5 秒 |
| 三跳消息延迟 | < 20 秒 |
| 5-10 秒语音直连送达 | < 10 秒 |
| 普通消息送达率 | > 80%，测试环境 |
| SOS 消息送达率 | > 90%，测试环境 |
| 一小时耗电 | < 8%-12%，标准模式 |
| 一小时耗电 | < 3%-5%，省电模式 |

---

## 15. 非商业化与开源策略

该产品不建议商业化，原因：

1. 应急工具需要最大化普及率，收费会降低安装意愿。
2. 商业化容易引入广告、数据采集、会员墙，与隐私和公益目标冲突。
3. Mesh 工具的价值依赖安装密度，越多人免费使用，网络越有价值。
4. 灾害和求助场景不适合用会员权益区分能力。
5. 用户信任是核心资产，开源和透明比商业变现更重要。

推荐定位：

```text
公益项目 / 开源项目 / 社区共建应急工具
```

### 15.1 可持续维护方式

不商业化不代表不能持续维护，可采用：

- 开源社区贡献
- 公益基金支持
- 高校实验室合作
- 应急管理机构合作
- 户外组织共建
- 企业公益 CSR 支持
- 捐赠制维护
- 基础设施成本公开透明

### 15.2 功能公平原则

以下功能不应收费：

- SOS 求助
- 报平安
- 附近通信
- 家庭应急组
- 短语音求助
- NFC/二维码入群
- 基础 Mesh 转发

如未来存在组织版，也应只面向机构部署与培训服务，不影响普通用户免费使用核心应急能力。

---

## 16. 风险与限制

### 16.1 技术限制

- 手机 P2P 通信距离有限
- iOS / Android 跨平台连接困难
- 后台运行能力受系统限制
- 多跳 Mesh 在移动环境下不稳定
- 不同厂商 Android 后台策略差异大
- 蓝牙带宽低，不适合图片、视频、长语音
- NFC 适合入群和配对，不适合持续通信
- 语音传输依赖连接质量，弱连接下可能延迟或失败

### 16.2 产品风险

- 用户平时不用，应急时可能没装
- 权限要求多，用户可能拒绝
- 应急场景下用户紧张，操作必须极简
- 如果没有足够多人安装，Mesh 效果有限
- 虚假求助和垃圾消息需要控制
- 语音可能被滥用，因此需要限制时长和频率

### 16.3 合规风险

需注意：

- 不得误导用户认为一定能救命
- 不得宣传替代官方救援通信
- 位置数据属于敏感个人信息
- 语音可能包含敏感个人信息
- 救援相关功能需要明确免责声明
- 若接入官方灾害信息，需要可靠来源

推荐表述：

```text
本工具用于无网络环境下的近距离辅助通信，不能保证所有场景下必然送达，不能替代官方救援渠道。
```

---

## 17. 核心指标

### 17.1 技术指标

| 指标 | 含义 |
|---|---|
| 设备发现成功率 | 是否能找到附近设备 |
| 平均发现时间 | 打开 App 后多久发现设备 |
| 一跳消息送达率 | 直接连接消息可靠性 |
| 多跳消息送达率 | Mesh 转发可靠性 |
| 平均消息延迟 | 发送到接收耗时 |
| 语音消息送达率 | 短语音是否可用 |
| NFC 入群成功率 | 贴一贴入群是否稳定 |
| 单小时耗电 | 应急可持续性 |
| 崩溃率 | 稳定性 |

### 17.2 产品指标

| 指标 | 含义 |
|---|---|
| 权限授权率 | 用户是否愿意开启关键权限 |
| 首次成功连接率 | 用户是否能快速体验到价值 |
| SOS 流程完成率 | 应急路径是否简单 |
| 家庭组创建率 | 用户是否愿意提前准备 |
| NFC/二维码入群成功率 | 入群门槛是否足够低 |
| 户外模式使用率 | 是否有稳定场景 |
| 断网测试使用次数 | 产品是否被真实验证 |

北极星指标建议：

```text
无互联网环境下成功送达的有效消息数
```

或：

```text
无网络场景中的成功连接会话数
```

不建议只看日活，因为这是典型低频高价值工具。

---

## 18. 关键差异化

| 普通聊天软件 | 本产品 |
|---|---|
| 依赖互联网 | 无互联网可用 |
| 依赖中心服务器 | 点对点 / Mesh |
| 适合日常聊天 | 适合应急和户外 |
| 身份强绑定 | 可匿名临时身份 |
| 消息云端同步 | 本地优先 |
| 网络断开即失效 | 网络断开时才体现价值 |
| 不关心电量 | 强调省电和中继策略 |
| 入群依赖网络链接 | 支持 NFC / 二维码离线入群 |
| 语音依赖公网 | 支持低码率短语音离线发送 |

---

## 19. 推荐第一版原型

第一版不要做复杂大而全，建议只做：

```text
附近设备发现
→ 附近广播文字
→ SOS 求助
→ 报平安
→ 5-10 秒短语音
→ NFC/二维码加入群组
→ TTL 多跳转发
→ 本地消息记录
```

第一版核心验证：

- 无网络下能不能发出去
- 用户能不能理解“附近通信”
- SOS 流程是否足够简单
- 短语音是否在应急场景中有价值
- NFC 是否能降低入群门槛
- 多设备中继是否可行
- 功耗是否可接受

---

## 20. 总结

这个产品的本质不是另一个聊天 App，而是：

> 一个在互联网失效时，帮助附近手机组成临时通信网络的公益型应急工具。

最关键的技术模块是：

1. 设备发现
2. 点对点连接
3. Mesh 消息转发
4. 消息去重和 TTL
5. SOS 优先级
6. 短语音录制、压缩和分片传输
7. NFC 入群与近场配对
8. 本地身份与加密
9. 省电策略
10. 平台权限适配

最关键的产品理念是：

```text
不是替代微信，
而是在微信不可用的时候，还能发出一句“我在这里”。
```

如果要做 MVP，建议优先开发：

```text
Android Nearby Connections + 附近广播 + SOS + 短语音 + NFC 入群 + TTL 转发
```

等 Android MVP 跑通后，再做 iOS Multipeer、Core NFC 标签支持和跨平台桥接。
