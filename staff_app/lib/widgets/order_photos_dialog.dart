import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';

import '../api/api_exception.dart';
import '../api/photo_api.dart';
import '../models/order_photo.dart';
import '../theme.dart';

/// 後端每個分類最多 10 張（FileConstants.MAX_ORDER_PHOTOS_PER_CATEGORY）。
const maxPhotosPerCategory = 10;

/// 洗車前照片：分車外、車內兩類，可拍照或從相簿選，點縮圖放大、可刪除。
Future<void> showOrderPhotosDialog(
  BuildContext context, {
  required PhotoApi api,
  required PhotoOrderType type,
  required int orderId,
  required String plateNumber,
  int? operatorId,
}) {
  return showDialog<void>(
    context: context,
    builder: (_) => _PhotosDialog(
      api: api,
      type: type,
      orderId: orderId,
      plateNumber: plateNumber,
      operatorId: operatorId,
    ),
  );
}

class _PhotosDialog extends StatefulWidget {
  const _PhotosDialog({
    required this.api,
    required this.type,
    required this.orderId,
    required this.plateNumber,
    this.operatorId,
  });

  final PhotoApi api;
  final PhotoOrderType type;
  final int orderId;
  final String plateNumber;
  final int? operatorId;

  @override
  State<_PhotosDialog> createState() => _PhotosDialogState();
}

class _PhotosDialogState extends State<_PhotosDialog> {
  final _picker = ImagePicker();
  List<OrderPhoto> _photos = const [];
  bool _loading = true;
  String? _error;

  /// 正在上傳的分類，上傳中該分類的按鈕停用。
  final Set<PhotoCategory> _uploading = {};

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final photos = await widget.api.list(widget.type, widget.orderId);
      if (!mounted) return;
      setState(() => _photos = photos);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  List<OrderPhoto> _of(PhotoCategory c) =>
      _photos.where((p) => p.category == c).toList();

  Future<void> _add(PhotoCategory category, ImageSource source) async {
    final remaining = maxPhotosPerCategory - _of(category).length;
    if (remaining <= 0) return;
    // 縮小再上傳：後端上限 5MB，平板相機原圖常常超過。
    const maxSide = 1600.0;
    const quality = 80;
    List<XFile> files;
    try {
      if (source == ImageSource.camera) {
        final f = await _picker.pickImage(
          source: ImageSource.camera,
          maxWidth: maxSide,
          maxHeight: maxSide,
          imageQuality: quality,
        );
        files = f == null ? const [] : [f];
      } else {
        files = await _picker.pickMultiImage(
          maxWidth: maxSide,
          maxHeight: maxSide,
          imageQuality: quality,
        );
      }
    } catch (_) {
      _toast('無法開啟${source == ImageSource.camera ? '相機' : '相簿'}');
      return;
    }
    if (files.isEmpty || !mounted) return;
    if (files.length > remaining) {
      files = files.take(remaining).toList();
      _toast('${category.label}照片最多 $maxPhotosPerCategory 張，只上傳前 $remaining 張');
    }

    setState(() => _uploading.add(category));
    try {
      for (final f in files) {
        final photo = await widget.api.upload(
          widget.type,
          widget.orderId,
          category,
          f.path,
          operatorId: widget.operatorId,
        );
        if (!mounted) return;
        setState(() => _photos = [..._photos, photo]);
      }
    } on ApiException catch (e) {
      _toast(e.message);
    } finally {
      if (mounted) setState(() => _uploading.remove(category));
    }
  }

  Future<void> _delete(OrderPhoto photo) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('刪除照片'),
        content: Text('確定要刪除這張${photo.category.label}照片嗎？'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('取消'),
          ),
          FilledButton(
            key: const Key('confirm-delete-photo'),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(ctx).colorScheme.error,
            ),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('刪除'),
          ),
        ],
      ),
    );
    if (ok != true) return;
    try {
      await widget.api.delete(photo.id);
      if (!mounted) return;
      setState(() => _photos = _photos.where((p) => p.id != photo.id).toList());
    } on ApiException catch (e) {
      _toast(e.message);
    }
  }

  void _view(OrderPhoto photo) {
    showDialog<void>(
      context: context,
      builder: (ctx) => Dialog.fullscreen(
        backgroundColor: Colors.black,
        child: Stack(
          children: [
            Positioned.fill(
              child: InteractiveViewer(
                maxScale: 5,
                child: Image.network(photo.url, fit: BoxFit.contain),
              ),
            ),
            Positioned(
              top: 16,
              right: 16,
              child: IconButton.filled(
                iconSize: 32,
                tooltip: '關閉',
                onPressed: () => Navigator.pop(ctx),
                icon: const Icon(Icons.close),
              ),
            ),
          ],
        ),
      ),
    );
  }

  void _toast(String msg) {
    if (!mounted) return;
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(msg)));
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text('洗車前照片・${widget.plateNumber}'),
      content: SizedBox(
        width: 760,
        child: _loading
            ? const SizedBox(
                height: 200,
                child: Center(child: CircularProgressIndicator()),
              )
            : _error != null
            ? SizedBox(
                height: 200,
                child: Center(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(_error!),
                      const SizedBox(height: 12),
                      OutlinedButton(
                        onPressed: _load,
                        child: const Text('重新載入'),
                      ),
                    ],
                  ),
                ),
              )
            : SingleChildScrollView(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    for (final c in PhotoCategory.values) ...[
                      _section(c),
                      const SizedBox(height: 20),
                    ],
                  ],
                ),
              ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('關閉'),
        ),
      ],
    );
  }

  Widget _section(PhotoCategory c) {
    final photos = _of(c);
    final busy = _uploading.contains(c);
    final full = photos.length >= maxPhotosPerCategory;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Text(
              '${c.label}（${photos.length}/$maxPhotosPerCategory）',
              style: Theme.of(context).textTheme.titleMedium
                  ?.copyWith(fontWeight: FontWeight.w700),
            ),
            if (busy) ...[
              const SizedBox(width: 12),
              const SizedBox(
                width: 20,
                height: 20,
                child: CircularProgressIndicator(strokeWidth: 3),
              ),
              const SizedBox(width: 8),
              const Text('上傳中…'),
            ],
            const Spacer(),
            FilledButton.icon(
              key: Key('photo-camera-${c.code}'),
              onPressed: busy || full
                  ? null
                  : () => _add(c, ImageSource.camera),
              icon: const Icon(Icons.photo_camera_outlined),
              label: const Text('拍照'),
            ),
            const SizedBox(width: 8),
            OutlinedButton.icon(
              key: Key('photo-gallery-${c.code}'),
              onPressed: busy || full
                  ? null
                  : () => _add(c, ImageSource.gallery),
              icon: const Icon(Icons.photo_library_outlined),
              label: const Text('相簿'),
            ),
          ],
        ),
        const SizedBox(height: 10),
        if (photos.isEmpty)
          Text(
            '尚未上傳${c.label}照片',
            style: const TextStyle(color: AppColors.grey),
          )
        else
          Wrap(
            spacing: 10,
            runSpacing: 10,
            children: [for (final p in photos) _thumb(p)],
          ),
      ],
    );
  }

  Widget _thumb(OrderPhoto p) {
    return SizedBox(
      width: 132,
      height: 132,
      child: Stack(
        children: [
          Positioned.fill(
            child: ClipRRect(
              borderRadius: BorderRadius.circular(8),
              child: InkWell(
                onTap: () => _view(p),
                child: Image.network(
                  p.url,
                  fit: BoxFit.cover,
                  cacheWidth: 264,
                  errorBuilder: (_, _, _) => Container(
                    color: AppColors.paper,
                    alignment: Alignment.center,
                    child: const Icon(Icons.broken_image_outlined),
                  ),
                ),
              ),
            ),
          ),
          Positioned(
            top: 4,
            right: 4,
            child: IconButton.filled(
              key: Key('photo-delete-${p.id}'),
              tooltip: '刪除',
              style: IconButton.styleFrom(
                backgroundColor: Colors.black54,
                foregroundColor: Colors.white,
              ),
              onPressed: () => _delete(p),
              icon: const Icon(Icons.delete_outline),
            ),
          ),
        ],
      ),
    );
  }
}
