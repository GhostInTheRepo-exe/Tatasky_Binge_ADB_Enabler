#!/usr/bin/env python3
"""Cross-platform build script for Tata Play ADB Enabler (no Gradle required)."""

import argparse
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path


def find_sdk_root() -> Path:
    """Locate the Android SDK root from environment variables or standard OS paths."""
    for env_var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(env_var)
        if val and Path(val).is_dir():
            return Path(val)

    candidates = [
        Path.home() / "Android" / "Sdk",
        Path.home() / "Library" / "Android" / "sdk",
        Path(os.environ.get("LOCALAPPDATA", "")) / "Android" / "Sdk",
    ]
    for path in candidates:
        if path.is_dir():
            return path
    raise FileNotFoundError("Android SDK not found. Set ANDROID_HOME or ANDROID_SDK_ROOT.")


def pick_latest_subdir(parent: Path, prefix: str = "") -> Path:
    """Select the highest versioned subdirectory inside parent."""
    dirs = [d for d in parent.iterdir() if d.is_dir() and d.name.startswith(prefix)]
    if not dirs:
        raise FileNotFoundError(f"No matching subdirectories in {parent}")
    return sorted(dirs)[-1]


def resolve_tool(name: str, search_dir: Path | None = None) -> str:
    """Resolve an executable on Windows or POSIX."""
    if search_dir is not None:
        for suffix in ("", ".exe", ".bat", ".cmd"):
            candidate = search_dir / f"{name}{suffix}"
            if candidate.is_file():
                return str(candidate)
    found = shutil.which(name)
    if found:
        return found
    raise FileNotFoundError(f"Required tool '{name}' not found.")


def build(output_apk: Path) -> None:
    app_dir = Path(__file__).resolve().parent
    src_root = app_dir / "src"
    bin_dir = app_dir / "bin"
    manifest = app_dir / "AndroidManifest.xml"
    intermediate_apk = app_dir / "intermediate.apk"
    aligned_apk = app_dir / "aligned.apk"
    keystore = app_dir / "debug.keystore"

    sdk = find_sdk_root()
    build_tools = pick_latest_subdir(sdk / "build-tools")
    platform_dir = pick_latest_subdir(sdk / "platforms", prefix="android-")
    android_jar = platform_dir / "android.jar"

    java_home = os.environ.get("JAVA_HOME")
    java_bin = Path(java_home) / "bin" if java_home else None

    javac = resolve_tool("javac", java_bin)
    keytool = resolve_tool("keytool", java_bin)
    aapt2 = resolve_tool("aapt2", build_tools)
    d8 = resolve_tool("d8", build_tools)
    zipalign = resolve_tool("zipalign", build_tools)
    apksigner = resolve_tool("apksigner", build_tools)

    shutil.rmtree(bin_dir, ignore_errors=True)
    bin_dir.mkdir(parents=True, exist_ok=True)
    output_apk.parent.mkdir(parents=True, exist_ok=True)

    java_files = [str(p) for p in src_root.rglob("*.java")]
    if not java_files:
        raise RuntimeError(f"No .java source files found under {src_root}")

    print(f"Using SDK: {sdk} ({build_tools.name}, {platform_dir.name})")
    subprocess.run([javac, "--release", "8", "-cp", str(android_jar), "-d", str(bin_dir), *java_files], check=True)

    class_files = [str(p) for p in bin_dir.rglob("*.class")]
    subprocess.run([d8, "--lib", str(android_jar), "--output", str(bin_dir), *class_files], check=True)

    subprocess.run([aapt2, "link", "-I", str(android_jar), "--manifest", str(manifest), "-o", str(intermediate_apk)], check=True)

    with zipfile.ZipFile(intermediate_apk, "a") as archive:
        archive.write(bin_dir / "classes.dex", "classes.dex")

    if aligned_apk.exists():
        aligned_apk.unlink()
    subprocess.run([zipalign, "-v", "-p", "4", str(intermediate_apk), str(aligned_apk)], check=True)

    if not keystore.exists():
        subprocess.run([
            keytool, "-genkeypair",
            "-keystore", str(keystore),
            "-alias", "debugkey",
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "10000",
            "-storepass", "android",
            "-keypass", "android",
            "-dname", "CN=Debug,O=Android,C=US",
        ], check=True)

    shutil.copyfile(aligned_apk, output_apk)
    subprocess.run([
        apksigner, "sign",
        "--ks", str(keystore),
        "--ks-key-alias", "debugkey",
        "--ks-pass", "pass:android",
        "--key-pass", "pass:android",
        str(output_apk),
    ], check=True)

    print(f"Built signed APK at: {output_apk}")


if __name__ == "__main__":
    default_out = Path(__file__).resolve().parent.parent / "dist" / "TataPlayAdbTrigger.apk"
    parser = argparse.ArgumentParser(description="Build TataPlayAdbTrigger.apk")
    parser.add_argument("-o", "--output", type=Path, default=default_out, help="Output APK path")
    args = parser.parse_args()
    try:
        build(args.output)
    except Exception as exc:
        print(f"Build failed: {exc}", file=sys.stderr)
        sys.exit(1)
