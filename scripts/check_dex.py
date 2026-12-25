#!/usr/bin/env python3
"""Verify an APK's DEX files define every non-framework class they reference.

Android resolves classes from the platform (android.jar) at runtime; every other
class referenced by the app or its bundled libraries must be present in the APK's
DEX files. This catches incomplete dependency sets that produce install-time
verification failures or runtime NoClassDefFoundError.
"""
import argparse, struct, sys, zipfile

def uleb_end(data, p):
    while data[p] & 0x80:
        p += 1
    return p + 1

def dex_types(data):
    assert data[:4] == b'dex\n', 'not a dex file'
    (ss, so) = struct.unpack_from('<II', data, 0x38)
    (ts, to) = struct.unpack_from('<II', data, 0x40)
    (cs, co) = struct.unpack_from('<II', data, 0x60)
    def string_at(idx):
        p = struct.unpack_from('<I', data, so + 4 * idx)[0]
        e = uleb_end(data, p)
        end = data.index(b'\0', e)
        return data[e:end].decode('utf-8', 'replace')
    names = [string_at(struct.unpack_from('<I', data, to + 4 * i)[0]) for i in range(ts)]
    defined = {names[struct.unpack_from('<I', data, co + 32 * i)[0]] for i in range(cs)}
    return set(names), defined

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('apk')
    ap.add_argument('--android-jar', default='/tmp/toolchain/minapk/package/tools/android.jar')
    args = ap.parse_args()
    with zipfile.ZipFile(args.android_jar) as aj:
        framework = {n[:-6].replace('/', '.') for n in aj.namelist() if n.endswith('.class')}
    with zipfile.ZipFile(args.apk) as z:
        dexes = [n for n in sorted(z.namelist()) if n.startswith('classes') and n.endswith('.dex')]
        if not dexes:
            print('FAIL: no DEX files', file=sys.stderr); return 1
        all_types, defined = set(), set()
        for n in dexes:
            t, d = dex_types(z.read(n))
            all_types |= t; defined |= d
    # Runtime-provided annotations and hidden platform/JDK-internal classes
    # that are not exposed in the compile-time android.jar stub.
    allowed_prefixes = (
        'Ldalvik/annotation/', 'Ljava/lang/instrument/', 'Lsun/misc/',
        'Landroid/view/DisplayListCanvas;', 'Landroid/view/HardwareCanvas;',
        'Landroid/view/RenderNode;',
    )
    missing = set()
    for t in all_types:
        if not (t.startswith('L') and t.endswith(';')):
            continue  # primitive, array, or generic-signature string
        cls = t[1:-1].replace('/', '.')
        if cls in framework or t in defined or t.startswith(allowed_prefixes):
            continue
        missing.add(t)
    if missing:
        print('FAIL: %d unresolved non-framework class references:' % len(missing), file=sys.stderr)
        for m in sorted(missing):
            print('  ' + m, file=sys.stderr)
        return 1
    print('DEX OK: %d dex files, %d defined classes, 0 unresolved non-framework refs'
          % (len(dexes), len(defined)))
    return 0

if __name__ == '__main__':
    sys.exit(main())
