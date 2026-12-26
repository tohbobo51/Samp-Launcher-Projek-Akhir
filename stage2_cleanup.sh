#!/usr/bin/env bash
set -euo pipefail
test -f settings.gradle && test -d app/src/main/jniLibs/armeabi-v7a

rm -f app/src/main/jniLibs/armeabi-v7a/libomp_*.so \
      app/src/main/jniLibs/armeabi-v7a/libpawn*.so

rm -rf jni/jni/client \
       jni/compile.cmd \
       jni/mover.cmd \
       app/src/main/assets/editor-runtime \
       app/src/main/assets/host-runtime \
       app/src/main/assets/interfaces/interfaces \
       app/src/main/assets/socialclub

rm -f \
  app/src/main/java/com/xyron/game/launcher/fragments/CreditsFragment.java \
  app/src/main/java/com/xyron/game/launcher/fragments/DonateFragment.java \
  app/src/main/java/com/xyron/game/launcher/fragments/EditorFragment.java \
  app/src/main/java/com/xyron/game/launcher/fragments/FaqFragment.java \
  app/src/main/java/com/xyron/game/launcher/fragments/HostFilesFragment.java \
  app/src/main/java/com/xyron/game/launcher/fragments/HostFragment.java \
  app/src/main/java/com/xyron/game/launcher/fragments/ServersFragment.java \
  app/src/main/java/com/xyron/game/launcher/fragments/WorkbenchFragment.java \
  app/src/main/java/com/xyron/game/launcher/adapters/FaqAdapter.java \
  app/src/main/java/com/xyron/game/launcher/adapters/NewsAdapter.java \
  app/src/main/java/com/xyron/game/launcher/adapters/ServerAdapter.java \
  app/src/main/java/com/xyron/game/launcher/util/HostFileManager.java \
  app/src/main/java/com/xyron/game/launcher/util/HostShellEngine.java \
  app/src/main/java/com/xyron/game/launcher/util/LocalHostManager.java \
  app/src/main/java/com/xyron/game/launcher/util/PawnCompilerManager.java \
  app/src/main/java/com/xyron/game/launcher/util/PinggyTunnelManager.java \
  app/src/main/java/com/xyron/game/launcher/util/TermuxHostBridge.java \
  app/src/main/java/com/xyron/game/launcher/util/ServerWorkbenchManager.java \
  app/src/main/java/com/xyron/game/launcher/util/PickupStudioManager.java \
  app/src/main/java/com/xyron/game/launcher/util/FirebaseMessageReceiver.java \
  app/src/main/java/com/xyron/game/launcher/util/DataVariantPreferences.java \
  app/src/main/java/com/xyron/game/launcher/util/UpdateSourceResolver.java \
  app/src/main/java/com/xyron/game/main/ui/PickupCreatorOverlay.java

rm -f \
  app/src/main/res/layout/fragment_credits.xml \
  app/src/main/res/layout/fragment_donate.xml \
  app/src/main/res/layout/fragment_editor.xml \
  app/src/main/res/layout/fragment_faq.xml \
  app/src/main/res/layout/fragment_host.xml \
  app/src/main/res/layout/fragment_host_files.xml \
  app/src/main/res/layout/fragment_news.xml \
  app/src/main/res/layout/fragment_servers.xml \
  app/src/main/res/layout/fragment_workbench.xml \
  app/src/main/res/layout/dialog_add_server.xml \
  app/src/main/res/layout/dialog_host_file_create.xml \
  app/src/main/res/layout/dialog_host_file_editor.xml \
  app/src/main/res/layout/dialog_host_file_rename.xml \
  app/src/main/res/layout/dialog_server_selector.xml \
  app/src/main/res/layout/dialog_workbench_prompt.xml \
  app/src/main/res/layout/item_editor_file.xml \
  app/src/main/res/layout/item_host_file.xml \
  app/src/main/res/layout/item_pickup_studio.xml \
  app/src/main/res/layout/item_server_selector.xml \
  app/src/main/res/layout/pickup_creator_overlay.xml \
  app/src/main/res/layout/server_item.xml \
  app/src/main/res/layout/news_item.xml \
  app/src/main/res/layout/faq_item.xml \
  app/src/main/res/layout/spinner_server_dropdown_item.xml \
  app/src/main/res/layout/spinner_server_item.xml

git add -A
git commit -m "chore(stage2): remove local host/editor bloat and duplicate assets"
git push origin main
