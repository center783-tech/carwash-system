class Employee {
  final int id;
  final String name;
  final String? title;
  final bool active;
  final List<int> serviceItemIds;

  const Employee({
    required this.id,
    required this.name,
    this.title,
    this.active = true,
    this.serviceItemIds = const [],
  });

  /// EmployeeResponse：id, name, phone, title, status, serviceItemNames, serviceItemIds
  factory Employee.fromJson(Map<String, dynamic> j) => Employee(
        id: (j['id'] as num).toInt(),
        name: j['name'] as String? ?? '',
        title: j['title'] as String?,
        active: (j['status'] as num?)?.toInt() != 0,
        serviceItemIds: ((j['serviceItemIds'] as List?) ?? const [])
            .map((e) => (e as num).toInt())
            .toList(),
      );
}
