#!/usr/bin/env bash
# Safe repo search: git grep without the generated files, every line cut short, a cap on hits.
#
#   tools/grep.sh PATTERN                      # whole repo
#   tools/grep.sh -i "machine armour"          # any git grep option before the pattern
#   tools/grep.sh -w fear -- engine/src/main   # limit to paths after --
#   GREP_MAX=300 tools/grep.sh DICE            # raise the cap on hits (default 80)
#   GREP_WIDTH=400 tools/grep.sh ...           # longer lines (default 220 characters)
#
# Leaves out calculator.html (generated, one line is 57,000 characters) and the Gradle wrapper.
# Use it instead of plain `git grep` or `grep -r`: one hit on a generated line can cost
# thousands of tokens.
set -u
max=${GREP_MAX:-80}
width=${GREP_WIDTH:-220}
excl=(':!*calculator.html' ':!gradlew' ':!gradlew.bat' ':!gradle/wrapper/*')
args=("$@")
has_dd=0
for a in "${args[@]}"; do [ "$a" = "--" ] && has_dd=1; done
if [ $has_dd = 1 ]; then args+=("${excl[@]}"); else args+=(-- . "${excl[@]}"); fi
git grep -n -I --color=never "${args[@]}" > /tmp/.grep.$$ 2>&1
code=$?
total=$(wc -l < /tmp/.grep.$$)
awk -v w="$width" '{ if (length($0) > w) print substr($0, 1, w) " …[cut]"; else print }' /tmp/.grep.$$ | head -n "$max"
[ "$total" -gt "$max" ] && echo "… $total hits, first $max shown: narrow the pattern or the paths (or set GREP_MAX)."
rm -f /tmp/.grep.$$
exit $code
