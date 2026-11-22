// Renders the app icon PNGs from the same diamond shown in the menu header
// (Icons.diamond in the theme's primary color), with a transparent background.
//
//   flutter test tool/render_app_icon_test.dart
//   dart run flutter_launcher_icons
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

const _canvas = 1024.0;

Future<void> _render(WidgetTester tester, String path, double iconSize) async {
  final key = GlobalKey();
  final color = ColorScheme.fromSeed(seedColor: Colors.amber).primary;
  await tester.pumpWidget(
    Center(
      child: RepaintBoundary(
        key: key,
        child: SizedBox.square(
          dimension: _canvas,
          child: Center(
            child: Icon(
              Icons.diamond,
              size: iconSize,
              color: color,
              textDirection: TextDirection.ltr,
            ),
          ),
        ),
      ),
    ),
  );
  await tester.runAsync(() async {
    final boundary =
        key.currentContext!.findRenderObject()! as RenderRepaintBoundary;
    final image = await boundary.toImage();
    final png = await image.toByteData(format: ui.ImageByteFormat.png);
    File(path).writeAsBytesSync(png!.buffer.asUint8List());
  });
}

void main() {
  testWidgets('render app icon', (tester) async {
    // flutter test uses a placeholder font by default; load the real icons.
    await tester.runAsync(() async {
      final font = File(
        '${Platform.environment['FLUTTER_ROOT']}/bin/cache/artifacts/'
        'material_fonts/materialicons-regular.otf',
      ).readAsBytes().then(ByteData.sublistView);
      await (FontLoader('MaterialIcons')..addFont(font)).load();
    });

    tester.view.physicalSize = const Size(_canvas, _canvas);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    // Legacy / iOS icon: the diamond fills most of the square.
    await _render(tester, 'assets/icon/icon.png', 1000);
    // Android adaptive foreground: kept inside the 66/108 safe zone so
    // launchers that crop to a circle don't cut the corners off.
    await _render(tester, 'assets/icon/icon_foreground.png', 640);
    // Fully transparent adaptive background (no colored tile behind it).
    await _render(tester, 'assets/icon/icon_background.png', 0);
  });
}
