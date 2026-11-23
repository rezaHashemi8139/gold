// Renders the app icon PNGs: the diamond from the menu header (Icons.diamond)
// filled with a metallic gold gradient, on a transparent background.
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

/// Light gold at the top left to deep gold at the bottom right.
const _gold = LinearGradient(
  begin: Alignment.topLeft,
  end: Alignment.bottomRight,
  colors: [Color(0xFFFCE38A), Color(0xFFE6B422), Color(0xFFB8860B)],
);

Future<void> _render(WidgetTester tester, String path, double iconSize) async {
  final key = GlobalKey();
  await tester.pumpWidget(
    Center(
      child: RepaintBoundary(
        key: key,
        child: SizedBox.square(
          dimension: _canvas,
          child: Center(
            child: ShaderMask(
              blendMode: BlendMode.srcIn,
              shaderCallback: _gold.createShader,
              child: Icon(
                Icons.diamond,
                size: iconSize,
                color: Colors.white, // replaced by the gradient
                textDirection: TextDirection.ltr,
              ),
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
