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
"""Creates res/raw/words_en.txt, the words that the suggestion bar knows.

Usage: word_list.py en_wordlist.combined words_en.txt

The input is the unpacked dictionaries/en_wordlist.combined.gz of
https://android.googlesource.com/platform/packages/inputmethods/LatinIME/

A line is "key,frequency" or "key,frequency,word". The key has only the letters a to z, so
that "dont" finds "don't". Words with the frequency 0 are known, but never suggested.
"""
import re
import sys
import unicodedata


# Common words of chats that the list doesn't have.
CHAT_WORDS = 'lol lmao omg idk btw tbh ngl imo brb ttyl ikr smh pls plz thx bro emoji selfie'
CHAT_FREQUENCY = 90
# The list counts books and articles, where these words are rarer than in messages.
MESSAGE_WORDS = (
    'hello hey hi thanks thank please sorry okay yeah yes yep nope good great nice cool awesome '
    'morning night tonight tomorrow today yesterday happy birthday love miss remember really '
    'think maybe sure dinner lunch breakfast coffee call text send meet meeting coming going '
    'leaving waiting talk phone home soon later always never weekend beautiful amazing perfect '
    'congratulations welcome sleep tired busy ready wait want need know feel hope guess wanna '
    'gonna friend friends baby mom dad bye wow haha').split()
MESSAGE_FREQUENCY = 165


def get_key(word):
    letters = (c for c in unicodedata.normalize('NFD', word) if not unicodedata.combining(c))
    return ''.join(letters).lower().replace("'", '')


def main(source, target):
    lines = set()
    for line in open(source, encoding='utf-8'):
        match = re.match(r' word=(.*?),f=(\d+)(.*)', line)
        if not match or 'not_a_word=true' in line:
            continue
        word, frequency, flags = match[1], int(match[2]), match[3]
        key = get_key(word)
        if not re.fullmatch('[a-z]+', key):
            continue
        if 'offensive' in flags:
            frequency = 0
        if word in MESSAGE_WORDS:
            frequency = max(frequency, MESSAGE_FREQUENCY)
        lines.add(f'{key},{frequency}' + (f',{word}' if word != key else ''))
    keys = {line.split(',')[0] for line in lines if ',0' not in line}
    lines.update(f'{word},{CHAT_FREQUENCY}' for word in CHAT_WORDS.split() if word not in keys)
    with open(target, 'w', encoding='utf-8', newline='\n') as out:
        out.write('# From the Android Open Source Project, Copyright (c) 2008-2014, Apache License 2.0.'
                  ' Changed by tools/word_list.py\n')
        out.write('\n'.join(sorted(lines)) + '\n')


if __name__ == '__main__':
    main(*sys.argv[1:])
