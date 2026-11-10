/// 開單前查詢：從現在開始做所選服務，各停車區剩幾個車位、哪些員工這段時間有工作。
class ZoneAvailability {
  final int id;
  final String name;
  final int capacity;
  final int available;

  const ZoneAvailability({
    required this.id,
    required this.name,
    required this.capacity,
    required this.available,
  });

  bool get full => available <= 0;

  factory ZoneAvailability.fromJson(Map<String, dynamic> j) => ZoneAvailability(
        id: (j['id'] as num).toInt(),
        name: j['name'] as String? ?? '',
        capacity: (j['capacity'] as num?)?.toInt() ?? 0,
        available: (j['available'] as num?)?.toInt() ?? 0,
      );
}

class StaffAvailability {
  /// 預估完成時間 "HH:mm"
  final String end;
  final List<ZoneAvailability> zones;
  final Set<int> busyEmployeeIds;

  const StaffAvailability({
    required this.end,
    this.zones = const [],
    this.busyEmployeeIds = const {},
  });

  bool get allFull => zones.isNotEmpty && zones.every((z) => z.full);

  /// StaffAvailabilityResponse：{ start, end, zones:[{id,name,capacity,available}], busyEmployeeIds }
  factory StaffAvailability.fromJson(Map<String, dynamic> j) {
    final end = j['end'] as String? ?? '';
    return StaffAvailability(
      end: end.length >= 5 ? end.substring(0, 5) : end,
      zones: [
        for (final z in (j['zones'] as List?) ?? const [])
          ZoneAvailability.fromJson(z as Map<String, dynamic>),
      ],
      busyEmployeeIds: {
        for (final v in (j['busyEmployeeIds'] as List?) ?? const [])
          (v as num).toInt(),
      },
    );
  }
}
