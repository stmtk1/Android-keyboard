#!/usr/bin/env python3
"""Mozc の辞書と dict/terms/*.tsv から、アプリが読むバイナリ辞書を作る。

Gradle の buildDictionary タスクから自動で呼ばれる。

出力 (リトルエンディアン):
  dict.bin  "CKD1", キー数 K, 項目数 E, キー総バイト数, 表記総バイト数,
            keyOffset[K+1] i32, entryStart[K+1] i32, surface[E] i32,
            lid[E] u16, rid[E] u16, cost[E] u16 (最上位ビット = 専門用語),
            キー本体, 表記本体 (長さ1バイト + UTF-8)
            surface が -1 なら読みのまま、-2 ならカタカナ。
  conn.bin  "CKC1", サイズ N, cost[N*N] i16 (前の語の rid が行), 品詞フラグ[N] u8
            (1 = 前の語にくっつく付属語、2 = 予測に出してよい語)
"""
import argparse
import pathlib
import sys
import urllib.request
from array import array

MOZC_COMMIT = "3ad5dc3e78f4104d9ce24ab573eb0767ce87052d"
URL = f"https://raw.githubusercontent.com/google/mozc/{MOZC_COMMIT}/src/data/dictionary_oss/"
FILES = [f"dictionary{i:02d}.txt" for i in range(10)] + ["id.def", "connection_single_column.txt"]
NOUN = 1851  # 名詞,一般
TERM = 0x8000


def encode(reading):
    out = bytearray()
    for ch in reading:
        c = ord(ch)
        if 0x3041 <= c <= 0x3096:
            out.append(c - 0x3040)
        elif ch == "ー":
            out.append(0x57)
        else:
            return None
    return bytes(out)


def katakana(reading):
    return "".join(chr(ord(c) + 0x60) if 0x3041 <= ord(c) <= 0x3096 else c for c in reading)


def pos_flags(name):
    if name.startswith(("助詞", "助動詞")) or ",接尾," in name or ",非自立," in name:
        return 1
    # 活用する語は基本形だけを予測に出す（「書か」「書い」などは出さない）
    if name.startswith(("名詞", "副詞", "感動詞", "連体詞", "接続詞")) or ",基本形," in name:
        return 2
    return 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--terms", type=pathlib.Path, required=True)
    parser.add_argument("--downloads", type=pathlib.Path, required=True)
    parser.add_argument("--output", type=pathlib.Path, required=True)
    args = parser.parse_args()

    src = args.downloads / MOZC_COMMIT
    src.mkdir(parents=True, exist_ok=True)
    for f in FILES:
        if not (src / f).exists():
            print("download", f)
            part = src / (f + ".part")
            urllib.request.urlretrieve(URL + f, part)
            part.rename(src / f)

    pos = {}
    for line in open(src / "id.def", encoding="utf-8"):
        i, name = line.rstrip("\n").split(" ", 1)
        pos[int(i)] = name
    assert pos[NOUN].startswith("名詞,一般,*")

    # 読み -> {(表記, lid, rid): cost}
    words = {}
    for i in range(10):
        for line in open(src / FILES[i], encoding="utf-8"):
            reading, lid, rid, cost, surface = line.rstrip("\n").split("\t")[:5]
            key = encode(reading)
            if not key or len(key) > 40 or len(surface.encode()) > 255:
                continue
            d = words.setdefault(key, {})
            k = (surface, int(lid), int(rid))
            d[k] = min(d.get(k, 1 << 20), int(cost))

    # 専門用語。長い読みほど優先し、よく使う同音語は追い越さない。
    terms = set()
    for path in sorted(args.terms.glob("*.tsv")):
        for line in open(path, encoding="utf-8"):
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            reading, surfaces = line.split("\t")
            key = encode(reading)
            assert key, f"読みはひらがなだけにしてください: {line}"
            d = words.setdefault(key, {})
            surfaces = surfaces.split("|")
            others = [c for (s, l, r), c in d.items()
                      if s not in surfaces and s not in (reading, katakana(reading)) and pos[l].startswith("名詞")]
            base = {1: 8000, 2: 6500, 3: 6000}.get(len(key), 4300)
            if others:
                base = max(base, min(others) + 500)
            for n, s in enumerate(surfaces):
                k = (s, NOUN, NOUN)
                d[k] = min(d.get(k, 1 << 20), base + n * 400)
                terms.add((key, s))

    keys = sorted(words)
    key_off, entry_start = array("i", [0]), array("i", [0])
    surf, lids, rids, costs = array("i"), array("H"), array("H"), array("H")
    key_pool, pool, pool_index = bytearray(), bytearray(), {}
    for key in keys:
        key_pool += key
        key_off.append(len(key_pool))
        reading = "".join("ー" if b == 0x57 else chr(b + 0x40 + 0x3000) for b in key)
        kata = katakana(reading)
        for (s, lid, rid), cost in sorted(words[key].items(), key=lambda x: x[1]):
            if s == reading:
                ref = -1
            elif s == kata:
                ref = -2
            else:
                ref = pool_index.get(s)
                if ref is None:
                    b = s.encode()
                    ref = pool_index[s] = len(pool)
                    pool.append(len(b))
                    pool += b
            surf.append(ref)
            lids.append(lid)
            rids.append(rid)
            costs.append(min(cost, 0x7FFF) | (TERM if (key, s) in terms else 0))
        entry_start.append(len(surf))

    if sys.byteorder != "little":
        raise SystemExit("little endian のマシンで実行してください")
    args.output.mkdir(parents=True, exist_ok=True)
    with open(args.output / "dict.bin", "wb") as f:
        f.write(b"CKD1")
        array("i", [len(keys), len(surf), len(key_pool), len(pool)]).tofile(f)
        for a in (key_off, entry_start, surf, lids, rids, costs):
            a.tofile(f)
        f.write(key_pool)
        f.write(pool)

    with open(src / "connection_single_column.txt") as f:
        n = int(f.readline())
        conn = array("h", (min(int(x), 32767) for x in f))
    assert len(conn) == n * n
    flags = bytes(pos_flags(pos.get(i, "")) for i in range(n))
    with open(args.output / "conn.bin", "wb") as f:
        f.write(b"CKC1")
        array("i", [n]).tofile(f)
        conn.tofile(f)
        f.write(flags)
    print(f"読み {len(keys)} / 項目 {len(surf)} / 専門用語 {len(terms)}")


main()
