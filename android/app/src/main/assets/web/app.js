/* MeshLink Emergency Web UI - 单页应用逻辑 */
'use strict';

const $ = (id) => document.getElementById(id);
const state = {
  ws: null,
  deviceId: null,
  publicKey: null,
  messages: [],        // 全部消息
  peers: [],
  channel: 'broadcast',
  groups: [],
  selectedSosType: 'other',
};

/* ---------- WebSocket 连接 ---------- */
function connect() {
  const proto = location.protocol === 'https:' ? 'wss:' : 'ws:';
  const ws = new WebSocket(`${proto}//${location.host}/ws`);
  state.ws = ws;

  ws.onopen = () => { $('status').textContent = '已连接'; };
  ws.onclose = () => {
    $('status').textContent = '断开，重连中…';
    setTimeout(connect, 2000);
  };
  ws.onerror = () => { ws.close(); };
  ws.onmessage = (ev) => {
    let msg;
    try { msg = JSON.parse(ev.data); } catch { return; }
    switch (msg.event) {
      case 'hello': onHello(msg); break;
      case 'message': onMessage(msg.data); break;
      case 'peers': onPeers(msg.data); break;
      case 'status': onStatus(msg.data); break;
    }
  };
}

function send(obj) {
  if (state.ws && state.ws.readyState === WebSocket.OPEN) {
    state.ws.send(JSON.stringify(obj));
  }
}

/* ---------- 事件处理 ---------- */
function onHello(msg) {
  state.deviceId = msg.deviceId;
  state.publicKey = msg.publicKey;
  $('status').textContent = `本机 ${msg.deviceId.slice(0, 8)}`;
}

function onMessage(env) {
  state.messages.push(env);
  renderMessages();
}

function onPeers(peers) {
  state.peers = peers || [];
  renderPeers();
}

function onStatus(s) {
  const text = `设备 ${s.peers} · 已连 ${s.connected} · ${powerLabel(s.power)}`;
  $('status').textContent = text;
}

function powerLabel(p) {
  return { relay: '中继模式', standard: '标准', low_battery: '低电', extreme: '极限省电', saving: '省电' }[p] || p;
}

/* ---------- 渲染 ---------- */
function renderMessages() {
  const list = $('msgList');
  const filtered = state.channel === 'broadcast'
    ? state.messages.filter(m => !m.groupId || m.destinationId === 'broadcast')
    : state.messages.filter(m => m.groupId === state.channel);
  if (filtered.length === 0) {
    list.innerHTML = '<div class="empty">暂无消息</div>';
    return;
  }
  list.innerHTML = filtered.map(m => renderMsg(m)).join('');
  list.scrollTop = list.scrollHeight;
}

function renderMsg(m) {
  const isMe = m.sourceId === state.deviceId;
  const cls = ['msg'];
  if (isMe) cls.push('me');
  if (m.type === 'sos' || m.type === 'sos_voice') cls.push('sos');
  if (m.type === 'safe') cls.push('safe');

  const badges = [];
  if (m.type === 'sos' || m.type === 'sos_voice') badges.push('<span class="badge sos">SOS</span>');
  if (m.type === 'safe') badges.push('<span class="badge safe">安全</span>');
  if (m.hopCount > 0) badges.push(`<span class="badge hop">中继 ${m.hopCount} 跳</span>`);

  const content = extractContent(m);
  const time = new Date(m.createdAt).toLocaleTimeString('zh-CN', { hour12: false });
  const source = isMe ? '我' : m.sourceId.slice(0, 8);

  return `<div class="${cls.join(' ')}">
    <div class="meta">${badges.join('')}${source} · ${time}</div>
    <div class="content">${escapeHtml(content)}</div>
  </div>`;
}

function extractContent(m) {
  try {
    const p = typeof m.payload === 'string' ? JSON.parse(m.payload) : m.payload;
    if (m.type === 'sos' || m.type === 'sos_voice') {
      return `[${sosLabel(p.sosType)}] ${p.content || ''}`;
    }
    return p.content || p.transcript || '(语音消息)';
  } catch {
    return '(无法解析)';
  }
}

function sosLabel(t) {
  return { injured: '受伤', trapped: '被困', water: '缺水', medicine: '需药',
    food: '缺粮', rescue: '需救援', family_lost: '家人失联', other: '其他' }[t] || t;
}

function renderPeers() {
  const list = $('peerList');
  if (state.peers.length === 0) {
    list.innerHTML = '<div class="empty">暂未发现附近设备</div>';
    return;
  }
  list.innerHTML = state.peers.map(p => `
    <div class="peer">
      <div>
        <div class="name">${escapeHtml(p.name || p.peerId.slice(0, 12))}</div>
        <div class="info">${p.connection} · 电量 ${p.battery}%</div>
      </div>
      <div class="signal">${signalBars(p.signal)}</div>
    </div>
  `).join('');
}

function signalBars(s) {
  if (s == null) return '--';
  if (s > -50) return '▮▮▮▮';
  if (s > -70) return '▮▮▮';
  if (s > -85) return '▮▮';
  return '▮';
}

function escapeHtml(s) {
  return String(s).replace(/[&<>"']/g, c => ({ '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;' }[c]));
}

/* ---------- 发送 ---------- */
function sendText() {
  const input = $('msgInput');
  const content = input.value.trim();
  if (!content) return;
  send({
    action: 'send',
    type: 'text',
    content: content,
    groupId: state.channel === 'broadcast' ? null : state.channel,
  });
  input.value = '';
}

function sendSos() {
  send({
    action: 'sos',
    sosType: state.selectedSosType,
    content: $('sosContent').value.trim(),
  });
  closeSosModal();
}

function sendSafe() {
  send({ action: 'safe' });
}

/* ---------- SOS 弹窗 ---------- */
function openSosModal() {
  $('sosModal').classList.remove('hidden');
  state.selectedSosType = 'other';
  updateSosSelection();
}
function closeSosModal() {
  $('sosModal').classList.add('hidden');
  $('sosContent').value = '';
}
function updateSosSelection() {
  document.querySelectorAll('.sos-type').forEach(b => {
    b.classList.toggle('selected', b.dataset.type === state.selectedSosType);
  });
}

/* ---------- Tab 切换 ---------- */
function switchTab(name) {
  document.querySelectorAll('.tab').forEach(t => t.classList.toggle('active', t.dataset.tab === name));
  document.querySelectorAll('.panel').forEach(p => p.classList.remove('active'));
  $('tab-' + name).classList.add('active');
}

/* ---------- 频道切换 ---------- */
function switchChannel(val) {
  state.channel = val;
  renderMessages();
}

/* ---------- 群组模板（仅 UI 占位，真实创建走原生 NFC/扫码流程） ---------- */
function createActivity(tpl) {
  // Web 端仅提示：活动模板需在 Android 端通过“学生会活动模式”创建后，
  // 群组信息会随 Mesh 同步推送过来。这里给出引导。
  alert(`活动模板「${tpl}」请在 Android 客户端「群组」页面一键创建，\n创建后群组会同步到此处。`);
}

/* ---------- 初始化 ---------- */
document.addEventListener('DOMContentLoaded', () => {
  // Tab
  document.querySelectorAll('.tab').forEach(t => {
    t.addEventListener('click', () => switchTab(t.dataset.tab));
  });
  // 发送
  $('sendBtn').addEventListener('click', sendText);
  $('msgInput').addEventListener('keydown', (e) => { if (e.key === 'Enter') sendText(); });
  $('safeBtn').addEventListener('click', sendSafe);
  // SOS
  $('sosBtn').addEventListener('click', openSosModal);
  $('sosCancel').addEventListener('click', closeSosModal);
  $('sosConfirm').addEventListener('click', sendSos);
  document.querySelectorAll('.sos-type').forEach(b => {
    b.addEventListener('click', () => { state.selectedSosType = b.dataset.type; updateSosSelection(); });
  });
  // 频道
  $('channelSel').addEventListener('change', (e) => switchChannel(e.target.value));
  // 模板
  document.querySelectorAll('.tpl-btn').forEach(b => {
    b.addEventListener('click', () => createActivity(b.dataset.tpl));
  });
  // 连接
  connect();
});
