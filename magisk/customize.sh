#!/system/bin/sh
# iOS One UI Icons - Magisk / KernelSU installer.
# Validates the One UI release and flushes only One UI Home's icon caches.
# launcher.db is never touched.

SKIPUNZIP=0

ui_print "******************************************"
ui_print " iOS One UI Icons - icon cache companion"
ui_print "******************************************"

ONEUI_CODE="$(getprop ro.build.version.oneui)"
[ -z "$ONEUI_CODE" ] && ONEUI_CODE="$(getprop ro.build.version.sem)"

case "$ONEUI_CODE" in
  80000|80500|90000)
    ui_print "- One UI version code: $ONEUI_CODE (supported)"
    ;;
  *)
    abort "! Unsupported One UI version '$ONEUI_CODE'. Supported: 80000 (8.0), 80500 (8.5), 90000 (9.0)."
    ;;
esac

LAUNCHER="com.sec.android.app.launcher"

# Remove a single icon-cache path if it exists. Refuses anything whose
# basename is launcher.db or starts with launcher.db as a final safety guard.
remove_icon_cache() {
  path="$1"
  [ -e "$path" ] || return 0
  name="${path##*/}"
  case "$name" in
    launcher.db|launcher.db-*|launcher.db.*)
      ui_print "- skipping protected file: $name"
      return 0
      ;;
  esac
  rm -rf "$path"
  ui_print "- removed $path"
}

flush_launcher_icon_caches() {
  for base in \
    "/data/user/0/$LAUNCHER" \
    "/data/data/$LAUNCHER" \
    "/data/user_de/0/$LAUNCHER"; do
    [ -d "$base" ] || continue
    ui_print "- Checking $base"

    # Icon databases only: Icon.db* and FolderIcon.db*. Never launcher.db*.
    for db in \
      "$base/databases/Icon.db" \
      "$base/databases/Icon.db-"* \
      "$base/databases/FolderIcon.db" \
      "$base/databases/FolderIcon.db-"*; do
      remove_icon_cache "$db"
    done

    # Launcher icon cache directories/files under cache/ and files/.
    for cached in \
      "$base/cache/iconcache" \
      "$base/cache/iconcache"* \
      "$base/cache/icon_cache" \
      "$base/cache/icon_cache"* \
      "$base/cache/iconcache.db" \
      "$base/cache/iconcache.db-"* \
      "$base/cache/icons" \
      "$base/cache/icons"* \
      "$base/cache/app_icons" \
      "$base/cache/app_icons"* \
      "$base/cache/AppIcon"* \
      "$base/files/iconcache" \
      "$base/files/iconcache"* \
      "$base/files/icon_cache" \
      "$base/files/icon_cache"* \
      "$base/files/app_icons" \
      "$base/files/app_icons"*; do
      remove_icon_cache "$cached"
    done
  done
}

ui_print "- Flushing One UI Home icon caches (launcher.db is preserved)"
flush_launcher_icon_caches
ui_print "- Done. Open iOS One UI Icons and select a style; the hooks refresh icons live."
