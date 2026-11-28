import 'package:flutter/material.dart';

import '../core/theme.dart';

/// 设置与隐私（11 隐私）：采集范围告知 / 一键导出 / 注销删除（15 天缓冲）
class SettingsPage extends StatefulWidget {
  const SettingsPage({super.key});

  @override
  State<SettingsPage> createState() => _SettingsPageState();
}

class _SettingsPageState extends State<SettingsPage> {
  bool _aiProfile = true;
  bool _photo = true;
  bool _improve = false;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('设置与隐私')),
      body: ListView(
        padding: const EdgeInsets.all(12),
        children: [
          const Text('数据采集告知（PIPL）',
              style: TextStyle(fontSize: 12, color: kSub)),
          const SizedBox(height: 8),
          _group([
            _switchRow('允许 AI 读取宠物档案', '用于个性化推荐与健康自查', _aiProfile,
                (v) => setState(() => _aiProfile = v)),
            _switchRow('允许上传宠物照片做识别', '原图不留存，仅保留特征向量', _photo,
                (v) => setState(() => _photo = v)),
            _switchRow('参与平台数据改善计划', '脱敏后用于模型训练', _improve,
                (v) => setState(() => _improve = v)),
          ]),
          const SizedBox(height: 14),
          const Text('数据与账号', style: TextStyle(fontSize: 12, color: kSub)),
          const SizedBox(height: 8),
          _group([
            _row('一键导出我的数据', '档案 / 自查历史 / 打卡记录',
                onTap: () => _tip('导出申请已提交，文件将发送至预留邮箱')),
            _row('注销账号并删除数据', '15 天缓冲后级联删除', danger: true,
                onTap: () => _confirmDelete()),
            _row('关于宠博士', 'V1.0.0 · AI 生成内容已标识',
                onTap: () => _tip('宠博士 PetMate · MVP（原型图 V1.0）')),
          ]),
          const SizedBox(height: 14),
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(color: kDisBg, borderRadius: BorderRadius.circular(10)),
            child: const Text(
              '首次启动已完成隐私告知同意；AI 结论仅供参考不构成诊断；问答全量留痕可审计；'
              '位置信息脱敏存储；导出与注销均有二次确认与审计日志。',
              style: TextStyle(fontSize: 11, color: Color(0xFF8C8A86), height: 1.6),
            ),
          ),
        ],
      ),
    );
  }

  Widget _group(List<Widget> children) {
    return Container(
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Column(children: [
        for (var i = 0; i < children.length; i++) ...[
          children[i],
          if (i < children.length - 1) const Divider(height: 1, indent: 14),
        ],
      ]),
    );
  }

  Widget _switchRow(String title, String sub, bool value, ValueChanged<bool> onChanged) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
      child: Row(children: [
        Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(title, style: const TextStyle(fontSize: 13.5, color: kInk, fontWeight: FontWeight.w500)),
          const SizedBox(height: 2),
          Text(sub, style: const TextStyle(fontSize: 10.5, color: kFaint)),
        ])),
        Switch(value: value, activeColor: kBrand, onChanged: onChanged),
      ]),
    );
  }

  Widget _row(String title, String sub, {bool danger = false, VoidCallback? onTap}) {
    return ListTile(
      onTap: onTap,
      dense: true,
      title: Text(title, style: TextStyle(fontSize: 13.5,
          color: danger ? kRed : kInk, fontWeight: FontWeight.w500)),
      subtitle: Text(sub, style: const TextStyle(fontSize: 10.5, color: kFaint)),
      trailing: const Icon(Icons.chevron_right, size: 18, color: kIconGray),
    );
  }

  void _tip(String msg) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
  }

  void _confirmDelete() {
    showDialog<void>(
      context: context,
      builder: (_) => AlertDialog(
        title: const Text('注销账号'),
        content: const Text('注销后将进入 15 天缓冲期，期间可登录恢复；缓冲结束后档案、自查记录、打卡数据将被级联删除且不可恢复。'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('取消')),
          FilledButton(
              style: FilledButton.styleFrom(backgroundColor: kRed),
              onPressed: () {
                Navigator.pop(context);
                _tip('已提交注销申请，15 天缓冲期内可登录恢复');
              },
              child: const Text('确认注销')),
        ],
      ),
    );
  }
}
  
