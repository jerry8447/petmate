import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'core/api.dart';
import 'models/conclusion.dart';
import 'models/models.dart';
import 'providers.dart';

/// 一条对话消息（role: ai / user；card 仅 AI 结论消息携带）
class AiMsg {
  AiMsg({required this.role, required this.text, this.card, this.isWelcome = false});
  final String role;
  final String text;
  final ConclusionCard? card;
  final bool isWelcome;
}

/// 会话状态（4.3：服务端状态机，客户端只渲染追问/结论）
class AiState {
  AiState({List<AiMsg>? messages, this.busy = false, this.sessionId, this.emergencyLock = false})
      : messages = messages ?? [_welcome()];
  final List<AiMsg> messages;
  final bool busy;
  final String? sessionId;
  final bool emergencyLock; // 急症中断后禁用输入（3.2 态处理）

  static AiMsg _welcome() => AiMsg(
      role: 'ai', isWelcome: true,
      text: '你好呀，我是宠博士。糖糖最近哪里不舒服？可以描述症状，或上传照片让我看看～');

  AiState copyWith({List<AiMsg>? messages, bool? busy, String? sessionId,
      bool? emergencyLock, bool clearSession = false}) {
    return AiState(
      messages: messages ?? this.messages,
      busy: busy ?? this.busy,
      sessionId: clearSession ? null : (sessionId ?? this.sessionId),
      emergencyLock: emergencyLock ?? this.emergencyLock,
    );
  }
}

/// 急症关键词（FR-18 MVP；与服务端 yml 同源）
const emergencyKeywords = ['抽搐', '呼吸困难', '误食', '误吞', '大量出血', '出血不止', '中毒', '站不起来'];

const _mockQuestions = ['症状表现是什么？', '这个情况持续多久了？', '有没有伴随症状（如食欲下降、挠痒）？', '你觉得严重程度如何（轻/中/重）？'];

/// 降级 mock 结论（与原型 S1 文案一致）
ConclusionCard mockNormalCard() => ConclusionCard(
    id: 'mock-cc', level: 2, confidence: 0.78, interrupt: 'normal', insufficient: false,
    causes: ['外耳炎', '耳螨'],
    evidences: ['频繁甩头 + 耳道异味 + 抓挠，结合布偶猫特征'],
    homeCare: ['保持耳道干燥；避免自行掏耳', '佩戴伊丽莎白圈避免抓伤', '记录甩头频率与分泌物颜色'],
    redLines: ['耳道出血、剧烈疼痛、头倾斜、精神萎靡时立即就医'],
    missingInfo: [],
    actions: CardActions(
        experience: [ContentRef(id: 'c-1', title: '布偶猫耳螨护理实录，7天好转全过程', sub: '糖妈日记 · 1.2k 赞', link: 'petmate://content/c-1')],
        goods: [ContentRef(id: 'g-2', title: '宠物专用洗耳液 120ml', sub: '温和清洁 · 除味止痒', link: 'petmate://goods/g-2')],
        service: [ContentRef(id: 's-1', title: '安安宠物医院', sub: '耳道检查套餐 ¥128 起 · 2.5km', link: 'petmate://store/s-1')]),
    disclaimer: Disclaimer(version: 'v1.0', text: '本内容为 AI 前置筛查参考，不构成诊断或用药建议，请遵执业兽医医嘱。'));

ConclusionCard mockEmergencyCard() => ConclusionCard(
    id: 'mock-em', level: 3, confidence: 0.99, interrupt: 'emergency', insufficient: false,
    causes: ['疑似急症'], evidences: ['命中急症关键词，立即终止采集'],
    homeCare: ['保持平躺与保暖，避免自行喂水喂药', '联系最近 24h 宠物医院并提前告知症状', '携带疫苗本与近期用药记录'],
    redLines: ['呼吸骤停 / 持续抽搐超过 2 分钟，立即就近急诊', '不要自行催吐或灌服任何药物'],
    missingInfo: [],
    actions: CardActions(experience: [], goods: [], service: []),
    disclaimer: Disclaimer(version: 'v1.0', text: '本内容为 AI 前置筛查参考，不构成诊断或用药建议，请遵执业兽医医嘱。'));

class AiController extends StateNotifier<AiState> {
  AiController(this.ref) : super(AiState());
  final Ref ref;
  int _mockRound = 0;

  Future<void> send(Pet? pet, String text) async {
    if (text.trim().isEmpty || state.busy || state.emergencyLock) return;
    final firstSend = state.sessionId == null;
    if (firstSend) track(ref, 'ai_session_start', page: 'ask');
    state = state.copyWith(busy: true, messages: [...state.messages, AiMsg(role: 'user', text: text)]);

    AiTurn turn;
    try {
      final resp = firstSend
          ? await ref.read(apiProvider).post('/api/v1/ai/sessions', {'petId': pet?.id ?? '', 'text': text})
          : await ref.read(apiProvider).post('/api/v1/ai/sessions/${state.sessionId}/reply', {'text': text});
      turn = AiTurn.fromJson(Map<String, dynamic>.from(resp['data']),
          detail: resp['detail']?.toString() ?? '');
      ref.read(degradedProvider.notifier).state = false;
    } on ApiException {
      // 降级：本地状态机 mock（11 可降级）
      ref.read(degradedProvider.notifier).state = true;
      turn = _mockTurn(text);
    }

    final msgs = [...state.messages];
    if (turn.done) {
      msgs.add(AiMsg(role: 'ai', text: turn.card!.isEmergency ? '🚨 检测到紧急信号，请立即就医' : '信息已齐全，为你生成分级结论：', card: turn.card));
      track(ref, 'ai_conclusion_view', page: 'ask');
    } else if (turn.emergency) {
      msgs.add(AiMsg(role: 'ai', text: '🚨 检测到紧急信号', card: turn.card));
    } else {
      msgs.add(AiMsg(role: 'ai', text: turn.question ?? '请补充更多信息'));
    }
    state = state.copyWith(
        busy: false, messages: msgs, sessionId: turn.sessionId,
        emergencyLock: turn.emergency || (turn.done && turn.card!.isEmergency));
  }

  AiTurn _mockTurn(String text) {
    if (state.sessionId == null) _mockRound = 0;
    final emergency = emergencyKeywords.any(text.contains);
    if (emergency) {
      return AiTurn(sessionId: 'mock-s', status: 'concluded', card: mockEmergencyCard(),
          emergency: true, round: _mockRound);
    }
    _mockRound++;
    if (_mockRound >= 5) {
      return AiTurn(sessionId: 'mock-s', status: 'concluded', card: mockNormalCard(), round: _mockRound);
    }
    return AiTurn(sessionId: 'mock-s', status: 'collecting',
        question: _mockQuestions[_mockRound - 1], round: _mockRound);
  }

  void reset() {
    _mockRound = 0;
    state = AiState();
  }
}

final aiControllerProvider = StateNotifierProvider<AiController, AiState>((ref) => AiController(ref));
  
