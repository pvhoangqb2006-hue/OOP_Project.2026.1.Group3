"""Create the same deployable service ZIP on Windows and Linux."""
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent


def build(destination):
    source = ROOT / "service"
    with ZipFile(destination, "w") as bundle:
        for path in sorted((source / "fashion_model").glob("*.py")):
            member = ZipInfo(path.relative_to(source).as_posix())
            member.create_system = 3
            member.external_attr = 0o100644 << 16
            bundle.writestr(member, path.read_bytes().replace(b"\r\n", b"\n"), ZIP_DEFLATED)


if __name__ == "__main__":
    build(ROOT / "fashion-recommendation-service.zip")
