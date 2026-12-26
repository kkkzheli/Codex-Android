# © 2026 kkkzheli — Codex for Android (kkkzheli)
#!/usr/bin/env python3
"""Download, verify and stage the pinned Codex Android runtime payloads.

Outputs (git-ignored):
  app/src/main/assets/runtime/debian-rootfs.tgz
  app/src/main/assets/runtime/codex-0.180.0-linux-arm64.tgz
  app/src/main/assets/runtime/cacert.pem
  app/src/main/assets/runtime/runtime.json
  app/src/main/jniLibs/arm64-v8a/libproot.so
  app/src/main/jniLibs/arm64-v8a/libproot_loader.so
  app/src/main/jniLibs/arm64-v8a/libtalloc_impl.so
  app/src/main/jniLibs/arm64-v8a/libandroid_shmem.so

Only the Python standard library is used. Downloads resume with HTTP Range and
are retried; a checksum mismatch deletes the bad file and fails the run.
"""

from __future__ import annotations

import argparse
import copy
import hashlib
import io
import json
import shutil
import sys
import tarfile
import time
import urllib.request
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
ROOT = SCRIPT_DIR.parent
LOCK = json.loads((SCRIPT_DIR / "runtime.lock.json").read_text(encoding="utf-8"))
CACHE = ROOT / "build" / "runtime-cache"
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "runtime"
JNI = ROOT / "app" / "src" / "main" / "jniLibs" / "arm64-v8a"

USER_AGENT = "Codex-Android-runtime-fetch/0.1"
DEB_TARGETS = {
    "proot": {
        "usr/bin/proot": "libproot.so",
        "usr/libexec/proot/loader": "libproot_loader.so",
    },
    "libtalloc": {
        "usr/lib/libtalloc.so.2.6.0": "libtalloc_impl.so",
    },
    "libandroid_shmem": {
        "usr/lib/libandroid-shmem.so": "libandroid_shmem.so",
    },
}


class FetchError(RuntimeError):
    pass


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def http_json(url: str, headers: dict[str, str] | None = None) -> dict:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, **(headers or {})})
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.loads(response.read().decode("utf-8"))


def file_matches(path: Path, size: int, sha256: str) -> bool:
    return path.is_file() and path.stat().st_size == size and sha256_file(path) == sha256


def download(
    url: str,
    dest: Path,
    size: int,
    sha256: str,
    headers: dict[str, str] | None = None,
    retries: int = 3,
    label: str | None = None,
) -> None:
    name = label or dest.name
    dest.parent.mkdir(parents=True, exist_ok=True)
    if file_matches(dest, size, sha256):
        print(f"[skip] {name} already verified")
        return
    if dest.exists() and dest.stat().st_size >= size:
        dest.unlink()

    last_error: Exception | None = None
    for attempt in range(1, retries + 1):
        try:
            existing = dest.stat().st_size if dest.exists() else 0
            request_headers = {"User-Agent": USER_AGENT, **(headers or {})}
            if existing:
                request_headers["Range"] = f"bytes={existing}-"
            request = urllib.request.Request(url, headers=request_headers)
            with urllib.request.urlopen(request, timeout=120) as response:
                resuming = existing > 0 and response.status == 206
                if not resuming:
                    existing = 0
                mode = "ab" if resuming else "wb"
                last_report = time.time()
                with dest.open(mode) as handle:
                    while True:
                        chunk = response.read(256 * 1024)
                        if not chunk:
                            break
                        handle.write(chunk)
                        existing += len(chunk)
                        now = time.time()
                        if now - last_report >= 10:
                            print(f"[get ] {name}: {existing / 1_048_576:.1f}/{size / 1_048_576:.1f} MiB", flush=True)
                            last_report = now
            if dest.stat().st_size != size:
                raise FetchError(f"size mismatch: got {dest.stat().st_size}, expected {size}")
            actual = sha256_file(dest)
            if actual != sha256:
                dest.unlink()
                raise FetchError(f"sha256 mismatch: got {actual}, expected {sha256}")
            print(f"[ok  ] {name}")
            return
        except Exception as exc:  # noqa: BLE001 - report and retry any network/verify failure
            last_error = exc
            print(f"[retry {attempt}/{retries}] {name}: {exc}", file=sys.stderr, flush=True)
            if dest.exists() and dest.stat().st_size == size:
                dest.unlink()
            if attempt < retries:
                time.sleep(2 * attempt)
    raise FetchError(f"failed to fetch {name}: {last_error}")


def resolve_debian_layer() -> tuple[str, dict[str, str], int, str]:
    layer = LOCK["debian"]
    token = http_json(layer["tokenUrl"])["token"]
    auth = {"Authorization": f"Bearer {token}"}
    index_headers = {
        **auth,
        "Accept": "application/vnd.oci.image.index.v1+json, application/vnd.docker.distribution.manifest.list.v2+json",
    }
    index = http_json(
        f"{layer['registry']}/v2/{layer['repository']}/manifests/{layer['reference']}",
        index_headers,
    )
    arm64 = next(
        (
            item
            for item in index.get("manifests", [])
            if item.get("platform", {}).get("architecture") == "arm64"
            and item.get("platform", {}).get("os") == "linux"
        ),
        None,
    )
    if arm64 is None or arm64.get("digest") != layer["manifestDigest"]:
        raise FetchError(f"unexpected Debian arm64 manifest: {arm64}")
    manifest_headers = {
        **auth,
        "Accept": "application/vnd.oci.image.manifest.v1+json, application/vnd.docker.distribution.manifest.v2+json",
    }
    manifest = http_json(
        f"{layer['registry']}/v2/{layer['repository']}/manifests/{arm64['digest']}",
        manifest_headers,
    )
    layers = manifest.get("layers", [])
    if len(layers) != 1 or layers[0].get("digest") != layer["layerDigest"]:
        raise FetchError(f"unexpected Debian layer list: {[item.get('digest') for item in layers]}")
    blob_url = f"{layer['registry']}/v2/{layer['repository']}/blobs/{layer['layerDigest']}"
    return blob_url, auth, layer["size"], layer["sha256"]


def parse_ar_member(deb_bytes: bytes, prefix: str) -> bytes:
    if deb_bytes[:8] != b"!<arch>\n":
        raise FetchError("not an ar archive")
    offset = 8
    while offset + 60 <= len(deb_bytes):
        header = deb_bytes[offset : offset + 60]
        name = header[:16].decode("ascii").strip().rstrip("/")
        size = int(header[48:58].decode("ascii").strip())
        body = deb_bytes[offset + 60 : offset + 60 + size]
        offset += 60 + size + (size % 2)
        if name.startswith(prefix):
            return body
    raise FetchError(f"missing {prefix}* member")


def extract_jni_from_debs() -> dict[str, str]:
    JNI.mkdir(parents=True, exist_ok=True)
    hashes: dict[str, str] = {}
    for key, mapping in DEB_TARGETS.items():
        deb_path = CACHE / f"{key}.deb"
        data_member = parse_ar_member(deb_path.read_bytes(), "data.tar")
        found: dict[str, bytes] = {}
        with tarfile.open(fileobj=io.BytesIO(data_member), mode="r:*") as archive:
            for member in archive.getmembers():
                if not member.isfile():
                    continue
                normalized = member.name.lstrip("./")
                for source, output in mapping.items():
                    if normalized == source or normalized.endswith("/" + source):
                        extracted = archive.extractfile(member)
                        if extracted is None:
                            raise FetchError(f"cannot read {member.name} from {deb_path.name}")
                        found[output] = extracted.read()
        for source, output in mapping.items():
            if output not in found:
                raise FetchError(f"{deb_path.name}: missing {source}")
            target = JNI / output
            target.write_bytes(found[output])
            target.chmod(0o755)
            hashes[output] = hashlib.sha256(found[output]).hexdigest()
            print(f"[jni ] {output} ({len(found[output])} bytes)")
    return hashes


def normalize_rootfs_tar(raw: Path, output: Path) -> None:
    """Materialize hardlinks as regular files.

    Android's SELinux policy denies link(2) inside app data, so toybox tar fails
    when extracting Debian's hardlinked files (e.g. usr/bin/perl5.40.1). Rewriting
    the rootfs archive at build time keeps on-device extraction link-free.
    """
    with tarfile.open(raw, "r:gz") as archive:
        hardlinks = [member for member in archive if member.islnk()]
        targets = {member.linkname for member in hardlinks}

    contents: dict[str, bytes] = {}
    if targets:
        with tarfile.open(raw, "r:gz") as archive:
            for member in archive:
                if member.isfile() and member.name in targets:
                    extracted = archive.extractfile(member)
                    if extracted is None:
                        raise FetchError(f"cannot read hardlink target {member.name}")
                    contents[member.name] = extracted.read()
        missing = targets - contents.keys()
        if missing:
            raise FetchError(f"hardlink targets missing from rootfs: {sorted(missing)}")

    temporary = output.with_name(output.name + ".tmp")
    member_count = 0
    with tarfile.open(raw, "r:gz") as source, tarfile.open(temporary, "w:gz", compresslevel=6) as target:
        for member in source:
            if member.islnk():
                data = contents.get(member.linkname)
                if data is None:
                    raise FetchError(f"no content for hardlink {member.name} -> {member.linkname}")
                regular = copy.copy(member)
                regular.type = tarfile.REGTYPE
                regular.linkname = ""
                regular.size = len(data)
                target.addfile(regular, io.BytesIO(data))
            else:
                extracted = source.extractfile(member) if member.isfile() else None
                target.addfile(member, extracted)
            member_count += 1
    temporary.replace(output)
    print(
        f"[rootfs] normalized {member_count} members, materialized {len(hardlinks)} hardlink(s), "
        f"{output.stat().st_size} bytes",
        flush=True,
    )


def stage() -> None:
    for directory in (CACHE, ASSETS):
        directory.mkdir(parents=True, exist_ok=True)

    debian_url, debian_headers, debian_size, debian_sha = resolve_debian_layer()
    raw_rootfs = CACHE / "debian-rootfs-raw.tgz"
    download(debian_url, raw_rootfs, debian_size, debian_sha, debian_headers, label="debian-rootfs-raw.tgz")
    normalized_rootfs = CACHE / "debian-rootfs.tgz"
    normalize_rootfs_tar(raw_rootfs, normalized_rootfs)
    rootfs_sha256 = sha256_file(normalized_rootfs)
    rootfs_size = normalized_rootfs.stat().st_size
    codex = LOCK["codex"]
    download(codex["url"], CACHE / "codex-0.180.0-linux-arm64.tgz", codex["size"], codex["sha256"])
    ca_bundle = LOCK["caBundle"]
    download(ca_bundle["url"], CACHE / "cacert.pem", ca_bundle["size"], ca_bundle["sha256"], label="cacert.pem")
    for key, deb in LOCK["debs"].items():
        download(deb["url"], CACHE / f"{key}.deb", deb["size"], deb["sha256"], label=f"{key}.deb")

    shutil.copyfile(normalized_rootfs, ASSETS / "debian-rootfs.tgz")
    shutil.copyfile(CACHE / "codex-0.180.0-linux-arm64.tgz", ASSETS / "codex-0.180.0-linux-arm64.tgz")
    shutil.copyfile(CACHE / "cacert.pem", ASSETS / "cacert.pem")
    jni_hashes = extract_jni_from_debs()

    manifest = {
        "revision": LOCK["revision"],
        "rootfsRawSha256": LOCK["debian"]["sha256"],
        "rootfsSha256": rootfs_sha256,
        "rootfsSize": rootfs_size,
        "codexSha256": LOCK["codex"]["sha256"],
        "caBundleSha256": ca_bundle["sha256"],
        "caBundleSize": ca_bundle["size"],
        "jniSha256": jni_hashes,
    }
    (ASSETS / "runtime.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    verify_outputs(manifest)
    print(f"[done] runtime {manifest['revision']} staged")


def verify_outputs(manifest: dict | None = None) -> None:
    manifest_path = ASSETS / "runtime.json"
    if manifest is None:
        if not manifest_path.is_file():
            raise FetchError("runtime.json missing; run without --verify-only first")
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    if manifest.get("revision") != LOCK["revision"]:
        raise FetchError(f"runtime revision mismatch: {manifest.get('revision')}")
    expected_assets = {
        "debian-rootfs.tgz": (manifest["rootfsSize"], manifest["rootfsSha256"]),
        "codex-0.180.0-linux-arm64.tgz": (LOCK["codex"]["size"], LOCK["codex"]["sha256"]),
        "cacert.pem": (LOCK["caBundle"]["size"], LOCK["caBundle"]["sha256"]),
    }
    for name, (size, sha) in expected_assets.items():
        if not file_matches(ASSETS / name, size, sha):
            raise FetchError(f"asset verification failed: {name}")
    for output, expected_hash in manifest.get("jniSha256", {}).items():
        path = JNI / output
        if not path.is_file() or sha256_file(path) != expected_hash:
            raise FetchError(f"jni verification failed: {output}")
    if len(manifest.get("jniSha256", {})) != 4:
        raise FetchError("runtime.json does not list all 4 jni libraries")
    print("[verified] all runtime payloads match the lock")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify-only", action="store_true", help="only verify staged outputs")
    args = parser.parse_args()
    try:
        if args.verify_only:
            verify_outputs()
        else:
            stage()
        return 0
    except FetchError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
