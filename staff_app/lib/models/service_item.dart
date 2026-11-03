class ServiceItem {
  final int id;
  final String name;
  final num price;
  final int? durationMinutes;

  const ServiceItem({
    required this.id,
    required this.name,
    required this.price,
    this.durationMinutes,
  });

  /// ServiceItemResponse：id, name, description, price, durationMinutes, category, ...
  factory ServiceItem.fromJson(Map<String, dynamic> j) => ServiceItem(
        id: (j['id'] as num).toInt(),
        name: j['name'] as String? ?? '',
        price: j['price'] as num? ?? 0,
        durationMinutes: (j['durationMinutes'] as num?)?.toInt(),
      );
}
