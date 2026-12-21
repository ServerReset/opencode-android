#!/usr/bin/env python3
"""Summarize an HPROF heap dump: top classes by live bytes and instances, and arrays.

Usage: python3 hprof-summary.py heap.hprof [top]

Parses the dump records directly (no JDK tools needed). CLASS_DUMP records are
skipped by their own field descriptors, so the summary is exact for the
INSTANCE_DUMP, OBJECT_ARRAY_DUMP and PRIMITIVE_ARRAY_DUMP records.
"""
import collections
import struct
import sys

TYPE_SIZE = {2: None, 4: 1, 5: 2, 6: 4, 7: 8, 8: 1, 9: 2, 10: 4, 11: 8}  # 2 = object, id size
PRIMITIVE = {4: "boolean", 5: "char", 6: "float", 7: "double", 8: "byte", 9: "short", 10: "int", 11: "long"}


def main() -> None:
    path = sys.argv[1]
    top = int(sys.argv[2]) if len(sys.argv) > 2 else 25
    data = open(path, "rb").read()
    pos = data.index(b"\0") + 1
    header = data[:pos]
    id_size = struct.unpack(">I", data[pos:pos + 4])[0]
    pos += 4
    if b"1.0.2" in header:
        pos += 8  # timestamp

    def rid(p: int) -> int:
        return int.from_bytes(data[p:p + id_size], "big")

    def tsize(t: int) -> int:
        return id_size if t == 2 else TYPE_SIZE[t]

    strings = {}
    loaded = {}
    instances = collections.Counter()
    instance_bytes = collections.Counter()
    object_arrays = collections.Counter()
    primitive_arrays = collections.Counter()
    primitive_bytes = collections.Counter()

    def name_of(class_id: int) -> str:
        name_id = loaded.get(class_id)
        raw = strings.get(name_id, f"class@{class_id:x}")
        if raw.startswith("["):
            return raw
        return raw.replace("/", ".")

    while pos < len(data):
        tag = data[pos]
        length = struct.unpack(">I", data[pos + 5:pos + 9])[0]
        pos += 9
        end = pos + length
        if tag == 0x01:
            sid = rid(pos)
            strings[sid] = data[pos + id_size:end].decode("utf-8", "replace")
        elif tag == 0x02:
            class_id = rid(pos + 4)
            name_id = rid(pos + 4 + id_size + 4)
            loaded[class_id] = name_id
        elif tag in (0x0C, 0x1C):
            inner = pos
            while inner < end:
                sub = data[inner]
                inner += 1
                if sub == 0x21:  # INSTANCE_DUMP
                    class_id = rid(inner + id_size + 4)
                    size = struct.unpack(">I", data[inner + id_size + 4 + id_size:inner + id_size + 4 + id_size + 4])[0]
                    instances[name_of(class_id)] += 1
                    instance_bytes[name_of(class_id)] += size
                    inner += id_size + 4 + id_size + 4 + size
                elif sub == 0x22:  # OBJECT_ARRAY_DUMP
                    count = struct.unpack(">I", data[inner + id_size + 4:inner + id_size + 8])[0]
                    class_id = rid(inner + id_size + 8)
                    object_arrays[name_of(class_id)] += 1
                    inner += id_size + 4 + 4 + id_size + count * id_size
                elif sub == 0x23:  # PRIMITIVE_ARRAY_DUMP
                    count = struct.unpack(">I", data[inner + id_size + 4:inner + id_size + 8])[0]
                    etype = data[inner + id_size + 8]
                    element = tsize(etype)
                    primitive_arrays[PRIMITIVE.get(etype, str(etype))] += 1
                    primitive_bytes[PRIMITIVE.get(etype, str(etype))] += count * element
                    inner += id_size + 4 + 4 + 1 + count * element
                elif sub == 0x20:  # CLASS_DUMP
                    inner += id_size + 4 + id_size * 6 + 4
                    cp = struct.unpack(">H", data[inner:inner + 2])[0]
                    inner += 2
                    for _ in range(cp):
                        t = data[inner + 2]
                        inner += 2 + 1 + tsize(t)
                    statics = struct.unpack(">H", data[inner:inner + 2])[0]
                    inner += 2
                    for _ in range(statics):
                        t = data[inner + id_size]
                        inner += id_size + 1 + tsize(t)
                    fields = struct.unpack(">H", data[inner:inner + 2])[0]
                    inner += 2
                    for _ in range(fields):
                        t = data[inner + id_size]
                        inner += id_size + 1
                elif sub in (0xFF, 0x05, 0x07):
                    inner += id_size
                elif sub == 0x01:
                    inner += id_size * 2
                elif sub in (0x02, 0x03, 0x08):
                    inner += id_size + 8
                elif sub in (0x04, 0x06):
                    inner += id_size + 4
                else:
                    raise SystemExit(f"unknown heap sub-record 0x{sub:02x} at {inner}")
        pos = end

    total = sum(instance_bytes.values())
    print(f"instances: {sum(instances.values())}, instance bytes: {total / 1e6:.1f} MB")
    print(f"\ntop {top} classes by bytes:")
    for name, size in instance_bytes.most_common(top):
        print(f"  {size / 1e6:9.2f} MB  {instances[name]:8d}  {name}")
    print(f"\ntop {top} classes by instances:")
    for name, count in instances.most_common(top):
        print(f"  {count:8d}  {instance_bytes[name] / 1e6:8.2f} MB  {name}")
    print("\narrays:")
    for name, size in primitive_bytes.most_common(10):
        print(f"  {size / 1e6:9.2f} MB  {primitive_arrays[name]:8d}  {name}[]")
    for name, count in object_arrays.most_common(10):
        print(f"  {count:8d}  {name}[]")


if __name__ == "__main__":
    main()
