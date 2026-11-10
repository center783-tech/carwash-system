class ApiException implements Exception {
  final String message;
  final int? statusCode;

  /// 連不到伺服器（斷網、逾時）；這種情況現場訂單會先暫存在平板。
  final bool network;

  const ApiException(this.message, [this.statusCode, this.network = false]);

  /// 後端回 409：需要現場人員確認（車位已滿、員工正在忙），確認後帶 force 重送。
  bool get needsConfirm => statusCode == 409;

  @override
  String toString() => message;
}
