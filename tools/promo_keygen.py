"""Clawse offline promo key generator (Ed25519).

    python tools/promo_keygen.py init         # once: create the signing key, print the public key for the app
    python tools/promo_keygen.py AB12CD34     # print a promo key for that Device ID

The private key lives in keystore/promo_ed25519_private.pem (git-ignored). Back it up:
losing it means no new keys can be issued, leaking it lets anyone mint keys.
Needs: pip install cryptography
"""
import base64
import sys
from pathlib import Path

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

PREFIX = "CLAW"  # must match PromoKey.PREFIX in the app
KEY_FILE = Path(__file__).resolve().parent.parent / "keystore" / "promo_ed25519_private.pem"
# Crockford base32 (no I, L, O, U), must match PromoKey.ALPHABET in the app
ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"


def b32(data: bytes) -> str:
    bits = int.from_bytes(data, "big")
    n = (len(data) * 8 + 4) // 5
    bits <<= n * 5 - len(data) * 8
    return "".join(ALPHABET[(bits >> (5 * (n - 1 - i))) & 31] for i in range(n))


def make_key(private_key: Ed25519PrivateKey, device_id: str) -> str:
    device_id = device_id.strip().upper()
    if len(device_id) != 8 or any(c not in ALPHABET for c in device_id):
        sys.exit(f"Device ID must be 8 characters from {ALPHABET}, got {device_id!r}")
    sig = private_key.sign(f"{PREFIX}:{device_id}".encode())
    body = b32(sig)
    return "-".join([PREFIX] + [body[i:i + 4] for i in range(0, len(body), 4)])


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    if sys.argv[1] == "init":
        if KEY_FILE.exists():
            sys.exit(f"{KEY_FILE} already exists; refusing to overwrite (all issued keys depend on it).")
        key = Ed25519PrivateKey.generate()
        KEY_FILE.parent.mkdir(exist_ok=True)
        KEY_FILE.write_bytes(key.private_bytes(
            serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
    else:
        key = serialization.load_pem_private_key(KEY_FILE.read_bytes(), password=None)
        print(make_key(key, sys.argv[1]))
        return
    pub = key.public_key().public_bytes(serialization.Encoding.Raw, serialization.PublicFormat.Raw)
    print(f"Created {KEY_FILE}\nPublic key for PromoKey.PUBLIC_KEY_B64: {base64.b64encode(pub).decode()}")


if __name__ == "__main__":
    main()
