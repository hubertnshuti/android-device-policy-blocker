import 'package:material_ui/material_ui.dart';

import 'src/app.dart';
import 'src/data/engine_api.dart';
import 'src/state/app_state.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  final state = AppState(MethodChannelEngineApi())..start();
  runApp(FocusLockApp(state: state));
}
