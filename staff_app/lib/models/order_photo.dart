/// 洗車前照片分類。
enum PhotoCategory {
  exterior('EXTERIOR', '車外'),
  interior('INTERIOR', '車內');

  final String code;
  final String label;
  const PhotoCategory(this.code, this.label);

  static PhotoCategory parse(String? code) => PhotoCategory.values.firstWhere(
    (c) => c.code == code,
    orElse: () => PhotoCategory.exterior,
  );
}

/// 照片屬於哪一種訂單；對應後端 /api/staff/photos/{path}/{id}。
enum PhotoOrderType {
  walkIn('walk-in-orders'),
  reservation('reservations');

  final String path;
  const PhotoOrderType(this.path);
}

/// 後端 OrderPhotoResponse：{ id, category, categoryLabel, url, employeeName, createdAt }
class OrderPhoto {
  final int id;
  final PhotoCategory category;
  final String url;
  final String? employeeName;

  const OrderPhoto({
    required this.id,
    required this.category,
    required this.url,
    this.employeeName,
  });

  factory OrderPhoto.fromJson(Map<String, dynamic> j) => OrderPhoto(
    id: (j['id'] as num).toInt(),
    category: PhotoCategory.parse(j['category'] as String?),
    url: j['url'] as String? ?? '',
    employeeName: j['employeeName'] as String?,
  );
}
