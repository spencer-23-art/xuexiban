"""Decrypt and verify a GitHub Actions artifact. Needs 'cryptography' and ARTIFACT_PASSWORD."""
import sys,os,zipfile,hashlib,io
from pathlib import Path
from cryptography.hazmat.primitives.ciphers import Cipher,algorithms,modes
from cryptography.hazmat.primitives.padding import PKCS7
with zipfile.ZipFile(sys.argv[1]) as z:
    ciphertext=z.read('board.apk.enc')
assert ciphertext[:8]==b'Salted__'
password=os.environ['ARTIFACT_PASSWORD'].encode()
for start in [16,24]:
    try:
        key=hashlib.pbkdf2_hmac('sha256',password,ciphertext[8:start],250000,48)
        cipher=Cipher(algorithms.AES(key[:32]),modes.CBC(key[32:])).decryptor()
        plain=cipher.update(ciphertext[start:])+cipher.finalize()
        pad=PKCS7(128).unpadder()
        apk=pad.update(plain)+pad.finalize()
    except ValueError:
        continue
    if hashlib.sha256(apk).hexdigest()==sys.argv[2].lower():
        with zipfile.ZipFile(io.BytesIO(apk)) as check:
            if check.testzip() is not None:raise SystemExit('Invalid APK')
        Path('辅导白板.apk').write_bytes(apk)
        print('APK SHA-256 verified')
        break
else:
    raise SystemExit('Wrong password or digest')
