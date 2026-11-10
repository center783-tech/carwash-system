/// 用車牌／電話查到的現場客人：對到的會員（可能沒有）與來店紀錄。
class CustomerInfo {
  final int? memberId;
  final String? memberName;
  final String? memberPhone;
  final bool lineBound;
  final int availableCouponCount;
  final int visitCount;
  final DateTime? lastVisitDate;
  final String? lastServiceName;

  const CustomerInfo({
    this.memberId,
    this.memberName,
    this.memberPhone,
    this.lineBound = false,
    this.availableCouponCount = 0,
    this.visitCount = 0,
    this.lastVisitDate,
    this.lastServiceName,
  });

  bool get isMember => memberId != null;

  /// 是會員或以前來過才值得顯示。
  bool get found => isMember || visitCount > 0;

  /// CustomerLookupResponse：{ memberId, memberName, memberPhone, lineBound,
  ///   availableCouponCount, visitCount, lastVisitDate:"yyyy-MM-dd", lastServiceName }
  factory CustomerInfo.fromJson(Map<String, dynamic> j) => CustomerInfo(
        memberId: (j['memberId'] as num?)?.toInt(),
        memberName: j['memberName'] as String?,
        memberPhone: j['memberPhone'] as String?,
        lineBound: j['lineBound'] as bool? ?? false,
        availableCouponCount: (j['availableCouponCount'] as num?)?.toInt() ?? 0,
        visitCount: (j['visitCount'] as num?)?.toInt() ?? 0,
        lastVisitDate: DateTime.tryParse(j['lastVisitDate'] as String? ?? ''),
        lastServiceName: j['lastServiceName'] as String?,
      );
}
