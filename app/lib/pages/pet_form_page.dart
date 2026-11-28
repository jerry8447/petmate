import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../core/api.dart';
import '../core/theme.dart';
import '../providers.dart';

/// 建档（4.1）：一次性表单；验收标准：3 分钟完成基础建档
class PetFormPage extends ConsumerStatefulWidget {
  const PetFormPage({super.key});

  @override
  ConsumerState<PetFormPage> createState() => _PetFormPageState();
}

class _PetFormPageState extends ConsumerState<PetFormPage> {
  final _name = TextEditingController();
  String _species = '猫';
  String _breed = '布偶猫';
  String _gender = '母';
  String _age = '2岁';
  final _weight = TextEditingController(text: '4.0');
  bool _sterilized = true;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('添加宠物')),
      body: ListView(
        padding: const EdgeInsets.all(14),
        children: [
          _label('物种'),
          Row(children: [
            for (final s in ['猫', '犬'])
              GestureDetector(
                onTap: () => setState(() { _species = s; _breed = s == '猫' ? '布偶猫' : '金毛寻回犬'; }),
                child: Container(
                  margin: const EdgeInsets.only(right: 8),
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                  decoration: BoxDecoration(
                      color: _species == s ? kBrand : Colors.white,
                      borderRadius: BorderRadius.circular(10)),
                  child: Text(s, style: TextStyle(fontSize: 13,
                      color: _species == s ? Colors.white : kInk)),
                ),
              ),
          ]),
          const SizedBox(height: 14),
          _label('昵称'),
          _field(_name, '如：糖糖'),
          const SizedBox(height: 14),
          _label('品种'),
          _field(null, _breed, readOnly: true),
          const SizedBox(height: 14),
          _label('性别'),
          Row(children: [
            for (final g in ['公', '母'])
              GestureDetector(
                onTap: () => setState(() => _gender = g),
                child: Container(
                  margin: const EdgeInsets.only(right: 8),
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                  decoration: BoxDecoration(
                      color: _gender == g ? kBrand : Colors.white,
                      borderRadius: BorderRadius.circular(10)),
                  child: Text(g, style: TextStyle(fontSize: 13,
                      color: _gender == g ? Colors.white : kInk)),
                ),
              ),
          ]),
          const SizedBox(height: 14),
          _label('年龄'),
          _field(null, _age, readOnly: true),
          const SizedBox(height: 14),
          _label('体重（kg）'),
          _field(_weight, '4.0', number: true),
          const SizedBox(height: 14),
          Row(children: [
            const Text('已绝育', style: TextStyle(fontSize: 13, color: kInk)),
            const Spacer(),
            Switch(value: _sterilized, activeColor: kBrand,
                onChanged: (v) => setState(() => _sterilized = v)),
          ]),
          const SizedBox(height: 20),
          FilledButton(
            style: FilledButton.styleFrom(
                backgroundColor: kBrand, minimumSize: const Size.fromHeight(46)),
            onPressed: _submit,
            child: const Text('完成建档', style: TextStyle(fontSize: 15)),
          ),
          const SizedBox(height: 8),
          const Center(child: Text('建档后可先体验 AI 自查，再补全疫苗本（先给价值再补档案）',
              style: TextStyle(fontSize: 10.5, color: kFaint))),
        ],
      ),
    );
  }

  Widget _label(String t) => Padding(
      padding: const EdgeInsets.only(bottom: 6),
      child: Text(t, style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600, color: kInk)));

  Widget _field(TextEditingController? ctrl, String hint,
          {bool readOnly = false, bool number = false}) =>
      TextField(
        controller: ctrl,
        readOnly: readOnly,
        keyboardType: number ? TextInputType.number : TextInputType.text,
        style: const TextStyle(fontSize: 13.5, color: kInk),
        decoration: InputDecoration(
          hintText: hint,
          filled: true,
          fillColor: Colors.white,
          contentPadding: const EdgeInsets.symmetric(horizontal: 12, vertical: 12),
          enabledBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(10), borderSide: const BorderSide(color: kDivider)),
          focusedBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(10), borderSide: const BorderSide(color: kBrand)),
        ),
      );

  Future<void> _submit() async {
    try {
      await ref.read(apiProvider).post('/api/v1/pets', {
        'species': _species, 'breed': _breed, 'nickname':
            _name.text.isEmpty ? '新宠物' : _name.text,
        'gender': _gender, 'ageText': _age,
        'weight': double.tryParse(_weight.text) ?? 4.0,
        'sterilized': _sterilized,
      });
      ref.invalidate(petsProvider);
      if (mounted) {
        context.pop();
        ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('建档成功，档案完整度 50%，可继续补全')));
      }
    } on ApiException {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('服务端不可达，演示环境暂不支持建档')));
      }
    }
  }
}
  
