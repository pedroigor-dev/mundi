"""Download pinned Argos models, check SHA-256 and extract inside models/."""

import hashlib
import shutil
import tempfile
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

MODELS = {
    "pb_en": (69447841, "578e9c504595ac85f8e8e0b31e4f53c84e38e7638db8c3c8df384d05eac2671b"),
    "en_pb": (66179201, "1d1cd5e9540c6b38c258bed002a42d3b311b8a189acb74feaa311ef30d175c5b"),
}
ROOT = Path(__file__).resolve().parent / "models"
BASE = "https://data.argosopentech.com/argospm/v1/"


def install(direction, size, digest):
    folder = ROOT / f"translate-{direction}-1_9"
    if ((folder / ".verified-sha256").is_file()
            and (folder / ".verified-sha256").read_text() == digest
            and all((folder / name).is_file() for name in (
                "sentencepiece.model", "model/model.bin", "model/config.json", "model/shared_vocabulary.json"))):
        print(f"{direction}: already installed", flush=True)
        return
    url = BASE + f"translate-{direction}-1_9.argosmodel"
    with tempfile.TemporaryDirectory(prefix="mundi-model-") as directory:
        temp = Path(directory)

        def download_part(index):
            start, end = size * index // 8, size * (index + 1) // 8 - 1
            request = urllib.request.Request(url, headers={"Range": f"bytes={start}-{end}"})
            for attempt in range(3):
                try:
                    with urllib.request.urlopen(request, timeout=60) as response:
                        if response.status != 206:
                            raise IOError("Model host did not honor the requested range")
                        content = response.read(end - start + 2)
                    if len(content) != end - start + 1:
                        raise IOError("Incomplete model download")
                    (temp / str(index)).write_bytes(content)
                    return
                except (IOError, TimeoutError):
                    if attempt == 2:
                        raise

        print(f"Downloading {direction} ({size // 1_000_000} MB)…", flush=True)
        with ThreadPoolExecutor(max_workers=8) as executor:
            list(executor.map(download_part, range(8)))
        archive = temp / "model.zip"
        with archive.open("wb") as output:
            for index in range(8):
                with (temp / str(index)).open("rb") as part:
                    shutil.copyfileobj(part, output)
        if hashlib.sha256(archive.read_bytes()).hexdigest() != digest:
            raise ValueError("Model checksum mismatch; no model was installed")
        with zipfile.ZipFile(archive) as package:
            for member in package.infolist():
                target = (ROOT / member.filename).resolve()
                if not target.is_relative_to(folder.resolve()) or member.file_size > 300_000_000:
                    raise ValueError("Unsafe model archive entry")
            package.extractall(ROOT)
        (folder / ".verified-sha256").write_text(digest)
        print(f"{direction}: verified and installed", flush=True)


if __name__ == "__main__":
    ROOT.mkdir(parents=True, exist_ok=True)
    for direction, (size, digest) in MODELS.items():
        install(direction, size, digest)
