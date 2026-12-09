# Writes a DataStore Preferences protobuf with one string key: marquee_text.
import sys
def varint(n):
    out = b""
    while True:
        b = n & 0x7F; n >>= 7
        out += bytes([b | (0x80 if n else 0)])
        if not n: return out
def field(num, payload): return varint(num << 3 | 2) + varint(len(payload)) + payload
key, value, path = sys.argv[1], sys.argv[2], sys.argv[3]
entry = field(1, key.encode()) + field(2, field(5, value.encode()))
open(path, "wb").write(field(1, entry))
