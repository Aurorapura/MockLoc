"""纯命令行构建 APK：aapt2 + ecj + d8 + zipalign + apksigner，不需要 Android Studio / Gradle。

环境变量（均可选，默认值对应 README「构建与运行」里的目录布局）：
  MOCKLOC_WORK       英文构建工作目录（aapt2/d8 对中文路径不友好），默认 C:/mlbuild
  MOCKLOC_TOOLCHAIN  Android 构建工具目录，默认 <WORK>/toolchain
  MOCKLOC_JAVA       运行 ecj / d8 / apksigner 的 java.exe，默认 <WORK>/jdk17/jdk4py/java-runtime/bin/java.exe
  MOCKLOC_AMAP       高德地图 Android SDK 解压目录，默认 <WORK>/amap
"""
import datetime
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import NameOID

ROOT = Path(__file__).resolve().parent
WORK = Path(os.environ.get("MOCKLOC_WORK", "C:/mlbuild"))          # aapt2 不认中文路径，统一在英文目录构建
TC = Path(os.environ.get("MOCKLOC_TOOLCHAIN", str(WORK / "toolchain")))
BT = TC / "android-14"
ANDROID_JAR = TC / "android-13" / "android.jar"
JAVA = Path(os.environ.get("MOCKLOC_JAVA", str(WORK / "jdk17" / "jdk4py" / "java-runtime" / "bin" / "java.exe")))
BUILD = WORK / "build"
DIST = ROOT / "dist"
KEY = ROOT / "signing" / "mockloc.pk8"
CRT = ROOT / "signing" / "mockloc.pem"

# 高德地图 SDK（解压自官方 AMap_Android_SDK_All.zip）
AMAP = Path(os.environ.get("MOCKLOC_AMAP", str(WORK / "amap")))
AMAP_JAR = AMAP / "amap.jar"
AMAP_ASSETS = AMAP / "assets"
AMAP_SOS = [AMAP / "libAMapSDK_MAP_v11_3_100.so", AMAP / "libapssdk.so"]
KEY_FILE = ROOT / "apikey.txt"

VERSION = "2.20"


def run(cmd, **kw):
    print("$", " ".join(str(c) for c in cmd[:6]), "..." if len(cmd) > 6 else "")
    p = subprocess.run([str(c) for c in cmd], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if p.stdout.strip():
        print(p.stdout.strip()[:2000])
    if p.returncode != 0:
        print(p.stderr.strip()[:4000], file=sys.stderr)
        raise SystemExit(f"FAILED ({p.returncode}): {cmd[0]}")
    return p


def ensure_key():
    if KEY.exists() and CRT.exists():
        return
    KEY.parent.mkdir(parents=True, exist_ok=True)
    print("生成签名密钥（自签名，仅自用）…")
    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    name = x509.Name([
        x509.NameAttribute(NameOID.COMMON_NAME, "MockLoc Self-Signed"),
        x509.NameAttribute(NameOID.ORGANIZATION_NAME, "personal"),
    ])
    now = datetime.datetime.now(datetime.timezone.utc)
    cert = (x509.CertificateBuilder()
            .subject_name(name).issuer_name(name)
            .public_key(key.public_key())
            .serial_number(x509.random_serial_number())
            .not_valid_before(now - datetime.timedelta(days=1))
            .not_valid_after(now + datetime.timedelta(days=365 * 25))
            .add_extension(x509.BasicConstraints(ca=False, path_length=None), critical=True)
            .sign(key, hashes.SHA256()))
    KEY.write_bytes(key.private_bytes(
        serialization.Encoding.DER,
        serialization.PrivateFormat.PKCS8,
        serialization.NoEncryption()))
    CRT.write_bytes(cert.public_bytes(serialization.Encoding.PEM))


def run_tests():
    """纯 JVM 单元测试：不依赖 Android，编译前先跑，失败即中止构建。"""
    src = ROOT / "src" / "com" / "self" / "mockloc"
    test = ROOT / "tests" / "com" / "self" / "mockloc"
    out = WORK / "testclasses"
    if out.exists():
        shutil.rmtree(out, ignore_errors=True)
    out.mkdir(parents=True, exist_ok=True)
    files = [src / "Geo.java", src / "Formats.java", src / "Motion.java",
             src / "LaunchTimeline.java", test / "CoreTest.java"]
    run([JAVA, "-jar", TC / "ecj.jar", "-source", "1.8", "-target", "1.8",
         "-nowarn", "-encoding", "UTF-8", "-d", str(out)] + [str(f) for f in files])
    run([JAVA, "-cp", str(out), "com.self.mockloc.CoreTest"])


def main():
    run_tests()
    for p in (BUILD, DIST):
        if p.exists():
            shutil.rmtree(p)
    BUILD.mkdir(parents=True, exist_ok=True)
    DIST.mkdir(parents=True, exist_ok=True)

    # 0. 同步源码到英文路径（aapt2 / d8 对中文路径不友好）
    WORK.mkdir(parents=True, exist_ok=True)
    for name in ("src", "res"):
        dst = WORK / name
        if dst.exists():
            shutil.rmtree(dst)
        shutil.copytree(ROOT / name, dst)
    shutil.copy(ROOT / "AndroidManifest.xml", WORK / "AndroidManifest.xml")
    amap_key = KEY_FILE.read_text(encoding="utf-8").strip() if KEY_FILE.exists() else ""
    if not amap_key:
        print("提示：未找到 apikey.txt —— 本次构建不内置高德 Key；用户安装后可在「设置 › 高德地图 Key」自行填写（2.20 起）")
    (WORK / "AndroidManifest.xml").write_text(
        (ROOT / "AndroidManifest.xml").read_text(encoding="utf-8").replace("__AMAP_KEY__", amap_key),
        encoding="utf-8")
    SRC = WORK

    if not AMAP_JAR.exists():
        raise SystemExit("缺少高德 SDK：%s" % AMAP_JAR)

    # 1. 编译资源
    run([BT / "aapt2.exe", "compile", "--dir", SRC / "res", "-o", BUILD / "res.zip"])

    # 2. 链接资源 + 清单
    run([BT / "aapt2.exe", "link", "-o", BUILD / "base.apk",
         "-I", ANDROID_JAR,
         "--manifest", SRC / "AndroidManifest.xml",
         "--min-sdk-version", "29", "--target-sdk-version", "33",
         BUILD / "res.zip"])

    # 3. 编译 Java
    classes = BUILD / "classes"
    classes.mkdir()
    srcs = sorted(str(p) for p in (SRC / "src").rglob("*.java"))
    run([JAVA, "-jar", TC / "ecj.jar",
         "-source", "8", "-target", "8", "-nowarn", "-encoding", "UTF-8",
         "-bootclasspath", ANDROID_JAR, "-classpath", AMAP_JAR, "-d", classes] + srcs)

    # 4. dex
    dexdir = BUILD / "dex"
    dexdir.mkdir()
    class_files = sorted(str(p) for p in classes.rglob("*.class"))
    run([JAVA, "-Xmx2g", "-cp", BT / "lib" / "d8.jar", "com.android.tools.r8.D8",
         "--release", "--min-api", "29", "--lib", ANDROID_JAR,
         "--output", dexdir] + class_files + [AMAP_JAR])

    # 5. 组装
    unsigned = BUILD / "unsigned.apk"
    shutil.copy(BUILD / "base.apk", unsigned)
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as z:
        z.write(dexdir / "classes.dex", "classes.dex")
        for so in AMAP_SOS:
            if so.exists():
                z.write(so, "lib/arm64-v8a/" + so.name, compress_type=zipfile.ZIP_STORED)
            else:
                print("警告：缺少 so", so.name)
        if AMAP_ASSETS.exists():
            for p in sorted(AMAP_ASSETS.rglob("*")):
                if p.is_file():
                    z.write(p, "assets/" + p.relative_to(AMAP_ASSETS).as_posix(),
                            compress_type=zipfile.ZIP_DEFLATED)
    print("组装完成：", unsigned)

    # 6. 对齐
    aligned = BUILD / "aligned.apk"
    run([BT / "zipalign.exe", "-f", "-p", "4", unsigned, aligned])

    # 7. 签名
    ensure_key()
    out = DIST / f"mockloc-{VERSION}.apk"
    run([JAVA, "-jar", BT / "lib" / "apksigner.jar", "sign",
         "--key", KEY, "--cert", CRT,
         "--min-sdk-version", "29",
         "--v1-signing-enabled", "false",
         "--v2-signing-enabled", "true",
         "--v3-signing-enabled", "true",
         "--v4-signing-enabled", "false",
         "--out", out, aligned])

    # 8. 校验
    run([JAVA, "-jar", BT / "lib" / "apksigner.jar", "verify", "--print-certs", out])
    size = out.stat().st_size
    print(f"\n✅ 产物: {out}  ({size/1024:.1f} KB)")


if __name__ == "__main__":
    main()
