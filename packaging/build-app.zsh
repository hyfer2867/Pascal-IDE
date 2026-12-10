#!/bin/zsh
set -eu
root="${0:A:h:h}"
output="${1:-$root/.pascal-build/Pascal Studio.app}"
if [[ -e "$output" ]]; then
  print -u2 "Destination already exists: $output"
  exit 1
fi
stage=$(mktemp -d)
trap 'rm -rf -- "$stage"' EXIT
app="$stage/Pascal Studio.app"
mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources" "$stage/PascalStudio.iconset"
clang -framework AppKit "$root/packaging/Launcher.m" -o "$app/Contents/MacOS/PascalStudio"
swiftc -module-cache-path "$stage/module-cache" "$root/packaging/Icon.swift" -o "$stage/render-icon"
"$stage/render-icon" 1024 "$stage/icon.png"
for size in 16 32 128 256 512; do
  sips -z "$size" "$size" "$stage/icon.png" --out "$stage/PascalStudio.iconset/icon_${size}x${size}.png" >/dev/null
  sips -z "$((size*2))" "$((size*2))" "$stage/icon.png" --out "$stage/PascalStudio.iconset/icon_${size}x${size}@2x.png" >/dev/null
done
iconutil -c icns "$stage/PascalStudio.iconset" -o "$app/Contents/Resources/PascalStudio.icns"
/usr/bin/plutil -create xml1 "$app/Contents/Info.plist"
for entry in 'CFBundleName:Pascal Studio' 'CFBundleDisplayName:Pascal Studio' 'CFBundleIdentifier:studio.pascal.desktop' 'CFBundleExecutable:PascalStudio' 'CFBundleIconFile:PascalStudio' 'CFBundlePackageType:APPL' 'CFBundleVersion:1'; do
  /usr/bin/plutil -insert "${entry%%:*}" -string "${entry#*:}" "$app/Contents/Info.plist"
done
/usr/bin/plutil -insert PascalStudioWorkspace -string "$root" "$app/Contents/Info.plist"
codesign --force --sign - "$app"
mkdir -p "${output:h}"
ditto "$app" "$output"
print "$output"
