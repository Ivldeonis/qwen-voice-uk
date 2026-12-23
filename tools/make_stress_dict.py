#!/usr/bin/env python3
"""Extract unambiguous entries from ukrainian-word-stress marisa trie into a
compact binary asset for the Android app.
Format (gzip): repeated records: u8 sharedPrefixBytes, u8 suffixByteLen, suffix UTF-8 bytes,
u8 accentCount, accent position bytes. Records sorted by word bytes.
Accent position = insert combining acute after that many chars of the word
(same semantics as ukrainian_word_stress._apply_accent_positions).
Ambiguous words (stress depends on POS) are skipped, like OnAmbiguity.Skip.
"""
import gzip, sys
sys.path.insert(0, '/home/hatch/workspace/tools/tts-venv/lib/python3.12/site-packages')
import marisa_trie
from ukrainian_word_stress.stressify_ import _parse_dictionary_value

trie = marisa_trie.BytesTrie()
trie.load('/home/hatch/workspace/tools/tts-venv/lib/python3.12/site-packages/ukrainian_word_stress/data/stress.trie')
out = []
for word in trie.keys():
    abt = _parse_dictionary_value(trie[word][0])
    uniq = {tuple(a) for _, a in abt}
    if len(uniq) != 1:
        acc = ()  # ambiguous: keep as marker so lookup does not fall back to case variants
    else:
        acc = list(uniq)[0]
        if not acc or max(acc) > 250:
            acc = ()
    wb = word.encode('utf-8')
    if len(wb) > 255:
        continue
    out.append((wb, bytes(acc)))
out.sort()
raw = bytearray()
prev = b""
for wb, acc in out:
    shared = 0
    while shared < min(len(prev), len(wb)) and prev[shared] == wb[shared]:
        shared += 1
    # do not split a UTF-8 sequence: back off while next byte is a continuation
    while shared > 0 and shared < len(wb) and (wb[shared] & 0xC0) == 0x80:
        shared -= 1
    raw.append(shared); raw.append(len(wb) - shared); raw += wb[shared:]
    raw.append(len(acc)); raw += acc
    prev = wb
dest = '/home/hatch/workspace/apps/qwen-voice-apk/app/src/main/assets/holos/stress.bin.gz'
with open(dest, 'wb') as f:
    f.write(gzip.compress(bytes(raw), 9))
print('entries', len(out), 'raw', len(raw))
