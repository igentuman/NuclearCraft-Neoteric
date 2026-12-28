#!/usr/bin/env python3
"""Regenerates structure/arena.nbt, the empty 32x32x32 volume used by the multiblock GameTests."""
import gzip
import struct
from pathlib import Path

SIZE = 32
DATA_VERSION = 4790  # Minecraft 26.1.2
TARGET = Path(__file__).resolve().parents[1] / "resources/data/nc_gametest/structure/arena.nbt"


def text(value):
    data = value.encode()
    return struct.pack(">H", len(data)) + data


def tag(kind, key, payload):
    return bytes([kind]) + text(key) + payload


def compound_list(entries):
    return bytes([10]) + struct.pack(">i", len(entries)) + b"".join(entries)


air = tag(8, "Name", text("minecraft:air")) + b"\x00"
root = b"\x0a" + text("") + b"".join([
    tag(9, "size", bytes([3]) + struct.pack(">iiii", 3, SIZE, SIZE, SIZE)),
    tag(9, "entities", compound_list([])),
    tag(9, "blocks", compound_list([])),
    tag(9, "palette", compound_list([air])),
    tag(3, "DataVersion", struct.pack(">i", DATA_VERSION)),
]) + b"\x00"
TARGET.write_bytes(gzip.compress(root, mtime=0))
