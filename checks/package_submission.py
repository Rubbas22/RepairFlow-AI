"""Package verified build outputs without requesting exclusive PDF access."""
import argparse
import hashlib
from pathlib import Path
import tempfile
import time
from zipfile import ZipFile, ZIP_DEFLATED, BadZipFile

REPORT = 'RepairFlow_AI_Report_Rubbas_Amjad.pdf'
SOURCE = 'RepairFlowAI-Source.zip'
APK = 'RepairFlowAI-debug.apk'
FILES = [SOURCE, APK, 'lint-results-debug.html', 'BUILD.txt', REPORT]


def package(folder, report=None):
    folder = Path(folder).resolve(strict=True)
    paths = {name: folder / name for name in FILES}
    if report:
        paths[REPORT] = Path(report).expanduser().resolve(strict=True)
    for path in paths.values():
        if not path.is_file() or not path.stat().st_size:
            raise ValueError(f'Missing or empty file: {path}')
    with paths[REPORT].open('rb') as pdf:
        if not pdf.read(5) == b'%PDF-':
            raise ValueError('The report must be a PDF')
    for name, required in [(APK, 'AndroidManifest.xml'), (SOURCE, 'RepairFlowAI/app/build.gradle')]:
        with ZipFile(paths[name]) as archive:
            if required not in archive.namelist() or archive.testzip() is not None:
                raise ValueError(f'Invalid archive: {name}')
    output = folder.parent / (folder.name + '-Verified.zip')
    with tempfile.TemporaryDirectory(dir=folder.parent) as temp:
        pending = Path(temp) / 'pending.zip'
        with ZipFile(pending, 'w', ZIP_DEFLATED) as z:
            for name, path in paths.items():
                z.write(path, name)
        with ZipFile(pending) as z:
            if z.namelist() != FILES or z.testzip() is not None:
                raise BadZipFile('Submission verification failed')
            if hashlib.sha256(z.read(REPORT)).digest() != hashlib.sha256(paths[REPORT].read_bytes()).digest():
                raise ValueError('Report changed while packaging. Please retry.')
        if output.exists():
            output = output.with_name(output.stem + '-' + str(time.time_ns()) + '.zip')
        pending.rename(output)
    return output


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder', type=Path)
    parser.add_argument('--report', type=Path)
    args = parser.parse_args()
    for attempt in range(6):
        try:
            print('Verified 5 files. Submission ZIP:', package(args.folder, args.report))
            break
        except PermissionError as exc:
            if attempt == 5:
                raise SystemExit(f'Close the program locking {exc.filename} and retry.')
            time.sleep(2)
