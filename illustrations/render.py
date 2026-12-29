"""Rebuild the twelve new trees, articulated layers and seasonal backgrounds."""
from pathlib import Path
from PIL import Image
import runpy

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / "build/illustrations"
DRAWABLE = ROOT / "res/drawable-nodpi"

def main():
    (WORK / "trees").mkdir(parents=True,exist_ok=True)
    for module in ("spring","summer","alpine","tales","twilight","seasons"):
        runpy.run_path(str(Path(__file__).with_name(module+".py")),run_name="__main__")
    for i in range(1,13):
        with Image.open(WORK / "trees" / f"{i:02}.png") as tree:
            assert tree.mode == "RGBA" and tree.size == (960,1050)
            tree.resize((540,591),Image.Resampling.LANCZOS).save(
                DRAWABLE / f"tree{i+9}.webp", quality=94, method=6)

if __name__ == "__main__":
    main()
