"""Build the portable distribution from the verified Android assets."""
from pathlib import Path
import hashlib, shutil, zipfile, tempfile

native = Path(__file__).resolve().parent
root = native.parents[1]
assets = root/'android/assets'
dist = root/'dist'
dist.mkdir(exist_ok=True)
stage = tempfile.TemporaryDirectory(dir=dist)
out = Path(stage.name)/'FloatingMic'
web = out/'web'
(web/'model').mkdir(parents=True,exist_ok=True)
files = []
for name in ('dictation.js','lid.js'):
    files.append(Path(shutil.copyfile(assets/name,web/name)))
files.append(Path(shutil.copyfile(root/'android/res/font/vazirmatn.ttf',web/'vazirmatn.ttf')))
files.append(Path(shutil.copyfile(root/'android/res/raw/vazirmatn_ofl.txt',web/'vazirmatn_ofl.txt')))
for name in ('LICENSE', 'THIRD_PARTY_NOTICES.md'):
    files.append(Path(shutil.copyfile(root/name,web/name)))
for name, digest in {
    'fa.tzf':'a80a02ad9ebf8d07b44ab748f7117a76406dab060b4db24d919095e4aab18d8e',
    'silero_vad.onnx':'f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31',
    'tinyasr.wasm':'feaf674f85b66ff80243397f3c10f103d5eef92ffae277490601ea45af2eb0e7',
    'tinyasr-relaxed.wasm':'02f5b68c069a71596817992adfdfeb1657e979b39fdb9463c48ecbef7acf1e1d',
}.items():
    data = (assets/name).read_bytes()
    if hashlib.sha256(data).hexdigest()!=digest:
        raise ValueError('Invalid asset: '+name)
    dest = web/'model'/name
    dest.write_bytes(data)
    files.append(dest)
for name in ('renderer.html settings.html renderer.js settings.js menu.css menu.js engine.js engine-worker.js '
             'strings.js emoji-commands.js punctuation-commands.js english-terms.js live-diff.js '
             'live-typing.js speech-text.js audio-pipeline.js audio-worklet.js').split():
    files.append(Path(shutil.copyfile(native.parent/name,web/name)))
files.append(Path(shutil.copyfile(native/'target/release/FloatingMic.exe',out/'FloatingMic.exe')))
loader = next((native/'target/release/build').glob('webview2-com-sys*/**/out/x64/WebView2Loader.dll'))
files.append(Path(shutil.copyfile(loader,out/loader.name)))
archive = out.parent/'FloatingMic-Windows.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for f in files:
        z.write(f,f.relative_to(out.parent))
with zipfile.ZipFile(archive) as z:
    if z.testzip() is not None:
        raise ValueError('Invalid Windows archive')

# Keep one portable build. Only replace known application files; never wipe
# the user's folder, Android packages or saved preferences.
live = dist/out.name
live.mkdir(exist_ok=True)
previous = Path(stage.name)/'previous'
previous.mkdir()
installed = []
try:
    for name in ('FloatingMic.exe','WebView2Loader.dll','web',archive.name):
        destination = dist/name if name == archive.name else live/name
        source = archive if name == archive.name else out/name
        if destination.exists():
            destination.rename(previous/name)
        installed.append(destination)
        source.rename(destination)
except OSError:
    for f in reversed(installed):
        if f.exists():
            f.rename(Path(stage.name)/('discard-'+f.name))
        if (previous/f.name).exists():
            (previous/f.name).rename(f)
    raise
stage.cleanup()
final = dist/archive.name
print(final,final.stat().st_size)
