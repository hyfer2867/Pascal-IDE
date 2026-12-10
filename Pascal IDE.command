#!/bin/zsh
set -eu
cd "${0:A:h}"
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
jbr="/Applications/PyCharm.app/Contents/jbr/Contents/Home"
if [[ -z "${JAVA_HOME:-}" ]]; then
  if [[ -x "$jbr/bin/javac" ]]; then JAVA_HOME="$jbr"; else JAVA_HOME="$(/usr/libexec/java_home -v '17+')"; fi
fi
classes=".pascal-build/studio"
mkdir -p "$classes"
sources=(desktop/*.java)
if [[ ! -e "$classes/.compiled" || -n "$(find desktop -name '*.java' -newer "$classes/.compiled" -print -quit 2>/dev/null)" ]]; then
  "$JAVA_HOME/bin/javac" --release 17 -encoding UTF-8 -d "$classes" "$sources[@]"
  touch "$classes/.compiled"
fi
exec "$JAVA_HOME/bin/java" -Dapple.laf.useScreenMenuBar=true -Dapple.awt.application.appearance=NSAppearanceNameDarkAqua -Dfile.encoding=UTF-8 -Dstudio.home="$PWD" -cp "$classes" PascalStudio "$@"
