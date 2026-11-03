import 'package:flutter/material.dart';

class AppColors {
  static const ink = Color(0xFF14202B);
  static const paper = Color(0xFFF3F6F6);
  static const rinse = Color(0xFF1C7C8C);
  static const wax = Color(0xFFE8A33D);
  static const grey = Color(0xFF6B7780);
}

ThemeData buildTheme() {
  final scheme = ColorScheme.fromSeed(
    seedColor: AppColors.rinse,
    brightness: Brightness.light,
  ).copyWith(
    primary: AppColors.rinse,
    onPrimary: Colors.white,
    secondary: AppColors.wax,
    onSecondary: AppColors.ink,
    surface: Colors.white,
    onSurface: AppColors.ink,
    error: const Color(0xFFB3261E),
  );

  // 字級不小於 16。
  final base = Typography.material2021().black.apply(
        bodyColor: AppColors.ink,
        displayColor: AppColors.ink,
      );
  TextStyle? up(TextStyle? s) =>
      s?.copyWith(fontSize: (s.fontSize ?? 16) < 16 ? 16 : s.fontSize);
  final text = base.copyWith(
    displayLarge: up(base.displayLarge),
    displayMedium: up(base.displayMedium),
    displaySmall: up(base.displaySmall),
    headlineLarge: up(base.headlineLarge),
    headlineMedium: up(base.headlineMedium),
    headlineSmall: up(base.headlineSmall),
    titleLarge: up(base.titleLarge),
    titleMedium: up(base.titleMedium),
    titleSmall: up(base.titleSmall),
    bodyLarge: up(base.bodyLarge),
    bodyMedium: up(base.bodyMedium),
    bodySmall: up(base.bodySmall),
    labelLarge: up(base.labelLarge),
    labelMedium: up(base.labelMedium),
    labelSmall: up(base.labelSmall),
  );

  const minSize = Size(64, 56);
  final shape = RoundedRectangleBorder(borderRadius: BorderRadius.circular(12));

  return ThemeData(
    useMaterial3: true,
    colorScheme: scheme,
    textTheme: text,
    scaffoldBackgroundColor: AppColors.paper,
    appBarTheme: const AppBarTheme(
      backgroundColor: AppColors.ink,
      foregroundColor: Colors.white,
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
          minimumSize: minSize,
          shape: shape,
          textStyle: const TextStyle(fontSize: 18, fontWeight: FontWeight.w600)),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(
          minimumSize: minSize,
          shape: shape,
          textStyle: const TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
    ),
    textButtonTheme: TextButtonThemeData(
      style: TextButton.styleFrom(
          minimumSize: minSize, textStyle: const TextStyle(fontSize: 16)),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: Colors.white,
      border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 16),
    ),
    cardTheme: CardThemeData(
      color: Colors.white,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(14),
        side: const BorderSide(color: Color(0xFFDCE3E5)),
      ),
    ),
    segmentedButtonTheme: SegmentedButtonThemeData(
      style: SegmentedButton.styleFrom(
        minimumSize: minSize,
        textStyle: const TextStyle(fontSize: 16),
      ),
    ),
  );
}
