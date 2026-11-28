/// 结论卡片（6.5）与 AI 会话模型。客户端只渲染服务端结构，禁止本地拼接医疗文案。
library conclusion;

class ContentRef {
  ContentRef({required this.id, required this.title, required this.sub, required this.link, this.reason = ''});
  final String id, title, sub, link, reason;
  factory ContentRef.fromJson(Map<String, dynamic> j) => ContentRef(
      id: j['id'] ?? '', title: j['title'] ?? '', sub: j['sub'] ?? '',
      link: j['link'] ?? '', reason: j['reason'] ?? '');
}

class CardActions {
  CardActions({required this.experience, required this.goods, required this.service});
  final List<ContentRef> experience, goods, service;
  factory CardActions.fromJson(Map<String, dynamic> j) => CardActions(
      experience: _refs(j['experience']), goods: _refs(j['goods']), service: _refs(j['service']));
  static List<ContentRef> _refs(dynamic v) => ((v as List?) ?? [])
      .map((e) => ContentRef.fromJson(Map<String, dynamic>.from(e))).toList();
}

class Disclaimer {
  Disclaimer({required this.version, required this.text});
  final String version, text;
  factory Disclaimer.fromJson(Map<String, dynamic> j) =>
      Disclaimer(version: j['version'] ?? '', text: j['text'] ?? '');
}

class ConclusionCard {
  ConclusionCard({
    required this.id, required this.level, required this.causes, required this.evidences,
    required this.homeCare, required this.redLines, required this.confidence,
    required this.interrupt, required this.insufficient, required this.missingInfo,
    required this.actions, required this.disclaimer,
  });

  final String id;
  final int level; // 1/2/3
  final List<String> causes, evidences, homeCare, redLines, missingInfo;
  final double confidence;
  final String interrupt; // normal / emergency
  final bool insufficient;
  final CardActions actions;
  final Disclaimer disclaimer;

  bool get isEmergency => interrupt == 'emergency';
  String get levelLabel => switch (level) { 1 => 'L1 居家观察', 2 => 'L2 建议就诊', _ => 'L3 立即就医' };

  factory ConclusionCard.fromJson(Map<String, dynamic> j) {
    List<String> texts(dynamic v) => ((v as List?) ?? [])
        .map((e) => e is Map ? (e['name'] ?? e['text'] ?? '').toString() : e.toString()).toList();
    final d = Map<String, dynamic>.from((j['disclaimer'] as Map?) ?? {});
    final a = Map<String, dynamic>.from((j['actions'] as Map?) ?? {});
    return ConclusionCard(
      id: j['id'] ?? '',
      level: (j['level'] as num?)?.toInt() ?? 1,
      causes: texts(j['causes']),
      evidences: texts(j['evidences']),
      homeCare: List<String>.from((j['homeCare'] as List?) ?? []),
      redLines: List<String>.from((j['redLines'] as List?) ?? []),
      confidence: (j['confidence'] as num?)?.toDouble() ?? 0,
      interrupt: j['interrupt'] ?? 'normal',
      insufficient: j['insufficient'] == true,
      missingInfo: List<String>.from((j['missingInfo'] as List?) ?? []),
      actions: CardActions.fromJson(a),
      disclaimer: Disclaimer.fromJson(d),
    );
  }
}

/// AI 单轮返回（/api/v1/ai/sessions 与 /reply 的 data）
class AiTurn {
  AiTurn({required this.sessionId, required this.status, this.question,
      this.round = 0, this.card, this.emergency = false});
  final String sessionId;
  final String status; // collecting / concluded
  final String? question;
  final int round;
  final ConclusionCard? card;
  final bool emergency;

  bool get done => status == 'concluded' && card != null;

  factory AiTurn.fromJson(Map<String, dynamic> j, {String detail = ''}) => AiTurn(
      sessionId: j['sessionId'] ?? '',
      status: j['status'] ?? 'collecting',
      question: j['question'] as String?,
      round: (j['round'] as num?)?.toInt() ?? 0,
      card: j['card'] == null ? null : ConclusionCard.fromJson(Map<String, dynamic>.from(j['card'])),
      emergency: detail == 'EMERGENCY_INTERRUPT');
}
  
