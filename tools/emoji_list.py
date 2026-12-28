#!/usr/bin/env python3
# Copyright (C) 2026 Shyam James
# Licensed under the Apache License, Version 2.0
"""Creates the list of the emoji panel from the Unicode emoji data, one group per line.

Usage: tools/emoji_list.py emoji-test.txt app/src/main/res/raw/emoji.txt
Source: https://www.unicode.org/Public/emoji/16.0/emoji-test.txt
"""
import re, sys

# In the order of the tabs, see EmojiList.java.
GROUPS = [['Smileys & Emotion', 'People & Body'], ['Animals & Nature'], ['Food & Drink'],
          ['Activities'], ['Travel & Places'], ['Objects'], ['Symbols'], ['Flags']]


def main(source, target):
    emojis, group = {}, None
    for line in open(source, encoding='utf-8'):
        if line.startswith('# group: '):
            group = line[9:].strip()
        match = re.match(r'([0-9A-F ]+?) *; fully-qualified ', line)
        if match:
            points = [int(p, 16) for p in match[1].split()]
            # Skin tones would repeat most of the people five times or more.
            if not any(0x1F3FB <= p <= 0x1F3FF for p in points):
                emojis.setdefault(group, []).append(''.join(map(chr, points)))
    with open(target, 'w', encoding='utf-8') as out:
        out.write('# From emoji-test.txt 16.0, © 2024 Unicode®, Inc. https://www.unicode.org/license.txt\n')
        for names in GROUPS:
            out.write(' '.join(e for name in names for e in emojis[name]) + '\n')


if __name__ == '__main__':
    main(*sys.argv[1:])
