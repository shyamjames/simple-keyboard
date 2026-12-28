#!/usr/bin/env python3
# Copyright (C) 2026 Shyam James
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#      http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""Creates res/raw/emoji_keywords.txt, the words that emojis are found by.

Usage: emoji_keywords.py annotations.json annotations-derived.json emoji.txt emoji_keywords.txt

The two JSON files are cldr-annotations-full/annotations/en/annotations.json and
cldr-annotations-derived-full/annotationsDerived/en/annotations.json of
https://github.com/unicode-org/cldr-json, and emoji.txt is made by emoji_list.py.
"""
import json
import sys


def main(annotations, derived, emoji_list, target):
    words = json.load(open(derived, encoding='utf-8'))['annotationsDerived']['annotations']
    words.update(json.load(open(annotations, encoding='utf-8'))['annotations']['annotations'])
    with open(target, 'w', encoding='utf-8') as out:
        out.write('# From CLDR 49, © 2015-2024 Unicode, Inc. https://www.unicode.org/license.txt\n')
        for line in open(emoji_list, encoding='utf-8').readlines()[1:]:
            for emoji in line.split():
                entry = words.get(emoji) or words[emoji.replace('\ufe0f', '')]
                name = entry['tts'][0].lower()
                keywords = [w.lower() for w in entry.get('default', []) if w.lower() != name]
                out.write('|'.join([emoji, name] + keywords) + '\n')


if __name__ == '__main__':
    main(*sys.argv[1:])
