import 'package:flutter/services.dart';

/// 車牌比對用：不分大小寫、忽略空白與連字號，輸入「abc1234」也找得到「ABC-1234」。
String normalizePlate(String plate) =>
    plate.toUpperCase().replaceAll(RegExp(r'[\s-]'), '');

bool plateMatches(String plate, String query) {
  final q = normalizePlate(query);
  return q.isEmpty || normalizePlate(plate).contains(q);
}

/// 與 Web（VehicleFormDialog.vue）相同的車牌規則：
/// 新式 ABC-1234（3 碼英文 + 4 碼數字）；舊式如 AB-1234、1234-AB、ABC-123、123-ABC。
enum PlateType {
  newStyle('新式車牌', 'ABC-1234', '3 碼英文 + 4 碼數字，例如 ABC-1234'),
  oldStyle('舊式車牌', 'AB-1234 / 1234-AB', '例如 AB-1234、1234-AB、ABC-123、123-ABC');

  final String label;
  final String hint;
  final String example;
  const PlateType(this.label, this.hint, this.example);

  /// 修改既有訂單時依車牌判斷類型。
  static PlateType of(String plate) =>
      _newPlate.hasMatch(plate) ? newStyle : oldStyle;
}

final _newPlate = RegExp(r'^[A-Z]{3}-\d{4}$');
final _oldPlate = RegExp(r'^([A-Z]{2}-\d{3,4}|[A-Z]{3}-\d{3}|\d{3,4}-[A-Z]{2,3})$');

/// 輸入時自動轉大寫、去掉非英數字，並自動補上連字號：
/// 新式：英文滿 3 碼就補上 -（ABC- 後面接 4 碼數字）；
/// 舊式：英文與數字交界處補上 -（英文在前或數字在前皆可）。
String formatPlateInput(String value, PlateType type) {
  final raw = value.toUpperCase().replaceAll(RegExp(r'[^A-Z0-9]'), '');
  if (type == PlateType.newStyle) {
    final letters = RegExp(r'^[A-Z]{0,3}').firstMatch(raw)![0]!;
    if (letters.length < 3) return letters;
    final digits = raw.substring(3).replaceAll(RegExp(r'\D'), '');
    return '$letters-${digits.length > 4 ? digits.substring(0, 4) : digits}';
  }
  final m = RegExp(r'^([A-Z]{1,3})(\d{0,4})').firstMatch(raw) ??
      RegExp(r'^(\d{1,4})([A-Z]{0,3})').firstMatch(raw);
  if (m == null) return '';
  return m[2]!.isEmpty ? m[1]! : '${m[1]}-${m[2]}';
}

/// 驗證車牌格式；正確回傳 null，否則回傳錯誤訊息。
String? validatePlate(String plate, PlateType type) {
  if (plate.isEmpty) return '請輸入車牌';
  if (type == PlateType.newStyle) {
    return _newPlate.hasMatch(plate) ? null : '新式車牌須為 3 碼英文 + 4 碼數字，例如 ABC-1234';
  }
  return _oldPlate.hasMatch(plate) ? null : '舊式車牌格式不正確，例如 AB-1234、1234-AB、ABC-123';
}

/// 車牌輸入框用：每次輸入都重新格式化，游標放在最後。
class PlateInputFormatter extends TextInputFormatter {
  PlateInputFormatter(this.type);

  final PlateType type;

  @override
  TextEditingValue formatEditUpdate(
      TextEditingValue oldValue, TextEditingValue newValue) {
    // 刪除時剛好刪到自動補上的「-」，連同前一個字一起刪，不然 - 會被馬上補回來刪不掉。
    var text = newValue.text;
    if (oldValue.text.endsWith('-') &&
        text.length == oldValue.text.length - 1 &&
        oldValue.text.startsWith(text)) {
      text = text.isEmpty ? text : text.substring(0, text.length - 1);
    }
    final formatted = formatPlateInput(text, type);
    return TextEditingValue(
      text: formatted,
      selection: TextSelection.collapsed(offset: formatted.length),
    );
  }
}
