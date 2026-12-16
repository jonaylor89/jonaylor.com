# Generating Power-Law Distributions Using Quincunxes

Source for the Goeschel Board paper. The published PDF is
`apps/site/public/goeschel-board/paper.pdf` (served at `/goeschel-board/paper.pdf`).

## Build

Run from this directory:

```sh
pdflatex pareto_galton_board && bibtex pareto_galton_board \
  && pdflatex pareto_galton_board && pdflatex pareto_galton_board
```

Or `latexmk -pdf pareto_galton_board`. Needs TeX Live with `IEEEtran` and `booktabs`
(BasicTeX: `sudo tlmgr install ieeetran booktabs latexmk`). arXiv doesn't run BibTeX, so an arXiv upload
needs the generated `pareto_galton_board.bbl` alongside the `.tex`, `fig/`, and `refs.bib`.

## Checks and publishing

`papers/check.sh papers/goeschel-board pareto_galton_board <out-dir>` builds the PDF and the
arXiv zip in temp dirs and fails on errors, unresolved references, BibTeX warnings, overfull
lines, unembedded fonts, or an arXiv package that doesn't build without BibTeX.

`.github/workflows/papers.yml` runs it on every PR and push that touches `papers/`. On `main`,
if the PDF changed, it commits it to `apps/site/public/goeschel-board/paper.pdf`, and Cloudflare
redeploys the site. Edit the `.tex` here, not that PDF. The workflow's artifacts include the
arXiv zip.

## Layout

- `pareto_galton_board.tex`, `refs.bib`: the paper.
- `fig/`: the four figures the paper includes.
- `acr/`: the five-stage acrylic apparatus (Sections IV–VII). Run scripts from this directory.
  - `middle.dxf`, `pegs.dxf`: laser-cut fabrication files.
  - `extract.py`: DXF → `board.json` (geometry for the simulator).
  - `simA.js`: 2D rigid-disc simulation (`node acr/simA.js <balls> <seed>`).
  - `sweep.py`: contact-parameter sweep → `sweep.json` (Table IV).
  - `measured.py`: statistics for the 853-ball run → `measured.json` (Table III, Fig. 4).
  - `figsA.py`: draws `fig/acr_board.pdf`, `fig/acr_stage.pdf`, `fig/acr_result.pdf`.
  - `tableI_K5.json`: Monte Carlo sampling distribution of α̂ (Table I).
- Top level `figs.py`, `sim.js`, `final.json`, `theory.json`: the earlier six-stage wooden
  design (inches). The paper no longer reports it; `figs.py` still draws `fig/concept.pdf`, and
  `sweep.py` still simulates it alongside the acrylic board.

## Known gaps

`figs.py` (which draws `fig/concept.pdf`) imports a `geom.py` module and reads a
`results.json` that weren't recovered with this source, so it won't run as-is. The committed
`fig/concept.pdf` is the one used in the published PDF. Everything under `acr/`, and the
reference-design runs in `sweep.py` (`sim.js` with `GEOM=final.json`), have all their inputs.

Python scripts use numpy, scipy, matplotlib, and ezdxf.
