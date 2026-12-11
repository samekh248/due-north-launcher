# Writes a DataStore Preferences protobuf. Args: path then key=b:true / key=s:text ...
import sys
def varint(n):
    out = b""
    while True:
        b = n & 0x7F; n >>= 7
        out += bytes([b | (0x80 if n else 0)])
        if not n: return out
def ld(num, payload): return varint(num << 3 | 2) + varint(len(payload)) + payload
out = b""
for arg in sys.argv[2:]:
    key, rest = arg.split("=", 1)
    kind, value = rest.split(":", 1)
    if kind == "b":
        val = varint(1 << 3 | 0) + varint(1 if value == "true" else 0)
    else:
        val = ld(5, value.encode())
    out += ld(1, ld(1, key.encode()) + ld(2, val))
open(sys.argv[1], "wb").write(out)
