/// 档案与提醒模型（5：pet/reminder/daily_checkin/weight_log 表）
library models;

class VaccineRecord {
  VaccineRecord({required this.name, required this.date, required this.org});
  final String name;
  final String date;
  final String org;
  factory VaccineRecord.fromJson(Map<String, dynamic> j) => VaccineRecord(
      name: j['vaccineName'] ?? '', date: j['vaccinateDate'] ?? '', org: j['org'] ?? '');
}

class WeightLog {
  WeightLog({required this.weight, required this.loggedAt});
  final double weight;
  final String loggedAt;
  factory WeightLog.fromJson(Map<String, dynamic> j) =>
      WeightLog(weight: (j['weight'] as num?)?.toDouble() ?? 0, loggedAt: j['loggedAt'] ?? '');
}

class Pet {
  Pet({
    required this.id,
    required this.species,
    required this.breed,
    required this.nickname,
    required this.gender,
    required this.ageText,
    required this.weight,
    required this.sterilized,
    required this.completeness,
    required this.avatarAsset,
    this.vaccines = const [],
    this.weights = const [],
  });

  final String id, species, breed, nickname, gender, ageText, avatarAsset;
  final double weight, completeness;
  final bool sterilized;
  final List<VaccineRecord> vaccines;
  final List<WeightLog> weights;

  factory Pet.fromJson(Map<String, dynamic> j) => Pet(
        id: j['id'] ?? '',
        species: j['species'] ?? '',
        breed: j['breed'] ?? '',
        nickname: j['nickname'] ?? '',
        gender: j['gender'] ?? '',
        ageText: j['ageText'] ?? '',
        weight: (j['weight'] as num?)?.toDouble() ?? 0,
        sterilized: j['sterilized'] == true,
        completeness: (j['completenessScore'] as num?)?.toDouble() ?? 0,
        avatarAsset: j['avatarAsset'] ?? 'avatar_cat',
        vaccines: ((j['vaccines'] as List?) ?? [])
            .map((e) => VaccineRecord.fromJson(Map<String, dynamic>.from(e)))
            .toList(),
        weights: ((j['weights'] as List?) ?? [])
            .map((e) => WeightLog.fromJson(Map<String, dynamic>.from(e)))
            .toList(),
      );
}

class Reminder {
  Reminder({required this.id, required this.petId, required this.type,
      required this.title, required this.planDate, required this.status});
  final String id, petId, type, title, planDate, status;
  bool get done => status == 'done';
  factory Reminder.fromJson(Map<String, dynamic> j) => Reminder(
      id: j['id'] ?? '', petId: j['petId'] ?? '', type: j['type'] ?? '',
      title: j['title'] ?? '', planDate: j['planDate'] ?? '', status: j['status'] ?? 'pending');
}

class Checkin {
  Checkin({required this.id, required this.date, required this.appetite,
      required this.spirit, required this.stool, required this.walkDone});
  final String id, date, appetite, spirit, stool;
  final bool walkDone;
  factory Checkin.fromJson(Map<String, dynamic> j) => Checkin(
      id: j['id'] ?? '', date: j['date'] ?? '', appetite: j['appetite'] ?? '',
      spirit: j['spirit'] ?? '', stool: j['stool'] ?? '', walkDone: j['walkDone'] == true);
}
  
