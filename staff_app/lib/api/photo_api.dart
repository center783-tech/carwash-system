import 'package:dio/dio.dart';

import '../models/order_photo.dart';
import 'api_client.dart';

/// 洗車前照片（車內／車外），現場單與線上預約共用。
class PhotoApi {
  PhotoApi(this._client);
  final ApiClient _client;

  Future<List<OrderPhoto>> list(PhotoOrderType type, int orderId) async {
    final data =
        await _client.get('/staff/photos/${type.path}/$orderId') as List;
    return data
        .map((e) => OrderPhoto.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<OrderPhoto> upload(
    PhotoOrderType type,
    int orderId,
    PhotoCategory category,
    String filePath, {
    int? operatorId,
  }) async {
    final name = filePath.split('/').last.split(r'\').last;
    final data = await _client.post(
      '/staff/photos/${type.path}/$orderId',
      data: FormData.fromMap({
        'category': category.code,
        'operatedByEmployeeId': ?operatorId,
        // 後端依 Content-Type 檢查格式，不指定會變成 application/octet-stream。
        'file': await MultipartFile.fromFile(
          filePath,
          filename: name,
          contentType: _mediaType(name),
        ),
      }),
    );
    return OrderPhoto.fromJson(data as Map<String, dynamic>);
  }

  Future<void> delete(int photoId) => _client.delete('/staff/photos/$photoId');

  static DioMediaType _mediaType(String name) {
    final ext = name.toLowerCase().split('.').last;
    return switch (ext) {
      'png' => DioMediaType('image', 'png'),
      'webp' => DioMediaType('image', 'webp'),
      _ => DioMediaType('image', 'jpeg'),
    };
  }
}
