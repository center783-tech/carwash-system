/// 應收金額 = 服務價格 − 折扣，且不小於 0。
num calcAmount(num price, num discount) {
  final amount = price - discount;
  return amount < 0 ? 0 : amount;
}

String formatMoney(num value) {
  final whole = value.truncate().toString();
  final buf = StringBuffer();
  for (var i = 0; i < whole.length; i++) {
    if (i > 0 && (whole.length - i) % 3 == 0) buf.write(',');
    buf.write(whole[i]);
  }
  final frac = value == value.truncate()
      ? ''
      : value.toStringAsFixed(2).substring(whole.length);
  return 'NT\$ $buf$frac';
}
