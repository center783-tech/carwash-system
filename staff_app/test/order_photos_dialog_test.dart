import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:staff_app/api/api_client.dart';
import 'package:staff_app/api/photo_api.dart';
import 'package:staff_app/models/order_photo.dart';
import 'package:staff_app/widgets/order_photos_dialog.dart';

class _FakePhotoApi extends PhotoApi {
  _FakePhotoApi(this.photos) : super(ApiClient());

  List<OrderPhoto> photos;
  final deleted = <int>[];
  PhotoOrderType? listedType;
  int? listedId;

  @override
  Future<List<OrderPhoto>> list(PhotoOrderType type, int orderId) async {
    listedType = type;
    listedId = orderId;
    return photos;
  }

  @override
  Future<void> delete(int photoId) async => deleted.add(photoId);
}

Future<void> _open(WidgetTester tester, _FakePhotoApi api) async {
  await tester.binding.setSurfaceSize(const Size(1280, 800));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester.pumpWidget(
    MaterialApp(
      home: Scaffold(
        body: Builder(
          builder: (context) => TextButton(
            onPressed: () => showOrderPhotosDialog(
              context,
              api: api,
              type: PhotoOrderType.reservation,
              orderId: 7,
              plateNumber: 'ABC-1234',
            ),
            child: const Text('open'),
          ),
        ),
      ),
    ),
  );
  await tester.tap(find.text('open'));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('分車外、車內兩區顯示張數，照片依分類放', (tester) async {
    final api = _FakePhotoApi([
      const OrderPhoto(
        id: 1,
        category: PhotoCategory.exterior,
        url: 'http://x/1.jpg',
      ),
      const OrderPhoto(
        id: 2,
        category: PhotoCategory.exterior,
        url: 'http://x/2.jpg',
      ),
      const OrderPhoto(
        id: 3,
        category: PhotoCategory.interior,
        url: 'http://x/3.jpg',
      ),
    ]);
    await _open(tester, api);

    expect(api.listedType, PhotoOrderType.reservation);
    expect(api.listedId, 7);
    expect(find.text('洗車前照片・ABC-1234'), findsOneWidget);
    expect(find.text('車外（2/10）'), findsOneWidget);
    expect(find.text('車內（1/10）'), findsOneWidget);
    expect(find.byKey(const Key('photo-camera-EXTERIOR')), findsOneWidget);
    expect(find.byKey(const Key('photo-camera-INTERIOR')), findsOneWidget);
  });

  testWidgets('沒有照片時顯示提示', (tester) async {
    await _open(tester, _FakePhotoApi([]));
    expect(find.text('尚未上傳車外照片'), findsOneWidget);
    expect(find.text('尚未上傳車內照片'), findsOneWidget);
  });

  testWidgets('刪除前先確認，確認後從畫面移除', (tester) async {
    final api = _FakePhotoApi([
      const OrderPhoto(
        id: 3,
        category: PhotoCategory.interior,
        url: 'http://x/3.jpg',
      ),
    ]);
    await _open(tester, api);

    await tester.tap(find.byKey(const Key('photo-delete-3')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('confirm-delete-photo')));
    await tester.pumpAndSettle();

    expect(api.deleted, [3]);
    expect(find.text('車內（0/10）'), findsOneWidget);
  });
}
