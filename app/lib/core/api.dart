import 'dart:convert';

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:http/http.dart' as http;

/// 统一响应封装（9.1：code/message/data/detail）
class ApiException implements Exception {
  ApiException(this.code, this.message, [this.detail]);
  final int code;
  final String message;
  final String? detail;
  bool get degraded => code == 5101 || message == 'THIRD_PARTY_DEGRADED';
  @override
  String toString() => 'ApiException($code, $message)';
}

class Api {
  Api({String? baseUrl}) : baseUrl = baseUrl ?? _defaultBase();
  final String baseUrl;

  /// 服务端地址（11 可降级联调）：
  /// Web 跟随页面主机（Edge=127.0.0.1:8080，手机=电脑局域网 IP:8080）；
  /// 原生默认安卓模拟器回环 10.0.2.2。
  static String _defaultBase() {
    if (kIsWeb) {
      final b = Uri.base;
      return '${b.scheme}://${b.host}:8080';
    }
    return 'http://10.0.2.2:8080';
  }

  Map<String, dynamic> _decode(http.Response r) {
    final j = json.decode(utf8.decode(r.bodyBytes)) as Map<String, dynamic>;
    final code = (j['code'] as num?)?.toInt() ?? -1;
    if (code != 0) {
      throw ApiException(code, j['message']?.toString() ?? 'error',
          j['detail']?.toString());
    }
    return j;
  }

  Future<dynamic> get(String path, [Map<String, String>? query]) async {
    final uri = Uri.parse('$baseUrl$path').replace(queryParameters: query);
    try {
      final r = await http.get(uri).timeout(const Duration(seconds: 4));
      return _decode(r)['data'];
    } on ApiException {
      rethrow;
    } catch (_) {
      throw ApiException(5101, 'THIRD_PARTY_DEGRADED', 'server unreachable');
    }
  }

  Future<Map<String, dynamic>> post(String path, Map<String, dynamic> body) async {
    try {
      final r = await http.post(Uri.parse('$baseUrl$path'),
          headers: {'Content-Type': 'application/json'},
          body: json.encode(body)).timeout(const Duration(seconds: 4));
      return _decode(r);
    } on ApiException {
      rethrow;
    } catch (_) {
      throw ApiException(5101, 'THIRD_PARTY_DEGRADED', 'server unreachable');
    }
  }

  Future<dynamic> put(String path, [Map<String, dynamic>? body]) async {
    try {
      final r = await http.put(Uri.parse('$baseUrl$path'),
          headers: {'Content-Type': 'application/json'},
          body: json.encode(body ?? {})).timeout(const Duration(seconds: 4));
      return _decode(r)['data'];
    } on ApiException {
      rethrow;
    } catch (_) {
      throw ApiException(5101, 'THIRD_PARTY_DEGRADED', 'server unreachable');
    }
  }
}

final apiProvider = Provider<Api>((ref) => Api());
  
