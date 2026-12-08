"""Compare the notes in the app's log (stdin) with a tune read from Composer.kt."""
import pathlib, re, sys

root = pathlib.Path(__file__).resolve().parent.parent
source = (root / "app/src/main/java/com/khozhijon/chimefall/model/Composer.kt").read_text()
name = sys.argv[1]
found = re.search(r'"%s", "[^"]*", "[^"]*", ([\d.]+)f,\s*\n\s*(.*?),\s*\n\s*\),' % name, source)
if not found:
    sys.exit(f"FAIL {name}: tune not found in Composer.kt")
beat, expr = float(found[1]), found[2]
tune = []
for many, degree, beats in re.findall(r"\bn\(([^)]*)\)|Note\((\d+), ([\d.]+)f\)", expr):
    tune += [(int(d), 1.0) for d in many.split(",")] if many else [(int(degree), float(beats))]

# Marble hits are logged at full volume; the closing ring round the circle is quieter.
played = [(int(m[1]), int(m[2])) for m in re.finditer(r"note (\d+) (\d+) 1\.0 ", sys.stdin.read())]
if [d for d, _ in played] != [d for d, _ in tune]:
    sys.exit(f"FAIL {name}: expected {[d for d, _ in tune]}, played {[d for d, _ in played]}")
errors = [abs((b[1] - a[1]) - note[1] * beat * 1000) for a, b, note in zip(played, played[1:], tune)]
print(f"PASS {name}: {len(played)}/{len(tune)} notes in order; "
      f"timing error between notes mean {sum(errors) / len(errors):.0f} ms, worst {max(errors):.0f} ms")
