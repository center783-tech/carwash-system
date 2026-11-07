/// 車牌比對用：不分大小寫、忽略空白與連字號，輸入「abc1234」也找得到「ABC-1234」。
String normalizePlate(String plate) =>
    plate.toUpperCase().replaceAll(RegExp(r'[\s-]'), '');

bool plateMatches(String plate, String query) {
  final q = normalizePlate(query);
  return q.isEmpty || normalizePlate(plate).contains(q);
}
