<img src="images/icon.svg"
      alt="Project Strings icon: a key with two strings, one of them plucked"
      width="96"/>

# Project Strings

A small and private keyboard for Android with glass, typewriter and other themes.

<img src="images/themes.png"
      alt="The keyboard with three glass backgrounds and the typewriter theme"
      width="640"/>

## About

Features:
- Small size (<2MB)
- Themes: Typewriter, Glass Drops, iOS Style and Material, each in light and dark
- Glass keys that bend the picture behind them: choose a background, two colors for your own gradient, or a photo
- Typewriter sounds
- Emojis, with search
- Word suggestions for English, with optional autocorrect
- Adjustable keyboard height for more screen space
- Number row
- Swipe space to move pointer
- Delete swipe
- Custom colors for the Material themes
- Minimal permissions (only Vibrate)
- Ads-free

Features it doesn't have and probably will never have:
- GIFs
- Swipe typing

## Credits

Project Strings is a changed version of [Simple Keyboard](https://github.com/rkkr/simple-keyboard) by Raimondas Rimkus and contributors, which is based on the [AOSP LatinIME keyboard](https://android.googlesource.com/platform/packages/inputmethods/LatinIME/). Thank you for the great work!

Both and this project are licensed under the [Apache License 2.0](LICENSE).

The typewriter sounds are cut from a [recording of an Erika 5 typewriter](https://commons.wikimedia.org/wiki/File:WWS_Typewriter.ogg) by Konrad Gutkowski / Work With Sounds, licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The recording was cut and mixed by `tools/typewriter_sounds.py`.

The emoji list is created by `tools/emoji_list.py` from the [Unicode emoji data](https://www.unicode.org/Public/emoji/16.0/emoji-test.txt), © 2024 Unicode®, Inc., [Unicode License](https://www.unicode.org/license.txt).

The words of the emoji search are created by `tools/emoji_keywords.py` from [Unicode CLDR](https://github.com/unicode-org/cldr-json), © 2015-2024 Unicode, Inc., under the [Unicode License](licenses/UNICODE-LICENSE.txt).

The words of the suggestion bar are created by `tools/word_list.py` from the English word list of the [AOSP LatinIME keyboard](https://android.googlesource.com/platform/packages/inputmethods/LatinIME/), under the [Apache License 2.0](licenses/AOSP-LATINIME-NOTICE.txt).

The shape and light of the Glass Drops keys are based on [rust-glass](https://github.com/MasterKPG/rust-glass) by Mohammad Amara, under the [MIT License](licenses/RUST-GLASS-MIT.txt).
