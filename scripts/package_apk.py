#!/usr/bin/env python3
"""
Combines aapt2-linked resources.ap_ and classes.dex into an aligned APK
compatible with Android 11+ (uncompressed & 4-byte aligned resources.arsc).
"""
import sys
import zipfile


def align_zip(base_ap_path: str, dex_path: str, out_apk_path: str) -> None:
    entries = []
    with zipfile.ZipFile(base_ap_path, "r") as zin:
        for info in zin.infolist():
            entries.append((info, zin.read(info.filename)))

    with open(dex_path, "rb") as f:
        dex_bytes = f.read()

    # Write a fresh ZIP, ensuring uncompressed entries (especially resources.arsc)
    # have 4-byte aligned data offsets.
    with zipfile.ZipFile(out_apk_path, "w") as zout:
        def write_aligned(filename: str, data: bytes, compress_type: int) -> None:
            zi = zipfile.ZipInfo(filename)
            zi.compress_type = compress_type
            zi.external_attr = 0o644 << 16
            if compress_type == zipfile.ZIP_STORED:
                # Compute current stream offset after local file header (30 + len(name))
                current_pos = zout.fp.tell()
                header_len = 30 + len(filename.encode("utf-8"))
                rem = (current_pos + header_len) % 4
                if rem != 0:
                    pad = 4 - rem
                    zi.extra = b"\x00" * pad
            zout.writestr(zi, data)

        for info, data in entries:
            ct = zipfile.ZIP_STORED if info.filename == "resources.arsc" or info.compress_type == zipfile.ZIP_STORED else zipfile.ZIP_DEFLATED
            write_aligned(info.filename, data, ct)

        write_aligned("classes.dex", dex_bytes, zipfile.ZIP_DEFLATED)


if __name__ == "__main__":
    if len(sys.argv) != 4:
        print("Usage: package_apk.py <resources.ap_> <classes.dex> <out_unsigned.apk>")
        sys.exit(1)
    align_zip(sys.argv[1], sys.argv[2], sys.argv[3])
