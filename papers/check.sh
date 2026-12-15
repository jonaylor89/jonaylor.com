#!/usr/bin/env bash
# Build a paper and check it is clean enough to publish and to submit to arXiv.
#
#   papers/check.sh <paper-dir> <main-tex-name> <out-dir>
#   e.g. papers/check.sh papers/goeschel-board pareto_galton_board /tmp/paper-out
#
# Writes <out-dir>/<name>.pdf and <out-dir>/<name>-arxiv.zip. Builds in temp dirs, so the
# source tree stays clean. Set SOURCE_DATE_EPOCH for a byte-reproducible PDF (CI sets it to
# the last commit time); otherwise the newest source file's mtime is used.
set -euo pipefail

if [ $# -ne 3 ]; then
	echo "usage: $0 <paper-dir> <main-tex-name> <out-dir>" >&2
	exit 2
fi
src=$(cd "$1" && pwd)
name=$2
mkdir -p "$3"
out=$(cd "$3" && pwd)
build=$(mktemp -d)
arxiv=$(mktemp -d)
trap 'rm -rf "$build" "$arxiv"' EXIT

failed=0
fail() {
	echo "::error::$*"
	failed=1
}

if [ -z "${SOURCE_DATE_EPOCH:-}" ]; then
	SOURCE_DATE_EPOCH=$(find "$src" -type f -exec stat -c %Y {} + 2>/dev/null | sort -n | tail -1 ||
		find "$src" -type f -exec stat -f %m {} + | sort -n | tail -1)
fi
export SOURCE_DATE_EPOCH FORCE_SOURCE_DATE=1

# 1. Full build (pdflatex + bibtex until stable).
cp -R "$src"/. "$build"/
cd "$build"
if ! latexmk -pdf -interaction=nonstopmode -halt-on-error "$name.tex" >latexmk.out 2>&1; then
	tail -40 latexmk.out
	fail "LaTeX build failed"
	exit 1
fi

# 2. Log checks: unresolved references, unstable labels, overfull lines, BibTeX problems.
log="$name.log"
grep -nE "LaTeX Warning: (Reference|Citation) .* undefined|There were undefined references|There were multiply-defined labels|Label\(s\) may have changed" "$log" &&
	fail "unresolved or unstable references (see $log above)"
grep -n "Overfull \\\\hbox" "$log" && fail "text runs into the margin (Overfull \\hbox above)"
if [ -f "$name.blg" ]; then
	grep -nE "^Warning--|error message" "$name.blg" && fail "BibTeX warnings or errors (see above)"
fi

# 3. Every font embedded (arXiv and most journals require it).
if command -v pdffonts >/dev/null; then
	pdffonts "$name.pdf" | awk 'NR > 2 && $(NF - 4) != "yes" { print; bad = 1 } END { exit bad }' ||
		fail "fonts not embedded (listed above)"
else
	echo "pdffonts not installed; skipping font-embedding check"
fi

# 4. arXiv package: .tex + generated .bbl + .bib + fig/. arXiv runs pdflatex but not BibTeX,
#    so rebuild from the zip alone and make sure every citation still resolves.
zip -X -q -r "$out/$name-arxiv.zip" "$name.tex" "$name.bbl" ./*.bib fig
(
	cd "$arxiv"
	unzip -q "$out/$name-arxiv.zip"
	pdflatex -interaction=nonstopmode -halt-on-error "$name.tex" >/dev/null &&
		pdflatex -interaction=nonstopmode -halt-on-error "$name.tex" >/dev/null
) || fail "arXiv package does not build without BibTeX"
grep -nE "LaTeX Warning: (Reference|Citation) .* undefined" "$arxiv/$name.log" &&
	fail "arXiv package has unresolved references"

cp "$name.pdf" "$out/$name.pdf"
if [ "$failed" -ne 0 ]; then
	exit 1
fi
echo "OK: $out/$name.pdf, $out/$name-arxiv.zip"
